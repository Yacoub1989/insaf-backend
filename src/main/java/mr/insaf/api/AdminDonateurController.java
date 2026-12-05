package mr.insaf.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import mr.insaf.auth.CurrentUserService;
import mr.insaf.model.DonateurExterne;
import mr.insaf.model.StatutVerificationDonateur;
import mr.insaf.service.AdminDonateurService;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import mr.insaf.service.S3StorageService;

import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.http.HttpHeaders;
import org.springframework.http.CacheControl;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/admin/donateurs")
public class AdminDonateurController {

    private final AdminDonateurService service;

    private final CurrentUserService currentUser;

    public AdminDonateurController(
            AdminDonateurService service,
            CurrentUserService currentUser
    ) {
        this.service = service;
        this.currentUser = currentUser;
    }

    public record RejetInput(

            @NotBlank
            @Size(max = 500)
            String motif

    ) {}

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
            LocalDateTime dateValidation
    ) {}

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

    @GetMapping("/{id}")
    public DonateurResponse recuperer(
            @PathVariable Long id
    ) {

        requireAdministrateurId();

        return convertir(service.recuperer(id));
    }

    @PutMapping("/{id}/valider")
    public DonateurResponse valider(
            @PathVariable Long id
    ) {

        Long administrateurId =
                requireAdministrateurId();

        return convertir(
                service.valider(id, administrateurId)
        );
    }

    @PutMapping("/{id}/rejeter")
    public DonateurResponse rejeter(

            @PathVariable Long id,

            @Valid @RequestBody RejetInput input

    ) {

        Long administrateurId =
                requireAdministrateurId();

        return convertir(
                service.rejeter(
                        id,
                        administrateurId,
                        input.motif()
                )
        );
    }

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

            return Long.parseLong(
                    subject.substring(3)
            );

        } catch (NumberFormatException e) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Identifiant administrateur invalide"
            );
        }
    }

    private DonateurResponse convertir(
            DonateurExterne donateur
    ) {

        return new DonateurResponse(
                donateur.getId(),
                donateur.getTelephone(),
                donateur.getNni(),
                donateur.getNom(),
                donateur.getPrenom(),
                disponible(donateur.getCarteIdentiteRecto()),
                disponible(donateur.getCarteIdentiteVerso()),
                donateur.getStatutVerification(),
                donateur.getMotifRejet(),
                donateur.getValidePar(),
                donateur.getDateValidation()
        );
    }

    private boolean disponible(String valeur) {

        return valeur != null && !valeur.isBlank();
    }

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

                .cacheControl(CacheControl.noStore())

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
}