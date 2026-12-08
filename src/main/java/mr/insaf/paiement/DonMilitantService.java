
package mr.insaf.paiement;

import mr.insaf.auth.CurrentUserService;
import mr.insaf.model.Don;
import mr.insaf.model.MilitantReference;
import mr.insaf.model.DonateurExterne;
import mr.insaf.model.StatutValidationDon;
import mr.insaf.model.StatutVerificationDonateur;
import mr.insaf.repository.DonRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;

@Service
public class DonMilitantService {

    private final CurrentUserService currentUser;
    private final DonRepository dons;
    private final EntityManager entityManager;
    private final BigDecimal seuilValidation;

    public DonMilitantService(
            CurrentUserService currentUser,
            DonRepository dons,
            EntityManager entityManager,
            @Value("${app.dons.seuil-validation:100000}")
            BigDecimal seuilValidation
    ) {
        this.currentUser = currentUser;
        this.dons = dons;
        this.entityManager = entityManager;
        this.seuilValidation = seuilValidation;

        if (seuilValidation.signum() <= 0) {
            throw new IllegalArgumentException(
                    "Seuil de validation invalide"
            );
        }
    }

    public record Vue(
            Long id,
            String nomDonateur,
            BigDecimal montant,
            String statut,
            String description,
            String referencePaiement,
            StatutValidationDon statutValidation,
            String motifRejet,
            boolean paiementAutorise
    ) {}

    @Transactional
    public Vue creer(
            BigDecimal montant,
            String description
    ) {

        var user = currentUser.requireUser();

        verifierMontant(montant);

        if (description != null
                && description.length() > 1000) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Description trop longue"
            );
        }

        Don don = new Don();

        // =====================================
        // CAS D'UN MILITANT
        // =====================================

        if (user.roles().contains("MILITANT")
                && user.militantId() != null) {

            MilitantReference militant =
                    entityManager.find(
                            MilitantReference.class,
                            user.militantId()
                    );

            if (militant == null) {
                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Militant introuvable"
                );
            }

            don.militant = militant;

            don.nomDonateur = nomComplet(
                    militant.prenom,
                    militant.nom
            );

        }

        // =====================================
        // CAS D'UN DONATEUR EXTERNE
        // =====================================

        else if (user.roles().contains("DONATEUR")
                && user.donateurId() != null) {

            DonateurExterne donateur =
                    recupererDonateurPourCreation(
                            user.donateurId(),
                            montant
                    );

            don.donateur = donateur;


            don.nomDonateur = nomComplet(
                    donateur.getPrenom(),
                    donateur.getNom()
            );

            if (don.nomDonateur.isBlank()) {
                don.nomDonateur = "Donateur #" + donateur.getId();
            }

        } else {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Utilisateur non autorisé"
            );
        }

        if (don.nomDonateur.isBlank()
                || don.nomDonateur.length() > 200) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Nom du donateur invalide"
            );
        }

        don.montant = montant;
        don.description = description;
        don.statut = "EN_ATTENTE";

        // =====================================
        // VALIDATION ADMINISTRATIVE DU DON
        // =====================================

        if (montant.compareTo(seuilValidation) > 0) {

            don.statutValidation =
                    StatutValidationDon.EN_ATTENTE_VALIDATION;

        } else {

            don.statutValidation =
                    StatutValidationDon.NON_REQUISE;
        }

        return vue(dons.saveAndFlush(don));
    }

    // =====================================
    // HISTORIQUE DES DONS
    // =====================================

    @Transactional(readOnly = true)
    public List<Vue> mesDons() {

        var user = currentUser.requireUser();

        System.out.println("SERVICE : mesDons appelé");
        System.out.println("Roles : " + user.roles());
        System.out.println("Donateur ID : " + user.donateurId());

        if (user.roles().contains("MILITANT")
                && user.militantId() != null) {

            return dons
                    .findByMilitant_IdOrderByIdDesc(
                            user.militantId()
                    )
                    .stream()
                    .map(DonMilitantService::vue)
                    .toList();
        }

        if (user.roles().contains("DONATEUR")
                && user.donateurId() != null) {

            // Le dossier peut être incomplet.
            // Le donateur peut consulter son historique.

            recupererDonateur(
                    user.donateurId(),
                    false
            );

            return dons
                    .findByDonateur_IdOrderByIdDesc(
                            user.donateurId()
                    )
                    .stream()
                    .map(DonMilitantService::vue)
                    .toList();
        }

        throw new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Utilisateur non autorisé"
        );
    }

    // =====================================
    // RECUPERATION DU DONATEUR
    // =====================================

    private DonateurExterne recupererDonateur(
            Long donateurId,
            boolean verrouiller
    ) {

        DonateurExterne donateur;

        if (verrouiller) {

            donateur = entityManager.find(
                    DonateurExterne.class,
                    donateurId,
                    LockModeType.PESSIMISTIC_WRITE
            );

        } else {

            donateur = entityManager.find(
                    DonateurExterne.class,
                    donateurId
            );
        }

        if (donateur == null) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Donateur introuvable"
            );
        }

        if (donateur.getStatutVerification()
                == StatutVerificationDonateur.SUSPENDU) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Le compte du donateur est suspendu"
            );
        }

        return donateur;
    }

    // =====================================
    // VERIFICATION AVANT CREATION D'UN DON
    // =====================================

    private DonateurExterne recupererDonateurPourCreation(
            Long donateurId,
            BigDecimal montant
    ) {

        DonateurExterne donateur =
                recupererDonateur(
                        donateurId,
                        true
                );

        // Le dossier complet est obligatoire
        // uniquement au-delà de 100 000 MRU.

        if (montant.compareTo(seuilValidation) > 0
                && !donateur.peutFaireUnDon()) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Veuillez compléter votre dossier "
                            + "pour effectuer un don supérieur à "
                            + seuilValidation.toPlainString()
                            + " MRU"
            );
        }

        return donateur;
    }

    // =====================================
    // VERIFICATION DU MONTANT
    // =====================================

    private void verifierMontant(BigDecimal montant) {

        if (montant == null
                || montant.signum() <= 0
                || montant.scale() > 2
                || montant.precision()
                - montant.scale() > 13) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Montant MRU invalide"
            );
        }
    }

    private String nomComplet(
            String prenom,
            String nom
    ) {

        return (
                (prenom == null ? "" : prenom)
                        + " "
                        + (nom == null ? "" : nom)
        ).trim();
    }

    private static Vue vue(Don don) {

        return new Vue(
                don.id,
                don.nomDonateur,
                don.montant,
                don.statut,
                don.description,
                don.referencePaiement,
                don.statutValidation,
                don.motifRejet,
                don.estPaiementAutorise()
                        && "EN_ATTENTE".equals(don.statut)
                        && don.referencePaiement == null
        );
    }
}
