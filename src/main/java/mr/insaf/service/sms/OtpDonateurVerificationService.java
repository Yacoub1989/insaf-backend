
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

    private final IdentificationUtilisateurService
            identificationService;

    private final JdbcTemplate jdbc;


    public OtpDonateurVerificationService(
            AuthOtpDonateurRepository otpRepository,
            OtpDonateurAuthenticationService authenticationService,
            IdentificationUtilisateurService identificationService,
            JdbcTemplate jdbc
    ) {

        this.otpRepository = otpRepository;

        this.authenticationService =
                authenticationService;

        this.identificationService =
                identificationService;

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

            if (authOtp.getTentatives()
                    >= MAX_TENTATIVES) {

                invalider(authOtp);
            }

            return Optional.empty();
        }

        // Récupérer les informations liées à l'OTP

        String telephone = authOtp.getTelephone();

        String nni = authOtp.getNni();

        // Empêcher la réutilisation du code

        invalider(authOtp);


        // Nouvelle authentification NNI + téléphone

        if (nni != null && !nni.isBlank()) {

            var typeUtilisateur =
                    identificationService.identifier(
                            nni,
                            telephone
                    );

            if (typeUtilisateur !=
                    IdentificationUtilisateurService
                            .TypeUtilisateur.DONATEUR_EXISTANT

                    && typeUtilisateur !=
                    IdentificationUtilisateurService
                            .TypeUtilisateur.NOUVEAU_DONATEUR) {

                return Optional.empty();
            }
        }


        // Création du donateur s'il n'existe pas

        jdbc.update(
                """
                INSERT INTO donateur_externe (
                    telephone,
                    nni,
                    statut_verification
                )
                VALUES (?, ?, 'INCOMPLET')
                ON DUPLICATE KEY UPDATE id = id
                """,
                telephone,
                nni
        );


        // Récupérer et verrouiller le donateur

        var donateurs = jdbc.query(
                """
                SELECT
                    id,
                    nni,
                    statut_verification
                FROM donateur_externe
                WHERE telephone = ?
                FOR UPDATE
                """,
                (rs, rowNum) -> new DonateurIdentifie(
                        rs.getLong("id"),
                        rs.getString("nni"),
                        rs.getString(
                                "statut_verification"
                        )
                ),
                telephone
        );

        if (donateurs.size() != 1) {

            return Optional.empty();
        }

        DonateurIdentifie donateur =
                donateurs.get(0);

        Long donateurId = donateur.id();


        // Refuser les comptes suspendus

        if ("SUSPENDU".equals(donateur.statut())) {

            return Optional.empty();
        }


        // Vérifier la cohérence du NNI

        if (nni != null && !nni.isBlank()) {

            String nniExistant = donateur.nni();

            if (nniExistant != null
                    && !nniExistant.isBlank()
                    && !nni.equals(nniExistant)) {

                return Optional.empty();
            }


            // Ancien donateur sans NNI

            if (nniExistant == null
                    || nniExistant.isBlank()) {

                Integer nombreConflits =
                        jdbc.queryForObject(
                                """
                                SELECT COUNT(*)
                                FROM donateur_externe
                                WHERE nni = ?
                                  AND id <> ?
                                """,
                                Integer.class,
                                nni,
                                donateurId
                        );

                if (nombreConflits != null
                        && nombreConflits > 0) {

                    return Optional.empty();
                }

                jdbc.update(
                        """
                        UPDATE donateur_externe
                        SET nni = ?,
                            statut_verification = 'INCOMPLET',
                            valide_par = NULL,
                            date_validation = NULL,
                            motif_rejet = NULL
                        WHERE id = ?
                        """,
                        nni,
                        donateurId
                );
            }
        }


        // Vérifier si le compte utilisateur existe

        Integer nombreUtilisateurs =
                jdbc.queryForObject(
                        """
                        SELECT COUNT(*)
                        FROM utilisateur
                        WHERE donateur_id = ?
                        """,
                        Integer.class,
                        donateurId
                );


        // Créer le compte utilisateur si nécessaire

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


        // Retourner l'utilisateur authentifié

        return authenticationService
                .trouverUtilisateur(donateurId);
    }


    private void invalider(
            AuthOtpDonateur authOtp
    ) {

        authOtp.setUtilise(true);

        authOtp.setOtp("");
    }


    private record DonateurIdentifie(
            Long id,
            String nni,
            String statut
    ) {}
}
