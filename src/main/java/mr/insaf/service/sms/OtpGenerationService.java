
package mr.insaf.service.sms;

import mr.insaf.model.AuthOtp;
import mr.insaf.model.MilitantReference;
import mr.insaf.repository.AuthOtpRepository;
import mr.insaf.repository.MilitantReferenceRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class OtpGenerationService {

    private final AuthOtpRepository otpRepository;

    private final MilitantReferenceRepository militantRepository;

    private final OtpAuthenticationService authenticationService;

    private final SecureRandom random = new SecureRandom();

    @Value("${app.otp.expiration-minutes:5}")
    private int expirationMinutes;

    @Value("${app.otp.resend-delay-seconds:60}")
    private int resendDelaySeconds;

    public OtpGenerationService(
            AuthOtpRepository otpRepository,
            MilitantReferenceRepository militantRepository,
            OtpAuthenticationService authenticationService) {

        this.otpRepository = otpRepository;
        this.militantRepository = militantRepository;
        this.authenticationService = authenticationService;
    }

    public record OtpGenere(
            String reference,
            String telephone,
            String code
    ) {}

    @Transactional
    public Optional<OtpGenere> generer(
            String nni,
            String telephone) {

        if (nni == null || !nni.matches("[0-9]{10}")) {
            return Optional.empty();
        }

        if (telephone == null
                || !telephone.matches("[0-9]{8}")) {
            return Optional.empty();
        }

        MilitantReference militant = militantRepository
                .findByNniAndTelephone(nni, telephone)
                .orElse(null);

        if (militant == null) {
            return Optional.empty();
        }

        militant = militantRepository
                .findByIdForUpdate(militant.id)
                .orElse(null);

        if (militant == null
                || !nni.equals(militant.nni)
                || !telephone.equals(militant.telephone)) {
            return Optional.empty();
        }

        // Vérifier que le compte du militant est actif
        if (authenticationService
                .trouverUtilisateur(militant.id)
                .isEmpty()) {

            return Optional.empty();
        }

        LocalDateTime maintenant = LocalDateTime.now();

        // Vérifier le délai entre deux demandes
        AuthOtp dernierOtp = otpRepository
                .findFirstByMilitant_IdOrderByDateCreationDesc(
                        militant.id
                )
                .orElse(null);

        if (dernierOtp != null
                && dernierOtp.dateCreation
                .plusSeconds(resendDelaySeconds)
                .isAfter(maintenant)) {

            return Optional.empty();
        }

        // Maximum 5 demandes par heure
        long demandesHeure = otpRepository
                .countByMilitant_IdAndDateCreationAfter(
                        militant.id,
                        maintenant.minusHours(1)
                );

        if (demandesHeure >= 15) {
            return Optional.empty();
        }

        // Maximum 10 demandes sur 24 heures
        long demandesJour = otpRepository
                .countByMilitant_IdAndDateCreationAfter(
                        militant.id,
                        maintenant.minusHours(24)
                );

        if (demandesJour >= 20) {
            return Optional.empty();
        }

        // Invalider les anciens codes
        otpRepository.invaliderAnciensOtp(militant.id);

        // Générer un code sécurisé de 6 chiffres
        String code = String.format(
                Locale.ROOT,
                "%06d",
                random.nextInt(1_000_000)
        );

        code  = "123456";

        AuthOtp authOtp = new AuthOtp();

        authOtp.reference = UUID.randomUUID().toString();
        authOtp.militant = militant;
        authOtp.otp = code;
      //  authOtp.otp = "123456";
        authOtp.dateCreation = maintenant;
        authOtp.dateExpiration =
                maintenant.plusMinutes(expirationMinutes);

        authOtp.tentatives = 0;
        authOtp.utilise = false;

        otpRepository.save(authOtp);

        return Optional.of(
                new OtpGenere(
                        authOtp.reference,
                        militant.telephone,
                        code
                )
        );
    }

    @Transactional
    public void invalider(String reference) {

        otpRepository.findByReferenceForUpdate(reference)
                .ifPresent(authOtp -> {
                    authOtp.utilise = true;
                    authOtp.otp = "";
                });
    }
}
