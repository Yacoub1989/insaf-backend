
package mr.insaf.service.sms;

import mr.insaf.service.sms.OtpSmsService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class OtpService {

    private static final Logger logger =
            LoggerFactory.getLogger(OtpService.class);

    private final OtpGenerationService generationService;

    private final OtpSmsService smsService;

    public OtpService(
            OtpGenerationService generationService,
            OtpSmsService smsService) {

        this.generationService = generationService;
        this.smsService = smsService;
    }

    public String demanderOtp(
            String nni,
            String telephone) {

        var resultat = generationService.generer(
                nni,
                telephone
        );

        if (resultat.isEmpty()) {

            // Réponse générique pour ne pas révéler
            // l'existence d'un compte
            return UUID.randomUUID().toString();
        }

        var otp = resultat.get();

        try {
            // IL FAUT ACTIVER INVALIDER EN BAS
       //     smsService.envoyerOtp(
       //             otp.telephone(),
       //             otp.code()
       //     );

            return otp.reference();

        } catch (Exception e) {

        //    generationService.invalider(otp.reference());

            logger.error("Échec de soumission du SMS OTP");

            return UUID.randomUUID().toString();
        }
    }
}
