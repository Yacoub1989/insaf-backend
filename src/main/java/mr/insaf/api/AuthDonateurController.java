package mr.insaf.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import mr.insaf.auth.AuthenticatedUser;
import mr.insaf.service.sms.OtpDonateurService;
import mr.insaf.service.sms.OtpDonateurVerificationService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;

import org.springframework.security.authentication
        .UsernamePasswordAuthenticationToken;

import org.springframework.security.core.authority
        .SimpleGrantedAuthority;

import org.springframework.security.core.context
        .SecurityContextHolder;

import org.springframework.security.web.context
        .SecurityContextRepository;

import org.springframework.security.web.csrf
        .CsrfTokenRepository;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth/donateur")
public class AuthDonateurController {

    private final OtpDonateurService otpService;

    private static final Logger logger =
            LoggerFactory.getLogger(
                    DonateurExterneController.class
            );

    private final OtpDonateurVerificationService
            verificationService;

    private final SecurityContextRepository
            securityContextRepository;

    private final CsrfTokenRepository
            csrfTokenRepository;

    public AuthDonateurController(
            OtpDonateurService otpService,
            OtpDonateurVerificationService verificationService,
            SecurityContextRepository securityContextRepository,
            CsrfTokenRepository csrfTokenRepository
    ) {

        this.otpService = otpService;
        this.verificationService = verificationService;
        this.securityContextRepository =
                securityContextRepository;
        this.csrfTokenRepository = csrfTokenRepository;
    }

    public record RequestOtpInput(

            @NotBlank
            @Pattern(regexp = "[0-9]{8}")
            String telephone

    ) {}

    public record RequestOtpResponse(
            String reference,
            String message,
            int expiresIn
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
            @Valid @RequestBody RequestOtpInput input
    ) {


        logger.info(
                "SOUMISSION - Entree dans le service authcontroller : {}",1
        );

        String reference = otpService.demanderOtp(
                input.telephone()
        );

        return new RequestOtpResponse(
                reference,
                "Un code de vérification vous a été envoyé.",
                300
        );
    }

    @PostMapping("/verify-otp")
    public AuthenticatedUser verifierOtp(
            @Valid @RequestBody VerifyOtpInput input,
            HttpServletRequest request,
            HttpServletResponse response
    ) {

        AuthenticatedUser user = verificationService
                .verifier(
                        input.reference(),
                        input.otp()
                )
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