package mr.insaf.service;

import mr.insaf.model.DonateurExterne;
import mr.insaf.model.StatutVerificationDonateur;
import mr.insaf.repository.DonateurExterneRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.web.multipart.MultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class DonateurExterneService {

    private final DonateurExterneRepository repository;

    private final S3StorageService storageService;

    private static final Logger logger =
            LoggerFactory.getLogger(
                    DonateurExterneService.class
            );

    public DonateurExterneService(
            DonateurExterneRepository repository,
            S3StorageService storageService
    ) {
        this.repository = repository;
        this.storageService = storageService;
    }



    public DonateurExterne recuperer(Long donateurId) {

        return repository.findById(donateurId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Donateur introuvable"
                        )
                );
    }

    @Transactional
    public DonateurExterne modifierProfil(
            Long donateurId,
            String nni,
            String nom,
            String prenom
    ) {

    //    DonateurExterne donateur = recuperer(donateurId);
        DonateurExterne donateur =
                recupererPourModification(donateurId);

        verifierModificationAutorisee(donateur);

        if (repository.existsByNniAndIdNot(
                nni, donateurId
        )) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ce NNI est déjà utilisé"
            );
        }

        donateur.setNni(nni);
        donateur.setNom(nom.trim());
        donateur.setPrenom(prenom.trim());

        donateur.setStatutVerification(
                StatutVerificationDonateur.INCOMPLET
        );

        donateur.setMotifRejet(null);
        donateur.setDateValidation(null);

        return repository.save(donateur);
    }

    private void verifierModificationAutorisee(
            DonateurExterne donateur
    ) {

        var statut = donateur.getStatutVerification();

        if (statut != StatutVerificationDonateur.INCOMPLET
                && statut != StatutVerificationDonateur.REJETE) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "La modification du dossier est interdite"
            );
        }
    }


    @Transactional
    public DonateurExterne enregistrerDocuments(
            Long donateurId,
            MultipartFile recto,
            MultipartFile verso
    ) {

        DonateurExterne donateur = recupererPourModification(
                donateurId
        );

        verifierModificationAutorisee(donateur);

        String ancienRecto =
                donateur.getCarteIdentiteRecto();

        String ancienVerso =
                donateur.getCarteIdentiteVerso();

        String nouveauRecto = storageService
                .enregistrerDocument(
                        donateurId,
                        "recto",
                        recto
                );

        supprimerEnCasDeRollback(nouveauRecto);

        String nouveauVerso = storageService
                .enregistrerDocument(
                        donateurId,
                        "verso",
                        verso
                );

        supprimerEnCasDeRollback(nouveauVerso);

        donateur.setCarteIdentiteRecto(nouveauRecto);
        donateur.setCarteIdentiteVerso(nouveauVerso);

        donateur.setStatutVerification(
                StatutVerificationDonateur.INCOMPLET
        );

        donateur.setMotifRejet(null);
        donateur.setDateValidation(null);

        DonateurExterne resultat =
                repository.saveAndFlush(donateur);

        // Supprimer les anciennes photos uniquement
        // après validation de la transaction MySQL
        TransactionSynchronizationManager
                .registerSynchronization(
                        new TransactionSynchronization() {

                            @Override
                            public void afterCommit() {

                                supprimerSansErreur(ancienRecto);
                                supprimerSansErreur(ancienVerso);
                            }
                        }
                );

        return resultat;
    }

    private DonateurExterne recupererPourModification(
            Long donateurId
    ) {

        return repository.findByIdForUpdate(donateurId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Donateur introuvable"
                        )
                );
    }

    private void supprimerEnCasDeRollback(String key) {

        TransactionSynchronizationManager
                .registerSynchronization(
                        new TransactionSynchronization() {

                            @Override
                            public void afterCompletion(int status) {

                                if (status == STATUS_ROLLED_BACK) {

                                    supprimerSansErreur(key);
                                }
                            }
                        }
                );
    }

    private void supprimerSansErreur(String key) {

        try {

            storageService.supprimerDocument(key);

        } catch (Exception e) {

            logger.warn(
                    "Échec de suppression d'un document S3"
            );
        }
    }

    @Transactional
    public DonateurExterne soumettreDossier(
            Long donateurId
    ) {

        DonateurExterne donateur =
                recupererPourModification(donateurId);

        verifierModificationAutorisee(donateur);

        if (!donateur.dossierComplet()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Veuillez compléter votre dossier"
            );
        }

        donateur.setStatutVerification(
                StatutVerificationDonateur
                        .EN_ATTENTE_VALIDATION
        );

        donateur.setMotifRejet(null);

        return repository.save(donateur);
    }
}