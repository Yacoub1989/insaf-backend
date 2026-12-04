package mr.insaf.auth;

import java.security.Principal;
import java.util.Set;

public record AuthenticatedUser(
        String subject,
        String username,
        Set<String> roles,
        Long militantId,
        Long donateurId
) implements Principal {

    public AuthenticatedUser {
        roles = Set.copyOf(roles);
    }

    // Compatibilité avec l'authentification existante
    public AuthenticatedUser(
            String subject,
            String username,
            Set<String> roles,
            Long militantId
    ) {
        this(
                subject,
                username,
                roles,
                militantId,
                null
        );
    }

    @Override
    public String getName() {
        return username;
    }

    public boolean isMilitant() {
        return roles.contains("MILITANT")
                && militantId != null;
    }

    public boolean isDonateur() {
        return roles.contains("DONATEUR")
                && donateurId != null;
    }
}