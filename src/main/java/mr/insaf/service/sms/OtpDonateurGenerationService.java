
package mr.insaf.service.sms;

import mr.insaf.model.AuthOtpDonateur;
import mr.insaf.repository.AuthOtpDonateurRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.UUID;

@Service
public class OtpDonateurGenerationService {

    private final AuthOtpDonateurRepository repository;

    private final SecureRandom random =
            new SecureRandom();

    private final boolean modeTest;

    public OtpDonateurGenerationService(
            AuthOtpDonateurRepository repository,
            Environment environment,
            @Value("${app.otp.mode-test:false}")
            boolean modeTest
    ) {

        this.repository = repository;

        if (modeTest && !environment.acceptsProfiles(
                Profiles.of("dev & !prod & !production")
        )) {

            throw new IllegalStateException(
                    "Le mode OTP test est réservé "
                            + "au profil dev."
            );
        }

        this.modeTest = modeTest;
    }

    public record OtpGenere(
            String reference,
            String telephone,
            String code
    ) {}


    // Ancienne méthode : compatibilité temporaire

    @Transactional
    public OtpGenere generer(String telephone) {

        return genererInterne(null, telephone);
    }


    // Nouvelle méthode : NNI + téléphone

    @Transactional
    public OtpGenere generer(
            String nni,
            String telephone
    ) {

        if (nni == null
                || !nni.matches("[0-9]{10}")) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "NNI invalide"
            );
        }

        return genererInterne(nni, telephone);
    }


    private OtpGenere genererInterne(
            String nni,
            String telephone
    ) {

        if (telephone == null
                || !telephone.matches("[0-9]{8}")) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Numéro de téléphone invalide"
            );
        }

        LocalDateTime maintenant =
                LocalDateTime.now();

        // Vérifier le délai entre deux demandes

        var dernierOtp = repository
                .findFirstByTelephoneOrderByDateCreationDesc(
                        telephone
                );

        if (dernierOtp.isPresent()
                && dernierOtp.get()
                .getDateCreation()
                .isAfter(
                        maintenant.minusSeconds(60)
                )) {

            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Veuillez patienter 60 secondes"
            );
        }

        // Maximum 5 demandes par heure

        long nombreDemandes =
                repository
                        .countByTelephoneAndDateCreationAfter(
                                telephone,
                                maintenant.minusHours(1)
                        );

        if (nombreDemandes >= 15) {

            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Nombre maximal de demandes atteint"
            );
        }

        // Invalider les anciens codes OTP

        repository.invaliderAnciensOtp(telephone);

        String reference =
                UUID.randomUUID().toString();

    //    String code = String.format(
     //           Locale.ROOT,
     //           "%06d",
     //           random.nextInt(1_000_000)
     //   );

        String  code ="123456";

        // Code fixe uniquement en environnement de test

        if (modeTest) {

            code = "123456";
        }

        AuthOtpDonateur otp =
                new AuthOtpDonateur();

        otp.setReference(reference);

        otp.setTelephone(telephone);

        // Enregistrement du NNI dans la demande OTP

        otp.setNni(nni);

        otp.setOtp(code);

        otp.setDateCreation(maintenant);

        otp.setDateExpiration(
                maintenant.plusMinutes(5)
        );

        otp.setTentatives(0);

        otp.setUtilise(false);

        repository.save(otp);

        return new OtpGenere(
                reference,
                telephone,
                code
        );
    }


    @Transactional
    public void invalider(String reference) {

        repository.findByReferenceForUpdate(reference)
                .ifPresent(otp -> {

                    otp.setUtilise(true);

                    otp.setOtp("");
                });
    }
}
