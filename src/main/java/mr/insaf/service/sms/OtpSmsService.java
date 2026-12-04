
package mr.insaf.service.sms;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class OtpSmsService {

    private final SmppService smppService;

    @Value("${app.sms.smpp.sender-id}")
    private String senderId;

    public OtpSmsService(SmppService smppService) {
        this.smppService = smppService;
    }

    public String envoyerOtp(
            String telephone,
            String otp
    ) throws Exception {

        String message = "INSAF : Votre code est "
                + otp
                + ". Valable 5 min. Gardez-le secret.";

        return smppService.sendSms(
                senderId,
                telephone,
                message
        );
    }
}
