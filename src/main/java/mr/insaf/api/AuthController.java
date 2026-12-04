
package mr.insaf.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import mr.insaf.auth.AuthenticatedUser;
import mr.insaf.service.sms.OtpService;
import mr.insaf.service.sms.OtpVerificationService;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final OtpService otpService;

    private final OtpVerificationService verificationService;

    private final SecurityContextRepository securityContextRepository;

    private final CsrfTokenRepository csrfTokenRepository;

    public AuthController(
            OtpService otpService,
            OtpVerificationService verificationService,
            SecurityContextRepository securityContextRepository,
            CsrfTokenRepository csrfTokenRepository) {

        this.otpService = otpService;
        this.verificationService = verificationService;
        this.securityContextRepository = securityContextRepository;
        this.csrfTokenRepository = csrfTokenRepository;
    }

    public record RequestOtpInput(

            @NotBlank
            @Pattern(regexp = "[0-9]{10}")
            String nni,

            @NotBlank
            @Pattern(regexp = "[0-9]{8}")
            String telephone

    ) {}

    public record RequestOtpResponse(
            String reference,
            String message
    ) {}

    public record VerifyOtpInput(

            @NotBlank
            @Pattern(regexp = "[0-9a-fA-F-]{36}")
            String reference,

            @NotBlank
            @Pattern(regexp = "[0-9]{6}")
            String otp

    ) {}

    @PostMapping("/request-otp")
    public RequestOtpResponse demanderOtp(
            @Valid @RequestBody RequestOtpInput input) {

        String reference = otpService.demanderOtp(
                input.nni(),
                input.telephone()
        );

        return new RequestOtpResponse(
                reference,
                "Si vos informations sont valides, "
                        + "un code vous sera envoyé."
        );
    }

    @PostMapping("/verify-otp")
    public AuthenticatedUser verifierOtp(
            @Valid @RequestBody VerifyOtpInput input,
            HttpServletRequest request,
            HttpServletResponse response) {

        AuthenticatedUser user = verificationService
                .verifier(input.reference(), input.otp())
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Code incorrect ou expiré"
                        )
                );

        var authorities = user.roles()
                .stream()
                .map(role -> new SimpleGrantedAuthority(
                        "ROLE_" + role
                ))
                .toList();

        var authentication =
                UsernamePasswordAuthenticationToken
                        .authenticated(
                                user,
                                null,
                                authorities
                        );

        // Protection contre la fixation de session
        request.getSession(true);
        request.changeSessionId();

        var context =
                SecurityContextHolder.createEmptyContext();

        context.setAuthentication(authentication);

        SecurityContextHolder.setContext(context);

        securityContextRepository.saveContext(
                context,
                request,
                response
        );

        // Renouvellement du jeton CSRF
        csrfTokenRepository.saveToken(
                null,
                request,
                response
        );

        return user;
    }
}
