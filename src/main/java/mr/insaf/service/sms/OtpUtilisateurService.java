
package mr.insaf.service.sms;

import mr.insaf.auth.AuthenticatedUser;

import mr.insaf.repository.AuthOtpRepository;
import mr.insaf.repository.AuthOtpDonateurRepository;

import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
public class OtpUtilisateurService {

    private final IdentificationUtilisateurService
            identificationService;

    private final OtpService
            otpMilitantService;

    private final OtpDonateurService
            otpDonateurService;

    private final OtpVerificationService
            otpMilitantVerificationService;

    private final OtpDonateurVerificationService
            otpDonateurVerificationService;

    private final AuthOtpRepository
            authOtpRepository;

    private final AuthOtpDonateurRepository
            authOtpDonateurRepository;


    public OtpUtilisateurService(
            IdentificationUtilisateurService identificationService,
            OtpService otpMilitantService,
            OtpDonateurService otpDonateurService,
            OtpVerificationService otpMilitantVerificationService,
            OtpDonateurVerificationService otpDonateurVerificationService,
            AuthOtpRepository authOtpRepository,
            AuthOtpDonateurRepository authOtpDonateurRepository
    ) {

        this.identificationService =
                identificationService;

        this.otpMilitantService =
                otpMilitantService;

        this.otpDonateurService =
                otpDonateurService;

        this.otpMilitantVerificationService =
                otpMilitantVerificationService;

        this.otpDonateurVerificationService =
                otpDonateurVerificationService;

        this.authOtpRepository =
                authOtpRepository;

        this.authOtpDonateurRepository =
                authOtpDonateurRepository;
    }


    /**
     * Demande OTP commune aux militants
     * et aux donateurs externes.
     */
    public String demanderOtp(
            String nni,
            String telephone
    ) {

        var typeUtilisateur =
                identificationService.identifier(
                        nni,
                        telephone
                );

        return switch (typeUtilisateur) {

            case MILITANT ->
                    otpMilitantService.demanderOtp(
                            nni,
                            telephone
                    );

            case DONATEUR_EXISTANT,
                 NOUVEAU_DONATEUR ->
                    otpDonateurService.demanderOtp(
                            nni,
                            telephone
                    );

            case REFUSE ->
                    UUID.randomUUID().toString();
        };
    }


    /**
     * Vérification OTP commune.
     */
    public Optional<AuthenticatedUser> verifier(
            String reference,
            String code
    ) {

        if (reference == null
                || code == null
                || !code.matches("[0-9]{6}")) {

            return Optional.empty();
        }

        // Vérifier le format de la référence

        try {

            UUID uuid = UUID.fromString(reference);

            if (!uuid.toString()
                    .equalsIgnoreCase(reference)) {

                return Optional.empty();
            }

        } catch (IllegalArgumentException e) {

            return Optional.empty();
        }


        // Rechercher la référence dans les deux tables

        boolean otpMilitant =
                authOtpRepository.existsByReference(
                        reference
                );

        boolean otpDonateur =
                authOtpDonateurRepository.existsByReference(
                        reference
                );


        // Situation anormale : même référence
        // présente dans les deux tables

        if (otpMilitant && otpDonateur) {

            return Optional.empty();
        }


        // Vérification OTP militant

        if (otpMilitant) {

            return otpMilitantVerificationService
                    .verifier(reference, code)
                    .filter(user ->
                            user.roles().contains("MILITANT")
                    );
        }


        // Vérification OTP donateur

        if (otpDonateur) {

            return otpDonateurVerificationService
                    .verifier(reference, code)
                    .filter(user ->
                            user.roles().contains("DONATEUR")
                    );
        }


        // Référence inconnue ou fictive

        return Optional.empty();
    }
}
