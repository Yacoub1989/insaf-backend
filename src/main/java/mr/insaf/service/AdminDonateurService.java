package mr.insaf.service;

import mr.insaf.model.DonateurExterne;
import mr.insaf.model.StatutVerificationDonateur;
import mr.insaf.repository.DonateurExterneRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;

@Service
public class AdminDonateurService {

    private final DonateurExterneRepository repository;

    private final S3StorageService storageService;

    public AdminDonateurService(
            DonateurExterneRepository repository,
            S3StorageService storageService
    ) {
        this.repository = repository;
        this.storageService = storageService;
    }

    @Transactional(readOnly = true)
    public Page<DonateurExterne> lister(
            StatutVerificationDonateur statut,
            Pageable pageable
    ) {

        if (statut == null) {
            return repository.findAll(pageable);
        }

        return repository.findByStatutVerification(
                statut,
                pageable
        );
    }

    @Transactional(readOnly = true)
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
    public DonateurExterne valider(
            Long donateurId,
            Long administrateurId
    ) {

        DonateurExterne donateur =
                recupererPourModification(donateurId);

        verifierDossierEnAttente(donateur);

        if (!donateur.dossierComplet()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Le dossier est incomplet"
            );
        }

        donateur.setStatutVerification(
                StatutVerificationDonateur.VALIDE
        );

        donateur.setValidePar(administrateurId);

        donateur.setDateValidation(
                LocalDateTime.now()
        );

        donateur.setMotifRejet(null);

        return repository.saveAndFlush(donateur);
    }

    @Transactional
    public DonateurExterne rejeter(
            Long donateurId,
            Long administrateurId,
            String motif
    ) {

        if (motif == null
                || motif.isBlank()
                || motif.trim().length() > 500) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Le motif de rejet est obligatoire "
                            + "et limité à 500 caractères"
            );
        }

        DonateurExterne donateur =
                recupererPourModification(donateurId);

        verifierDossierEnAttente(donateur);

        donateur.setStatutVerification(
                StatutVerificationDonateur.REJETE
        );

        donateur.setMotifRejet(motif.trim());

        donateur.setValidePar(administrateurId);

        donateur.setDateValidation(
                LocalDateTime.now()
        );

        return repository.saveAndFlush(donateur);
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

    private void verifierDossierEnAttente(
            DonateurExterne donateur
    ) {

        if (donateur.getStatutVerification()
                != StatutVerificationDonateur
                .EN_ATTENTE_VALIDATION) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ce dossier n'est pas en attente "
                            + "de validation"
            );
        }
    }

    public S3StorageService.DocumentS3 recupererDocument(
            Long donateurId,
            String face
    ) {

        DonateurExterne donateur = recuperer(donateurId);

        String key = switch (face) {

            case "recto" ->
                    donateur.getCarteIdentiteRecto();

            case "verso" ->
                    donateur.getCarteIdentiteVerso();

            default ->
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "Face du document invalide"
                    );
        };

        if (key == null || key.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Document introuvable"
            );
        }

        if (!key.startsWith(
                "donateurs/" + donateurId + "/"
        )) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Document non autorisé"
            );
        }

        return storageService.recupererDocument(key);
    }
}