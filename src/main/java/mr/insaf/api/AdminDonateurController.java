package mr.insaf.api;

import mr.insaf.auth.CurrentUserService;
import mr.insaf.model.DonateurExterne;
import mr.insaf.model.StatutVerificationDonateur;
import mr.insaf.service.AdminDonateurService;
import mr.insaf.service.S3StorageService;

import org.springframework.beans.factory.annotation.Value;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.http.HttpHeaders;
import org.springframework.http.CacheControl;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/admin/donateurs")
public class AdminDonateurController {

    private final AdminDonateurService service;

    private final CurrentUserService currentUser;

    private final BigDecimal seuilValidation;

    public AdminDonateurController(
            AdminDonateurService service,
            CurrentUserService currentUser,

            @Value("${app.dons.seuil-validation:100000}")
            BigDecimal seuilValidation
    ) {

        this.service = service;
        this.currentUser = currentUser;
        this.seuilValidation = seuilValidation;

        if (seuilValidation.signum() <= 0) {

            throw new IllegalArgumentException(
                    "Seuil de validation invalide"
            );
        }
    }

    // ==========================================
    // REPONSE DONATEUR
    // ==========================================

    public record DonateurResponse(

            Long id,

            String telephone,

            String nni,

            String nom,

            String prenom,

            boolean rectoDisponible,

            boolean versoDisponible,

            StatutVerificationDonateur statutVerification,

            String motifRejet,

            Long validePar,

            LocalDateTime dateValidation,

            boolean dossierComplet,

            boolean peutFaireUnDon,

            boolean peutFaireUnDonSuperieurAuSeuil,

            BigDecimal seuilValidationDon,

            LocalDateTime createdAt,

            LocalDateTime updatedAt

    ) {}

    // ==========================================
    // LISTER LES DONATEURS
    // ==========================================

    @GetMapping
    public Page<DonateurResponse> lister(

            @RequestParam(required = false)
            StatutVerificationDonateur statut,

            @RequestParam(defaultValue = "0")
            int page,

            @RequestParam(defaultValue = "20")
            int size

    ) {

        requireAdministrateurId();

        if (page < 0 || size < 1 || size > 100) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Pagination invalide"
            );
        }

        PageRequest pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "id")
        );

        return service.lister(statut, pageable)
                .map(this::convertir);
    }

    // ==========================================
    // CONSULTER UN DONATEUR
    // ==========================================

    @GetMapping("/{id}")
    public DonateurResponse recuperer(
            @PathVariable Long id
    ) {

        requireAdministrateurId();

        return convertir(
                service.recuperer(id)
        );
    }

    // ==========================================
    // CONSULTER UNE PIECE D'IDENTITE
    // ==========================================

    @GetMapping("/{id}/documents/{face}")
    public ResponseEntity<byte[]> recupererDocument(

            @PathVariable Long id,

            @PathVariable String face

    ) {

        requireAdministrateurId();

        S3StorageService.DocumentS3 document =
                service.recupererDocument(id, face);

        return ResponseEntity.ok()

                .contentType(
                        MediaType.parseMediaType(
                                document.contentType()
                        )
                )

                .contentLength(
                        document.contenu().length
                )

                .cacheControl(
                        CacheControl.noStore()
                )

                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "inline"
                )

                .header(
                        "X-Content-Type-Options",
                        "nosniff"
                )

                .body(document.contenu());
    }

    // ==========================================
    // VERIFIER L'ADMINISTRATEUR CONNECTE
    // ==========================================

    private Long requireAdministrateurId() {

        var user = currentUser.requireUser();

        if (!user.roles().contains("ADMIN")) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN
            );
        }

        String subject = user.subject();

        if (subject == null
                || !subject.startsWith("db:")) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Administrateur non identifié"
            );
        }

        try {

            Long administrateurId =
                    Long.parseLong(
                            subject.substring(3)
                    );

            if (administrateurId <= 0) {

                throw new NumberFormatException();
            }

            return administrateurId;

        } catch (NumberFormatException e) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Identifiant administrateur invalide"
            );
        }
    }

    // ==========================================
    // CONVERSION DE L'ENTITE EN DTO
    // ==========================================

    private DonateurResponse convertir(
            DonateurExterne donateur
    ) {

        return new DonateurResponse(

                donateur.getId(),

                donateur.getTelephone(),

                donateur.getNni(),

                donateur.getNom(),

                donateur.getPrenom(),

                disponible(
                        donateur.getCarteIdentiteRecto()
                ),

                disponible(
                        donateur.getCarteIdentiteVerso()
                ),

                donateur.getStatutVerification(),

                donateur.getMotifRejet(),

                donateur.getValidePar(),

                donateur.getDateValidation(),

                donateur.dossierComplet(),

                donateur.peutFaireUnDonSimple(),

                donateur.peutFaireUnDonSuperieurAuSeuil(),

                seuilValidation,

                donateur.getCreatedAt(),

                donateur.getUpdatedAt()
        );
    }

    private boolean disponible(String valeur) {

        return valeur != null && !valeur.isBlank();
    }
}