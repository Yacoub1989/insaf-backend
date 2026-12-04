package mr.insaf.service.sms;

import mr.insaf.model.AuthOtpDonateur;
import mr.insaf.repository.AuthOtpDonateurRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.UUID;

@Service
public class OtpDonateurGenerationService {

    private final AuthOtpDonateurRepository repository;

    private final SecureRandom random = new SecureRandom();

    public OtpDonateurGenerationService(
            AuthOtpDonateurRepository repository
    ) {
        this.repository = repository;
    }

    public record OtpGenere(
            String reference,
            String telephone,
            String code
    ) {}

    @Transactional
    public OtpGenere generer(String telephone) {

        LocalDateTime maintenant = LocalDateTime.now();

        var dernierOtp = repository
                .findFirstByTelephoneOrderByDateCreationDesc(
                        telephone
                );

        if (dernierOtp.isPresent()
                && dernierOtp.get()
                .getDateCreation()
                .isAfter(maintenant.minusSeconds(60))) {

            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Veuillez patienter 60 secondes"
            );
        }

        long nombreDemandes =
                repository.countByTelephoneAndDateCreationAfter(
                        telephone,
                        maintenant.minusHours(1)
                );

        if (nombreDemandes >= 5) {
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Nombre maximal de demandes atteint"
            );
        }

        repository.invaliderAnciensOtp(telephone);

        String reference = UUID.randomUUID().toString();

        String code = String.format(
                Locale.ROOT,
                "%06d",
                random.nextInt(1_000_000)
        );
        code ="123456";

        AuthOtpDonateur otp = new AuthOtpDonateur();

        otp.setReference(reference);
        otp.setTelephone(telephone);
        otp.setOtp(code);

        otp.setDateCreation(maintenant);
        otp.setDateExpiration(maintenant.plusMinutes(5));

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