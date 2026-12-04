
package mr.insaf.service.sms;

import mr.insaf.auth.AuthenticatedUser;
import mr.insaf.model.AuthOtp;
import mr.insaf.repository.AuthOtpRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

@Service
public class OtpVerificationService {

    private final AuthOtpRepository otpRepository;

    private final OtpAuthenticationService authenticationService;

    public OtpVerificationService(
            AuthOtpRepository otpRepository,
            OtpAuthenticationService authenticationService) {

        this.otpRepository = otpRepository;
        this.authenticationService = authenticationService;
    }

    @Transactional
    public Optional<AuthenticatedUser> verifier(
            String reference,
            String code) {

        AuthOtp authOtp = otpRepository
                .findByReferenceForUpdate(reference)
                .orElse(null);

        if (authOtp == null) {
            return Optional.empty();
        }

        if (authOtp.utilise) {
            return Optional.empty();
        }

        if (!authOtp.dateExpiration.isAfter(
                LocalDateTime.now())) {

            authOtp.utilise = true;
            authOtp.otp = "";

            return Optional.empty();
        }

        if (authOtp.tentatives >= 15) {

            authOtp.utilise = true;
            authOtp.otp = "";

            return Optional.empty();
        }

        authOtp.tentatives++;

        if (!authOtp.otp.equals(code)) {

            if (authOtp.tentatives >= 15) {
                authOtp.utilise = true;
                authOtp.otp = "";
            }

            return Optional.empty();
        }

        authOtp.utilise = true;
        authOtp.otp = "";

        return authenticationService.trouverUtilisateur(
             //   authOtp.militant.id
                authOtp.militant.getId()
        );
    }
}
