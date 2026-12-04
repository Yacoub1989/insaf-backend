
package mr.insaf.service.sms;

import mr.insaf.auth.AuthenticatedUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.Optional;

@Service
public class OtpAuthenticationService {

    private final JdbcTemplate jdbc;

    public OtpAuthenticationService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<AuthenticatedUser> trouverUtilisateur(
            Long militantId) {

        var utilisateurs = jdbc.query(
                """
                SELECT id, username, role, militant_id
                FROM utilisateur
                WHERE militant_id = ?
                  AND actif = 1
                  AND role = 'MILITANT'
                """,
                (rs, rowNum) -> new AuthenticatedUser(
                        "db:" + rs.getLong("id"),
                        rs.getString("username"),
                        Set.of(rs.getString("role")),
                        rs.getObject("militant_id", Long.class)
                ),
                militantId
        );

        if (utilisateurs.size() != 1) {
            return Optional.empty();
        }

        return Optional.of(utilisateurs.get(0));
    }
}
