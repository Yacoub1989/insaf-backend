package mr.insaf.service.sms;

import mr.insaf.auth.AuthenticatedUser;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.Set;

@Service
public class OtpDonateurAuthenticationService {

    private final JdbcTemplate jdbc;

    public OtpDonateurAuthenticationService(
            JdbcTemplate jdbc
    ) {
        this.jdbc = jdbc;
    }

    public Optional<AuthenticatedUser> trouverUtilisateur(
            Long donateurId
    ) {

        var utilisateurs = jdbc.query(
                """
                SELECT u.id,
                       u.username,
                       u.role,
                       u.donateur_id
                FROM utilisateur u
                INNER JOIN donateur_externe d
                    ON d.id = u.donateur_id
                WHERE u.donateur_id = ?
                  AND u.actif = 1
                  AND u.role = 'DONATEUR'
                  AND d.statut_verification <> 'SUSPENDU'
                """,
                (rs, rowNum) -> new AuthenticatedUser(
                        "db:" + rs.getLong("id"),
                        rs.getString("username"),
                        Set.of(rs.getString("role")),
                        null,
                        rs.getObject(
                                "donateur_id",
                                Long.class
                        )
                ),
                donateurId
        );

        if (utilisateurs.size() != 1) {
            return Optional.empty();
        }

        return Optional.of(utilisateurs.get(0));
    }
}