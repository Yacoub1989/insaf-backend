package mr.insaf.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import mr.insaf.auth.CurrentUserService;
import mr.insaf.model.DonateurExterne;
import mr.insaf.model.StatutVerificationDonateur;
import mr.insaf.service.DonateurExterneService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/donateurs")
public class DonateurExterneController {

    private final CurrentUserService currentUser;

    private final DonateurExterneService service;

    private final BigDecimal seuilValidation;

    public DonateurExterneController(
            CurrentUserService currentUser,
            DonateurExterneService service,

            @Value("${app.dons.seuil-validation:100000}")
            BigDecimal seuilValidation
    ) {

        this.currentUser = currentUser;
        this.service = service;
        this.seuilValidation = seuilValidation;

        if (seuilValidation.signum() <= 0) {

            throw new IllegalArgumentException(
                    "Seuil de validation invalide"
            );
        }
    }

    // ==========================================
    // INFORMATIONS PERSONNELLES
    // ==========================================

    public record ProfilInput(

            @NotBlank
            @Size(max = 120)
            String nom,

            @NotBlank
            @Size(max = 120)
            String prenom

    ) {}

    // ==========================================
    // REPONSE DU PROFIL DONATEUR
    // ==========================================

    public record ProfilResponse(

            Long id,
            String telephone,
            String nni,
            String nom,
            String prenom,

            boolean rectoDisponible,
            boolean versoDisponible,

            StatutVerificationDonateur statutVerification,

            String motifRejet,

            boolean dossierComplet,

            boolean peutFaireUnDon,

            boolean peutFaireUnDonSuperieurAuSeuil,

            BigDecimal seuilValidationDon

    ) {}

    // ==========================================
    // RECUPERER LE PROFIL CONNECTE
    // ==========================================

    @GetMapping("/me")
    public ProfilResponse me() {

        Long donateurId = requireDonateurId();

        return convertir(
                service.recuperer(donateurId)
        );
    }

    // ==========================================
    // ENREGISTRER LE NOM ET LE PRENOM
    // ==========================================

    @PutMapping("/profil")
    public ProfilResponse modifierProfil(
            @Valid @RequestBody ProfilInput input
    ) {

        Long donateurId = requireDonateurId();

        DonateurExterne donateur =
                service.modifierProfil(
                        donateurId,
                        null,
                        input.nom(),
                        input.prenom()
                );

        return convertir(donateur);
    }

    // ==========================================
    // ENREGISTRER LA PIECE D'IDENTITE
    // ==========================================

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

    // ==========================================
    // ANCIENNE API CONSERVEE TEMPORAIREMENT
    // ==========================================

    @PostMapping("/soumettre")
    public ProfilResponse soumettreDossier() {

        Long donateurId = requireDonateurId();

        return convertir(
                service.soumettreDossier(donateurId)
        );
    }

    // ==========================================
    // VERIFIER LE DONATEUR CONNECTE
    // ==========================================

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

    // ==========================================
    // CONVERSION DE L'ENTITE EN DTO
    // ==========================================

    private ProfilResponse convertir(
            DonateurExterne donateur
    ) {

        return new ProfilResponse(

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

                donateur.dossierComplet(),

                donateur.peutFaireUnDonSimple(),

                donateur.peutFaireUnDonSuperieurAuSeuil(),

                seuilValidation
        );
    }

    private boolean disponible(String valeur) {

        return valeur != null && !valeur.isBlank();
    }
}