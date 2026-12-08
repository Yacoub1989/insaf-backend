
package mr.insaf.service.sms;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.beans.factory.annotation.Value;

@Service
public class OtpDonateurService {

    private static final Logger logger =
            LoggerFactory.getLogger(
                    OtpDonateurService.class
            );

    private final OtpDonateurGenerationService
            generationService;

    private final OtpSmsService smsService;

    private final boolean modeTest;


    public OtpDonateurService(
            OtpDonateurGenerationService generationService,
            OtpSmsService smsService,
            @Value("${app.otp.mode-test:false}")
            boolean modeTest
    ) {

        this.generationService = generationService;

        this.smsService = smsService;

        this.modeTest = modeTest;
    }


    // Ancienne méthode

    public String demanderOtp(String telephone) {

        var otp = generationService.generer(
                telephone
        );

        return envoyerOtp(otp);
    }


    // Nouvelle méthode

    public String demanderOtp(
            String nni,
            String telephone
    ) {

        var otp = generationService.generer(
                nni,
                telephone
        );
// IL FAUT ACTIVER INVALIDER EN BAS
      //  return envoyerOtp(otp);
        return otp.reference();
    }


    private String envoyerOtp(
            OtpDonateurGenerationService.OtpGenere otp
    ) {

        try {

            if (!modeTest) {

                smsService.envoyerOtp(
                        otp.telephone(),
                        otp.code()
                );

            } else {

                logger.info(
                        "Mode test OTP donateur actif"
                );
            }

            return otp.reference();

        } catch (Exception e) {

            generationService.invalider(
                    otp.reference()
            );

            logger.error(
                    "Échec de soumission du SMS OTP donateur"
            );

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Impossible d'envoyer le code SMS"
            );
        }
    }
}
