
package mr.insaf.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import mr.insaf.auth.AuthenticatedUser;
import mr.insaf.service.sms.OtpUtilisateurService;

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
@RequestMapping("/api/auth/utilisateur")
public class AuthUtilisateurController {

    private final OtpUtilisateurService otpService;

    private final SecurityContextRepository
            securityContextRepository;

    private final CsrfTokenRepository
            csrfTokenRepository;


    public AuthUtilisateurController(
            OtpUtilisateurService otpService,
            SecurityContextRepository securityContextRepository,
            CsrfTokenRepository csrfTokenRepository
    ) {

        this.otpService = otpService;

        this.securityContextRepository =
                securityContextRepository;

        this.csrfTokenRepository =
                csrfTokenRepository;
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
            @Pattern(
                    regexp = "[0-9a-fA-F-]{36}"
            )
            String reference,

            @NotBlank
            @Pattern(regexp = "[0-9]{6}")
            String otp

    ) {}


    @PostMapping("/request-otp")
    public RequestOtpResponse demanderOtp(
            @Valid @RequestBody RequestOtpInput input
    ) {

        String reference =
                otpService.demanderOtp(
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
            HttpServletResponse response
    ) {

        AuthenticatedUser user =
                otpService.verifier(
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
                .map(role ->
                        new SimpleGrantedAuthority(
                                "ROLE_" + role
                        )
                )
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


        // Création du contexte Spring Security

        var context =
                SecurityContextHolder.createEmptyContext();

        context.setAuthentication(authentication);

        SecurityContextHolder.setContext(context);


        // Enregistrement de la session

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
