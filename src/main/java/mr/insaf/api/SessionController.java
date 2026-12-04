package mr.insaf.api;

import mr.insaf.auth.CurrentUserService;
import mr.insaf.model.StatutVerificationDonateur;
import mr.insaf.repository.DonateurExterneRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;

@RestController
@RequestMapping("/api")
public class SessionController {

    private final CurrentUserService currentUser;

    private final DonateurExterneRepository donateurRepository;

    public SessionController(
            CurrentUserService currentUser,
            DonateurExterneRepository donateurRepository
    ) {
        this.currentUser = currentUser;
        this.donateurRepository = donateurRepository;
    }

    public record Profile(
            String subject,
            String username,
            Set<String> roles,
            Long militantId,
            Long donateurId,
            StatutVerificationDonateur statutVerification
    ) {}

    @GetMapping("/me")
    public Profile me() {

        var user = currentUser.requireUser();

        StatutVerificationDonateur statut = null;

        if (user.roles().contains("DONATEUR")) {

            if (user.donateurId() == null) {
                throw new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED
                );
            }

            var donateur = donateurRepository
                    .findById(user.donateurId())
                    .orElseThrow(() ->
                            new ResponseStatusException(
                                    HttpStatus.UNAUTHORIZED
                            )
                    );

            statut = donateur.getStatutVerification();

            if (statut == StatutVerificationDonateur.SUSPENDU) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Compte suspendu"
                );
            }
        }

        return new Profile(
                user.subject(),
                user.username(),
                user.roles(),
                user.militantId(),
                user.donateurId(),
                statut
        );
    }

    @GetMapping("/csrf")
    public CsrfToken csrf(CsrfToken token) {
        return token;
    }
}