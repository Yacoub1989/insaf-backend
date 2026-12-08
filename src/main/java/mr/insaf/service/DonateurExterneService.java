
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

    // ==========================================
    // RECUPERATION DU DONATEUR
    // ==========================================

    public DonateurExterne recuperer(Long donateurId) {

        return repository.findById(donateurId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Donateur introuvable"
                        )
                );
    }

    // ==========================================
    // MODIFICATION DES INFORMATIONS PERSONNELLES
    // ==========================================

    @Transactional
    public DonateurExterne modifierProfil(
            Long donateurId,
            String nni,
            String nom,
            String prenom
    ) {

        DonateurExterne donateur =
                recupererPourModification(donateurId);

        verifierModificationAutorisee(donateur);

        // Le NNI doit provenir de l'authentification OTP

        if (donateur.getNni() == null
                || !donateur.getNni().matches("[0-9]{10}")) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Veuillez vous reconnecter avec votre NNI"
            );
        }

        // Interdire toute modification du NNI

        if (nni != null
                && !donateur.getNni().equals(nni.trim())) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "La modification du NNI est interdite"
            );
        }

        // La pièce d'identité doit être enregistrée
        // avant les informations personnelles

        if (!documentsDisponibles(donateur)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Veuillez ajouter votre pièce d'identité"
            );
        }

        if (nom == null
                || nom.isBlank()
                || nom.trim().length() > 120
                || prenom == null
                || prenom.isBlank()
                || prenom.trim().length() > 120) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Veuillez renseigner votre nom et prénom"
            );
        }

        // Le NNI n'est jamais modifié ici

        donateur.setNom(nom.trim());
        donateur.setPrenom(prenom.trim());

        // Calcul automatique du statut

        donateur.actualiserStatutDossier();

        return repository.save(donateur);
    }

    // ==========================================
    // VERIFICATION DES AUTORISATIONS
    // ==========================================

    private void verifierModificationAutorisee(
            DonateurExterne donateur
    ) {

        var statut = donateur.getStatutVerification();

        if (statut ==
                StatutVerificationDonateur.SUSPENDU) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Votre compte est suspendu"
            );
        }

        if (statut ==
                StatutVerificationDonateur.COMPLET

                || statut ==
                StatutVerificationDonateur.VALIDE) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Votre dossier est déjà complet"
            );
        }
    }

    // ==========================================
    // VERIFICATION DES DOCUMENTS
    // ==========================================

    private boolean documentsDisponibles(
            DonateurExterne donateur
    ) {

        return donateur.getCarteIdentiteRecto() != null

                && !donateur.getCarteIdentiteRecto()
                .isBlank()

                && donateur.getCarteIdentiteVerso() != null

                && !donateur.getCarteIdentiteVerso()
                .isBlank();
    }

    // ==========================================
    // ENREGISTREMENT DES DOCUMENTS S3
    // ==========================================

    @Transactional
    public DonateurExterne enregistrerDocuments(
            Long donateurId,
            MultipartFile recto,
            MultipartFile verso
    ) {

        DonateurExterne donateur =
                recupererPourModification(donateurId);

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

        // Si le nom et le prénom sont déjà renseignés,
        // le dossier peut devenir automatiquement complet

        donateur.actualiserStatutDossier();

        DonateurExterne resultat =
                repository.saveAndFlush(donateur);

        // Suppression des anciennes photos uniquement
        // après confirmation de la transaction MySQL

        TransactionSynchronizationManager
                .registerSynchronization(
                        new TransactionSynchronization() {

                            @Override
                            public void afterCommit() {

                                supprimerSansErreur(
                                        ancienRecto
                                );

                                supprimerSansErreur(
                                        ancienVerso
                                );
                            }
                        }
                );

        return resultat;
    }

    // ==========================================
    // VERROUILLAGE DU DONATEUR
    // ==========================================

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

    // ==========================================
    // GESTION DES TRANSACTIONS S3
    // ==========================================

    private void supprimerEnCasDeRollback(String key) {

        TransactionSynchronizationManager
                .registerSynchronization(
                        new TransactionSynchronization() {

                            @Override
                            public void afterCompletion(
                                    int status
                            ) {

                                if (status ==
                                        STATUS_ROLLED_BACK) {

                                    supprimerSansErreur(key);
                                }
                            }
                        }
                );
    }

    private void supprimerSansErreur(String key) {

        if (key == null || key.isBlank()) {

            return;
        }

        try {

            storageService.supprimerDocument(key);

        } catch (Exception e) {

            logger.warn(
                    "Échec de suppression d'un document S3"
            );
        }
    }

    // ==========================================
    // ANCIENNE API DE SOUMISSION
    // Conservée temporairement pour compatibilité
    // ==========================================

    @Transactional
    public DonateurExterne soumettreDossier(
            Long donateurId
    ) {

        DonateurExterne donateur =
                recupererPourModification(donateurId);

        if (donateur.getStatutVerification() ==
                StatutVerificationDonateur.SUSPENDU) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Votre compte est suspendu"
            );
        }

        if (!donateur.dossierComplet()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Veuillez compléter votre dossier"
            );
        }

        donateur.actualiserStatutDossier();

        return repository.save(donateur);
    }
}
