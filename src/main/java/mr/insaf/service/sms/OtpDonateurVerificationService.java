package mr.insaf.service.sms;

import mr.insaf.auth.AuthenticatedUser;
import mr.insaf.model.AuthOtpDonateur;
import mr.insaf.repository.AuthOtpDonateurRepository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
public class OtpDonateurVerificationService {

    private static final int MAX_TENTATIVES = 5;

    private final AuthOtpDonateurRepository otpRepository;

    private final OtpDonateurAuthenticationService
            authenticationService;

    private final JdbcTemplate jdbc;

    public OtpDonateurVerificationService(
            AuthOtpDonateurRepository otpRepository,
            OtpDonateurAuthenticationService authenticationService,
            JdbcTemplate jdbc
    ) {
        this.otpRepository = otpRepository;
        this.authenticationService = authenticationService;
        this.jdbc = jdbc;
    }

    @Transactional
    public Optional<AuthenticatedUser> verifier(
            String reference,
            String code
    ) {

        AuthOtpDonateur authOtp = otpRepository
                .findByReferenceForUpdate(reference)
                .orElse(null);

        if (authOtp == null) {
            return Optional.empty();
        }

        if (authOtp.isUtilise()) {
            return Optional.empty();
        }

        if (!authOtp.getDateExpiration()
                .isAfter(LocalDateTime.now())) {

            invalider(authOtp);

            return Optional.empty();
        }

        if (authOtp.getTentatives() >= MAX_TENTATIVES) {

            invalider(authOtp);

            return Optional.empty();
        }

        authOtp.setTentatives(
                authOtp.getTentatives() + 1
        );

        if (!code.equals(authOtp.getOtp())) {

            if (authOtp.getTentatives() >= MAX_TENTATIVES) {
                invalider(authOtp);
            }

            return Optional.empty();
        }

        String telephone = authOtp.getTelephone();

        invalider(authOtp);

        // Création du donateur s'il n'existe pas
        jdbc.update(
                """
                INSERT INTO donateur_externe (
                    telephone,
                    statut_verification
                )
                VALUES (?, 'INCOMPLET')
                ON DUPLICATE KEY UPDATE id = id
                """,
                telephone
        );

        Long donateurId = jdbc.queryForObject(
                """
                SELECT id
                FROM donateur_externe
                WHERE telephone = ?
                FOR UPDATE
                """,
                Long.class,
                telephone
        );

        String statut = jdbc.queryForObject(
                """
                SELECT statut_verification
                FROM donateur_externe
                WHERE id = ?
                """,
                String.class,
                donateurId
        );

        if ("SUSPENDU".equals(statut)) {
            return Optional.empty();
        }

        Integer nombreUtilisateurs = jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM utilisateur
                WHERE donateur_id = ?
                """,
                Integer.class,
                donateurId
        );

        // Création du compte utilisateur
        if (nombreUtilisateurs != null
                && nombreUtilisateurs == 0) {

            jdbc.update(
                    """
                    INSERT INTO utilisateur (
                        username,
                        password_hash,
                        nom,
                        role,
                        militant_id,
                        donateur_id,
                        actif
                    )
                    VALUES (
                        ?, ?, ?, 'DONATEUR',
                        NULL, ?, 1
                    )
                    """,
                    "donateur:" + telephone,
                    "{noop}" + UUID.randomUUID(),
                    "Donateur " + telephone,
                    donateurId
            );
        }

        return authenticationService
                .trouverUtilisateur(donateurId);
    }

    private void invalider(AuthOtpDonateur authOtp) {

        authOtp.setUtilise(true);
        authOtp.setOtp("");
    }
}