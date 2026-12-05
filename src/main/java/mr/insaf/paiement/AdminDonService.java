package mr.insaf.paiement;


import mr.insaf.auth.CurrentUserService;
import mr.insaf.model.Don;
import mr.insaf.repository.DonRepository;

import mr.insaf.repository.TransactionDonRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import mr.insaf.model.StatutValidationDon;
import java.time.LocalDateTime;

import java.math.BigDecimal;
import java.util.List;

@Service
public class AdminDonService {

    private final CurrentUserService currentUser;
    private final DonRepository dons;
    private final TransactionDonRepository transactions;
    private final JdbcTemplate jdbc;

    public AdminDonService(
            CurrentUserService currentUser,
            DonRepository dons,
            TransactionDonRepository transactions,
            JdbcTemplate jdbc
    ) {
        this.currentUser = currentUser;
        this.dons = dons;
        this.transactions = transactions;
        this.jdbc = jdbc;
    }

    public record DonVue(
            Long id,
            String nomDonateur,
            BigDecimal montant,
            String statut,
            String description,
            Long militantId,
            String referencePaiement,
            Long donateurId,
            StatutValidationDon statutValidation,
            Long validePar,
            LocalDateTime dateValidation,
            String motifRejet
    ) {}

    public record PageDons(
            List<DonVue> dons,
            int page,
            boolean pageSuivante
    ) {}

    public record PageTransactions(
            List<PaiementDonService.Vue> transactions,
            int page,
            boolean pageSuivante
    ) {}

    public record Statistiques(
            long nombreDonsConfirmes,
            BigDecimal montantDonsConfirmes,
            long nombreTransactionsSimulees,
            BigDecimal montantSimuleConfirme,
            long nombreTransactionsReelles,
            BigDecimal montantReelConfirme
    ) {}

    @Transactional(readOnly = true)
    public PageDons listerDons(int page, int taille) {
        administrateur();
        verifierPagination(page, taille);

        var resultat = dons.rechercherDonsAdmin(
                PageRequest.of(
                        page,
                        taille,
                        Sort.by(Sort.Direction.DESC, "id")
                )
        );

        return new PageDons(
                resultat.getContent().stream()
                        .map(AdminDonService::vueDon)
                        .toList(),
                page,
                resultat.hasNext()
        );
    }

    @Transactional(readOnly = true)
    public PageTransactions listerTransactions(
            int page,
            int taille
    ) {
        administrateur();
        verifierPagination(page, taille);

        var resultat = transactions.findAll(
                PageRequest.of(
                        page,
                        taille,
                        Sort.by(
                                Sort.Direction.DESC,
                                "creeLe",
                                "id"
                        )
                )
        );

        return new PageTransactions(
                resultat.getContent().stream()
                        .map(AdminDonService::vueTransaction)
                        .toList(),
                page,
                resultat.hasNext()
        );
    }

    @Transactional(readOnly = true)
    public Statistiques statistiques() {
        administrateur();

        var donsConfirmes = jdbc.queryForMap("""
            SELECT
                COUNT(*) AS nombre,
                COALESCE(SUM(montant), 0) AS montant
            FROM don
            WHERE statut = 'CONFIRME'
            """);

        var simulations = jdbc.queryForMap("""
            SELECT
                COUNT(*) AS nombre,
                COALESCE(SUM(montant), 0) AS montant
            FROM transaction_don
            WHERE statut = 'CONFIRME'
              AND simule = 1
            """);

        var reels = jdbc.queryForMap("""
            SELECT
                COUNT(*) AS nombre,
                COALESCE(SUM(montant), 0) AS montant
            FROM transaction_don
            WHERE statut = 'CONFIRME'
              AND simule = 0
            """);

        return new Statistiques(
                ((Number) donsConfirmes.get("nombre")).longValue(),
                (BigDecimal) donsConfirmes.get("montant"),

                ((Number) simulations.get("nombre")).longValue(),
                (BigDecimal) simulations.get("montant"),

                ((Number) reels.get("nombre")).longValue(),
                (BigDecimal) reels.get("montant")
        );
    }

