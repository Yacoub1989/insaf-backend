package mr.insaf.service;

import mr.insaf.repository.DashboardRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.math.BigDecimal;

@Service
public class AdminDashboardService {

    private final DashboardRepository repository;

    public AdminDashboardService(
            DashboardRepository repository
    ) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public DashboardVue recupererDashboard() {

        // ==========================================
        // COTISATIONS
        // ==========================================

        CotisationsVue cotisations = new CotisationsVue(

                repository.totalCotisationsDues(),

                repository.totalCotisationsCollectees(),

                repository.totalCotisationsSimulees(),

                repository.totalCotisationsRestantes(),

                repository.nombreEcheancesPayees(),

                repository.nombreEcheancesNonSoldees(),

                repository.nombreEcheancesEnRetard()
        );

        // ==========================================
        // DONS
        // ==========================================

        DonsVue dons = new DonsVue(

                repository.totalDonsCollectes(),

                repository.totalDonsSimules(),

                repository.nombreDonsEnAttenteValidation(),

                repository.montantDonsEnAttenteValidation(),

                repository.nombreDonsAutorisesNonPayes(),

                repository.nombreDonsRejetes()
        );

        // ==========================================
        // DONATEURS EXTERNES
        // ==========================================

        DonateursVue donateurs = new DonateursVue(

                repository.nombreDonateurs(),

                repository.nombreDonateursComplets(),

                repository.nombreDonateursIncomplets(),

                repository.nombreDonateursSuspendus()
        );

        // ==========================================
        // RECETTES
        // ==========================================

        BigDecimal recettesReelles =
                cotisations.montantCollecte()
                        .add(dons.montantCollecte());

        BigDecimal recettesSimulees =
                cotisations.montantSimule()
                        .add(dons.montantSimule());

        RecettesVue recettes = new RecettesVue(

                recettesReelles,

                recettesSimulees
        );

        // ==========================================
        // MILITANTS
        // ==========================================

        long nombreMilitants =
                repository.nombreMilitants();

        // ==========================================
        // DASHBOARD GLOBAL
        // ==========================================

        return new DashboardVue(

                cotisations,

                dons,

                donateurs,

                recettes,

                nombreMilitants,

                repository.recettesMensuelles()
        );
    }

    // ==========================================
    // DTO COTISATIONS
    // ==========================================

    public record CotisationsVue(

            BigDecimal montantDu,

            BigDecimal montantCollecte,

            BigDecimal montantSimule,

            BigDecimal montantRestant,

            long nombreEcheancesPayees,

            long nombreEcheancesNonSoldees,

            long nombreEcheancesEnRetard

    ) {}

    // ==========================================
    // DTO DONS
    // ==========================================

    public record DonsVue(

            BigDecimal montantCollecte,

            BigDecimal montantSimule,

            long nombreEnAttenteValidation,

            BigDecimal montantEnAttenteValidation,

            long nombreAutorisesNonPayes,

            long nombreRejetes

    ) {}

    // ==========================================
    // DTO DONATEURS
    // ==========================================

    public record DonateursVue(

            long nombreTotal,

            long nombreComplets,

            long nombreIncomplets,

            long nombreSuspendus

    ) {}

    // ==========================================
    // DTO RECETTES
    // ==========================================

    public record RecettesVue(

            BigDecimal montantReel,

            BigDecimal montantSimule

    ) {}

    // ==========================================
    // DTO DASHBOARD GLOBAL
    // ==========================================

    public record DashboardVue(

            CotisationsVue cotisations,

            DonsVue dons,

            DonateursVue donateurs,

            RecettesVue recettes,

            long nombreMilitants,

            List<DashboardRepository.RecettesMensuelles>
                    recettesMensuelles

    ) {}
}