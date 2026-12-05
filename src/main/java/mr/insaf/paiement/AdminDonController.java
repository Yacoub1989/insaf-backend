package mr.insaf.paiement;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@Validated
@RequestMapping("/api/admin/dons")
public class AdminDonController {

    private final AdminDonService service;

    public AdminDonController(AdminDonService service) {
        this.service = service;
    }

    // Liste de tous les dons
    @GetMapping
    public AdminDonService.PageDons dons(
            @RequestParam(defaultValue = "0")
            @Min(0) int page,

            @RequestParam(defaultValue = "20")
            @Min(1) @Max(100) int taille
    ) {
        return service.listerDons(page, taille);
    }

    // Historique des transactions
    @GetMapping("/transactions")
    public AdminDonService.PageTransactions transactions(
            @RequestParam(defaultValue = "0")
            @Min(0) int page,

            @RequestParam(defaultValue = "20")
            @Min(1) @Max(100) int taille
    ) {
        return service.listerTransactions(page, taille);
    }

    // Statistiques des dons
    @GetMapping("/statistiques")
    public AdminDonService.Statistiques statistiques() {
        return service.statistiques();
    }

    // Dons en attente de validation
    @GetMapping("/en-attente")
    public AdminDonService.PageDons donsEnAttente(
            @RequestParam(defaultValue = "0")
            @Min(0) int page,

            @RequestParam(defaultValue = "20")
            @Min(1) @Max(100) int taille
    ) {
        return service.listerDonsEnAttente(page, taille);
    }

    // Consultation d'un don
    @GetMapping("/{id}")
    public AdminDonService.DonVue recupererDon(
            @PathVariable Long id
    ) {
        return service.recupererDon(id);
    }

    // Validation administrative
    @PutMapping("/{id}/valider")
    public AdminDonService.DonVue validerDon(
            @PathVariable Long id
    ) {
        return service.validerDon(id);
    }

    // Données nécessaires au rejet
    public record RejetInput(

            @NotBlank
            @Size(max = 500)
            String motif

    ) {}

    // Rejet administratif
    @PutMapping("/{id}/rejeter")
    public AdminDonService.DonVue rejeterDon(
            @PathVariable Long id,
            @Valid @RequestBody RejetInput input
    ) {
        return service.rejeterDon(id, input.motif());
    }
}