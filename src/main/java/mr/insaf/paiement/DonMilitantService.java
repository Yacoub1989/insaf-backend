package mr.insaf.paiement;

import mr.insaf.auth.CurrentUserService;
import mr.insaf.model.Don;
import mr.insaf.model.MilitantReference;
import mr.insaf.model.DonateurExterne;
import mr.insaf.model.StatutValidationDon;
import mr.insaf.repository.DonRepository;

import jakarta.persistence.EntityManager;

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

        // Cas d'un militant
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

        // Cas d'un donateur externe
        else if (user.roles().contains("DONATEUR")
                && user.donateurId() != null) {

            DonateurExterne donateur =
                    recupererDonateurValide(
                            user.donateurId()
                    );

            don.donateur = donateur;

            don.nomDonateur = nomComplet(
                    donateur.getPrenom(),
                    donateur.getNom()
            );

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

        // Application du seuil de validation
        if (montant.compareTo(seuilValidation) > 0) {

            don.statutValidation =
                    StatutValidationDon
                            .EN_ATTENTE_VALIDATION;

        } else {

            don.statutValidation =
                    StatutValidationDon.NON_REQUISE;
        }

        return vue(dons.saveAndFlush(don));
    }

    @Transactional(readOnly = true)
    public List<Vue> mesDons() {

        var user = currentUser.requireUser();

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

            recupererDonateurValide(
                    user.donateurId()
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
                HttpStatus.FORBIDDEN
        );
    }

    private DonateurExterne recupererDonateurValide(
            Long donateurId
    ) {

        DonateurExterne donateur =
                entityManager.find(
                        DonateurExterne.class,
                        donateurId
                );

        if (donateur == null) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Donateur introuvable"
            );
        }

        if (!donateur.estValide()) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Le dossier du donateur doit être validé"
            );
        }

        return donateur;
    }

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