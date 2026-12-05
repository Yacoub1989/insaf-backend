package mr.insaf.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import mr.insaf.auth.CurrentUserService;
import mr.insaf.model.DonateurExterne;
import mr.insaf.model.StatutVerificationDonateur;
import mr.insaf.service.DonateurExterneService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/donateurs")
public class DonateurExterneController {

    private final CurrentUserService currentUser;

    private final DonateurExterneService service;

    private static final Logger logger =
            LoggerFactory.getLogger(
                    DonateurExterneController.class
            );

    public DonateurExterneController(
            CurrentUserService currentUser,
            DonateurExterneService service
    ) {
        this.currentUser = currentUser;
        this.service = service;
    }

    public record ProfilInput(

            @NotBlank
            @Pattern(regexp = "[0-9]{10}")
            String nni,

            @NotBlank
            @Size(max = 120)
            String nom,

            @NotBlank
            @Size(max = 120)
            String prenom

    ) {}

    public record ProfilResponse(
            Long id,
            String telephone,
            String nni,
            String nom,
            String prenom,
            boolean rectoDisponible,
            boolean versoDisponible,
            StatutVerificationDonateur statutVerification,
            String motifRejet
    ) {}

    @GetMapping("/me")
    public ProfilResponse me() {

        Long donateurId = requireDonateurId();

        return convertir(
                service.recuperer(donateurId)
        );
    }

    @PutMapping("/profil")
    public ProfilResponse modifierProfil(
            @Valid @RequestBody ProfilInput input
    ) {

        Long donateurId = requireDonateurId();

        DonateurExterne donateur =
                service.modifierProfil(
                        donateurId,
                        input.nni(),
                        input.nom(),
                        input.prenom()
                );

        return convertir(donateur);
    }

    private Long requireDonateurId() {

        var user = currentUser.requireUser();

        if (!user.roles().contains("DONATEUR")
                || user.donateurId() == null) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN
            );
        }

        return user.donateurId();
    }

    private ProfilResponse convertir(
            DonateurExterne donateur
    ) {

        return new ProfilResponse(
                donateur.getId(),
                donateur.getTelephone(),
                donateur.getNni(),
                donateur.getNom(),
                donateur.getPrenom(),
                disponible(donateur.getCarteIdentiteRecto()),
                disponible(donateur.getCarteIdentiteVerso()),
                donateur.getStatutVerification(),
                donateur.getMotifRejet()
        );
    }

    private boolean disponible(String valeur) {

        return valeur != null && !valeur.isBlank();
    }

    @PostMapping(
            value = "/documents",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ProfilResponse enregistrerDocuments(

            @RequestParam("recto") MultipartFile recto,

            @RequestParam("verso") MultipartFile verso

    ) {

        Long donateurId = requireDonateurId();

        DonateurExterne donateur =
                service.enregistrerDocuments(
                        donateurId,
                        recto,
                        verso
                );

        return convertir(donateur);
    }


    @PostMapping("/soumettre")
    public ProfilResponse soumettreDossier() {
        logger.info(
                "SOUMISSION - Entree dans le service 1 : {}",1
        );

        Long donateurId = requireDonateurId();

        logger.info(
                "SOUMISSION - Entree dans le service : {}",
                donateurId
        );

        return convertir(
                service.soumettreDossier(donateurId)
        );
    }


}