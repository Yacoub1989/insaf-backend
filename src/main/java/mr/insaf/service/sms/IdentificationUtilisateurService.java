
package mr.insaf.service.sms;

import mr.insaf.model.DonateurExterne;
import mr.insaf.model.StatutVerificationDonateur;

import mr.insaf.repository.MilitantReferenceRepository;
import mr.insaf.repository.DonateurExterneRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class IdentificationUtilisateurService {

    private final MilitantReferenceRepository
            militantRepository;

    private final DonateurExterneRepository
            donateurRepository;

    public IdentificationUtilisateurService(
            MilitantReferenceRepository militantRepository,
            DonateurExterneRepository donateurRepository
    ) {

        this.militantRepository = militantRepository;
        this.donateurRepository = donateurRepository;
    }

    public enum TypeUtilisateur {

        MILITANT,

        DONATEUR_EXISTANT,

        NOUVEAU_DONATEUR,

        REFUSE
    }

    @Transactional(readOnly = true)
    public TypeUtilisateur identifier(
            String nni,
            String telephone
    ) {

        if (nni == null
                || !nni.matches("[0-9]{10}")
                || telephone == null
                || !telephone.matches("[0-9]{8}")) {

            return TypeUtilisateur.REFUSE;
        }

        // 1. Vérifier si le NNI appartient à un militant

        if (militantRepository.existsByNni(nni)) {

            boolean militantCorrespondant =
                    militantRepository
                            .findByNniAndTelephone(
                                    nni,
                                    telephone
                            )
                            .isPresent();

            if (militantCorrespondant) {

                return TypeUtilisateur.MILITANT;
            }

            // NNI militant avec téléphone incorrect

            return TypeUtilisateur.REFUSE;
        }

        // 2. Vérifier si le téléphone appartient
        // déjà à un militant

        if (militantRepository.existsByTelephone(
                telephone
        )) {

            return TypeUtilisateur.REFUSE;
        }

        // 3. Rechercher un donateur par NNI

        Optional<DonateurExterne> donateurParNni =
                donateurRepository.findByNni(nni);

        // 4. Rechercher un donateur par téléphone

        Optional<DonateurExterne> donateurParTelephone =
                donateurRepository.findByTelephone(
                        telephone
                );

        // 5. Donateur identifié par son NNI

        if (donateurParNni.isPresent()) {

            DonateurExterne donateur =
                    donateurParNni.get();

            if (!telephone.equals(
                    donateur.getTelephone()
            )) {

                return TypeUtilisateur.REFUSE;
            }

            if (donateur.getStatutVerification()
                    == StatutVerificationDonateur.SUSPENDU) {

                return TypeUtilisateur.REFUSE;
            }

            return TypeUtilisateur.DONATEUR_EXISTANT;
        }

        // 6. Donateur identifié par son téléphone

        if (donateurParTelephone.isPresent()) {

            DonateurExterne donateur =
                    donateurParTelephone.get();

            if (donateur.getStatutVerification()
                    == StatutVerificationDonateur.SUSPENDU) {

                return TypeUtilisateur.REFUSE;
            }

            // Ancien donateur sans NNI renseigné

            if (donateur.getNni() == null
                    || donateur.getNni().isBlank()) {

                return TypeUtilisateur.DONATEUR_EXISTANT;
            }

            // Le téléphone appartient à un autre NNI

            return TypeUtilisateur.REFUSE;
        }

        // 7. Aucun compte existant

        return TypeUtilisateur.NOUVEAU_DONATEUR;
    }
}
