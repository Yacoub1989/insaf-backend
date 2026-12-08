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

    // ==========================================
    // LISTER LES DONATEURS
    // ==========================================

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

    // ==========================================
    // CONSULTER UN DONATEUR
    // ==========================================

    @Transactional(readOnly = true)
    public DonateurExterne recuperer(
            Long donateurId
    ) {

        return repository.findById(donateurId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Donateur introuvable"
                        )
                );
    }

    // ==========================================
    // CONSULTER UNE PIECE D'IDENTITE
    // ==========================================

    public S3StorageService.DocumentS3 recupererDocument(
            Long donateurId,
            String face
    ) {

        DonateurExterne donateur =
                recuperer(donateurId);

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

        // Vérifier que le document appartient
        // effectivement au donateur.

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