    private void administrateur() {
        var user = currentUser.requireUser();

        if (!user.roles().contains("ADMIN")) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Accès réservé à l'administrateur"
            );
        }
    }

    private static void verifierPagination(
            int page,
            int taille
    ) {
        if (page < 0 || taille < 1 || taille > 100) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Pagination invalide"
            );
        }
    }


    private static DonVue vueDon(
            DonRepository.DonAdminProjection d
    ) {
        return new DonVue(
                d.getId(),
                d.getNomDonateur(),
                d.getMontant(),
                d.getStatut(),
                d.getDescription(),
                d.getMilitantId(),
                d.getReferencePaiement(),
                d.getDonateurId(),
                d.getStatutValidation(),
                d.getValidePar(),
                d.getDateValidation(),
                d.getMotifRejet()
        );
    }


    private static PaiementDonService.Vue vueTransaction(
            TransactionDon t
    ) {
        return new PaiementDonService.Vue(
                t.reference,
                t.donId,
                t.montant,
                t.devise,
                t.operateur,
                t.statut,
                t.simule,
                t.creeLe,
                t.confirmeLe
        );
    }

    private static DonVue vueDon(Don d) {

        return new DonVue(
                d.id,
                d.nomDonateur,
                d.montant,
                d.statut,
                d.description,
                d.militant != null
                        ? d.militant.id : null,
                d.referencePaiement,
                d.donateur != null
                        ? d.donateur.getId() : null,
                d.statutValidation,
                d.validePar,
                d.dateValidation,
                d.motifRejet
        );
    }

    @Transactional(readOnly = true)
    public PageDons listerDonsEnAttente(
            int page,
            int taille
    ) {

        administrateur();

        verifierPagination(page, taille);

        var resultat = dons.findByStatutValidation(
                StatutValidationDon.EN_ATTENTE_VALIDATION,
                PageRequest.of(
                        page,
                        taille,
                        Sort.by(Sort.Direction.DESC, "id")
                )
        );

        return new PageDons(
                resultat.getContent()
                        .stream()
                        .filter(d -> "EN_ATTENTE".equals(d.statut)
                                && d.referencePaiement == null)
                        .map(AdminDonService::vueDon)
                        .toList(),
                page,
                resultat.hasNext()
        );
    }

    @Transactional(readOnly = true)
    public DonVue recupererDon(Long donId) {

        administrateur();

        Don don = dons.findById(donId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Don introuvable"
                        )
                );

        return vueDon(don);
    }

    @Transactional
    public DonVue validerDon(Long donId) {

        Long administrateurId = recupererAdministrateurId();

        Don don = dons.findByIdForUpdate(donId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Don introuvable"
                        )
                );

        verifierDonEnAttente(don);

        don.statutValidation = StatutValidationDon.VALIDE;

        don.validePar = administrateurId;

        don.dateValidation = LocalDateTime.now();

        don.motifRejet = null;

        return vueDon(dons.saveAndFlush(don));
    }

    @Transactional
    public DonVue rejeterDon(
            Long donId,
            String motif
    ) {

        Long administrateurId = recupererAdministrateurId();

        if (motif == null
                || motif.isBlank()
                || motif.trim().length() > 500) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Motif de rejet invalide"
            );
        }

        Don don = dons.findByIdForUpdate(donId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Don introuvable"
                        )
                );

        verifierDonEnAttente(don);

        don.statutValidation = StatutValidationDon.REJETE;

        don.validePar = administrateurId;

        don.dateValidation = LocalDateTime.now();

        don.motifRejet = motif.trim();

        return vueDon(dons.saveAndFlush(don));
    }

    private void verifierDonEnAttente(Don don) {

        if (don.statutValidation !=
                StatutValidationDon.EN_ATTENTE_VALIDATION) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ce don n'est pas en attente de validation"
            );
        }

        if (!"EN_ATTENTE".equals(don.statut)
                || don.referencePaiement != null) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ce don possède déjà un paiement "
                            + "ou n'est plus en attente"
            );
        }
    }

    private Long recupererAdministrateurId() {

        administrateur();

        var user = currentUser.requireUser();

        String subject = user.subject();

        if (subject == null
                || !subject.startsWith("db:")) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Administrateur non reconnu"
            );
        }

        try {

            return Long.parseLong(subject.substring(3));

        } catch (NumberFormatException e) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Identifiant administrateur invalide"
            );
        }
    }
}
