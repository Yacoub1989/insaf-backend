
package mr.insaf.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.List;

import java.math.BigDecimal;

@Repository
public class DashboardRepository {

    private final JdbcTemplate jdbc;

    public DashboardRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ==========================================
    // COTISATIONS
    // ==========================================

    public BigDecimal totalCotisationsDues() {

        return montant("""
            SELECT COALESCE(SUM(montant_du), 0)
            FROM cotisation_echeance
            """);
    }

    public BigDecimal totalCotisationsCollectees() {

        return montant("""
            SELECT COALESCE(SUM(montant), 0)
            FROM transaction_paiement
            WHERE statut = 'CONFIRME'
              AND simule = 0
            """);
    }

    public BigDecimal totalCotisationsSimulees() {

        return montant("""
            SELECT COALESCE(SUM(montant), 0)
            FROM transaction_paiement
            WHERE statut = 'CONFIRME'
              AND simule = 1
            """);
    }

    public BigDecimal totalCotisationsRestantes() {

        return montant("""
            SELECT COALESCE(
                SUM(montant_du - montant_paye), 0
            )
            FROM cotisation_echeance
            """);
    }

    public long nombreEcheancesPayees() {

        return nombre("""
            SELECT COUNT(*)
            FROM cotisation_echeance
            WHERE montant_paye >= montant_du
            """);
    }

    public long nombreEcheancesNonSoldees() {

        return nombre("""
            SELECT COUNT(*)
            FROM cotisation_echeance
            WHERE montant_paye < montant_du
            """);
    }

    public long nombreEcheancesEnRetard() {

        return nombre("""
            SELECT COUNT(*)
            FROM cotisation_echeance
            WHERE montant_paye < montant_du
              AND date_echeance < CURRENT_DATE
            """);
    }

    // ==========================================
    // DONS
    // ==========================================

    public BigDecimal totalDonsCollectes() {

        return montant("""
            SELECT COALESCE(SUM(montant), 0)
            FROM transaction_don
            WHERE statut = 'CONFIRME'
              AND simule = 0
            """);
    }

    public BigDecimal totalDonsSimules() {

        return montant("""
            SELECT COALESCE(SUM(montant), 0)
            FROM transaction_don
            WHERE statut = 'CONFIRME'
              AND simule = 1
            """);
    }

    public long nombreDonsEnAttenteValidation() {

        return nombre("""
            SELECT COUNT(*)
            FROM don
            WHERE statut_validation =
                  'EN_ATTENTE_VALIDATION'
              AND statut = 'EN_ATTENTE'
              AND reference_paiement IS NULL
            """);
    }

    public BigDecimal montantDonsEnAttenteValidation() {

        return montant("""
            SELECT COALESCE(SUM(montant), 0)
            FROM don
            WHERE statut_validation =
                  'EN_ATTENTE_VALIDATION'
              AND statut = 'EN_ATTENTE'
              AND reference_paiement IS NULL
            """);
    }

    public long nombreDonsAutorisesNonPayes() {

        return nombre("""
            SELECT COUNT(*)
            FROM don
            WHERE statut_validation IN (
                'VALIDE',
                'NON_REQUISE'
            )
              AND statut = 'EN_ATTENTE'
              AND reference_paiement IS NULL
            """);
    }

    public long nombreDonsRejetes() {

        return nombre("""
            SELECT COUNT(*)
            FROM don
            WHERE statut_validation = 'REJETE'
            """);
    }

    // ==========================================
    // DONATEURS EXTERNES
    // ==========================================

// ==========================================
// DONATEURS EXTERNES
// ==========================================

    public long nombreDonateurs() {

        return nombre("""
        SELECT COUNT(*)
        FROM donateur_externe
        """);
    }

    public long nombreDonateursComplets() {

        return nombre("""
        SELECT COUNT(*)
        FROM donateur_externe
        WHERE statut_verification IN (
            'COMPLET',
            'VALIDE'
        )
          AND nni IS NOT NULL
          AND nni REGEXP '^[0-9]{10}$'
          AND nom IS NOT NULL
          AND TRIM(nom) <> ''
          AND prenom IS NOT NULL
          AND TRIM(prenom) <> ''
          AND carte_identite_recto IS NOT NULL
          AND TRIM(carte_identite_recto) <> ''
          AND carte_identite_verso IS NOT NULL
          AND TRIM(carte_identite_verso) <> ''
        """);
    }

    public long nombreDonateursIncomplets() {

        return nombre("""
        SELECT COUNT(*)
        FROM donateur_externe
        WHERE statut_verification <> 'SUSPENDU'
          AND NOT (
              statut_verification IN (
                  'COMPLET',
                  'VALIDE'
              )
              AND nni IS NOT NULL
              AND nni REGEXP '^[0-9]{10}$'
              AND nom IS NOT NULL
              AND TRIM(nom) <> ''
              AND prenom IS NOT NULL
              AND TRIM(prenom) <> ''
              AND carte_identite_recto IS NOT NULL
              AND TRIM(carte_identite_recto) <> ''
              AND carte_identite_verso IS NOT NULL
              AND TRIM(carte_identite_verso) <> ''
          )
        """);
    }

    public long nombreDonateursSuspendus() {

        return nombre("""
        SELECT COUNT(*)
        FROM donateur_externe
        WHERE statut_verification = 'SUSPENDU'
        """);
    }
    // ==========================================
    // MILITANTS
    // ==========================================

    public long nombreMilitants() {

        return nombre("""
            SELECT COUNT(*)
            FROM militant_reference
            """);
    }


    public List<RecettesMensuelles> recettesMensuelles() {

        return jdbc.query("""
        SELECT
            mois,
            SUM(cotisations_reelles)
                AS cotisations_reelles,
            SUM(cotisations_simulees)
                AS cotisations_simulees,
            SUM(dons_reels)
                AS dons_reels,
            SUM(dons_simules)
                AS dons_simules
        FROM (
            SELECT
                DATE_FORMAT(confirme_le, '%Y-%m')
                    AS mois,
                CASE WHEN simule = 0
                    THEN montant ELSE 0 END
                    AS cotisations_reelles,
                CASE WHEN simule = 1
                    THEN montant ELSE 0 END
                    AS cotisations_simulees,
                0 AS dons_reels,
                0 AS dons_simules
            FROM transaction_paiement
            WHERE statut = 'CONFIRME'
              AND confirme_le IS NOT NULL

            UNION ALL

            SELECT
                DATE_FORMAT(confirme_le, '%Y-%m')
                    AS mois,
                0 AS cotisations_reelles,
                0 AS cotisations_simulees,
                CASE WHEN simule = 0
                    THEN montant ELSE 0 END
                    AS dons_reels,
                CASE WHEN simule = 1
                    THEN montant ELSE 0 END
                    AS dons_simules
            FROM transaction_don
            WHERE statut = 'CONFIRME'
              AND confirme_le IS NOT NULL
        ) AS recettes
        WHERE mois >= DATE_FORMAT(
            CURRENT_DATE - INTERVAL 11 MONTH,
            '%Y-%m'
        )
        AND mois <= DATE_FORMAT(
            CURRENT_DATE,
            '%Y-%m'
        )
        GROUP BY mois
        ORDER BY mois ASC
        """,
                (rs, rowNum) -> new RecettesMensuelles(
                        rs.getString("mois"),
                        rs.getBigDecimal("cotisations_reelles"),
                        rs.getBigDecimal("cotisations_simulees"),
                        rs.getBigDecimal("dons_reels"),
                        rs.getBigDecimal("dons_simules")
                )
        );
    }


    // ==========================================
    // METHODES UTILITAIRES
    // ==========================================

    private BigDecimal montant(String sql) {

        BigDecimal resultat = jdbc.queryForObject(
                sql,
                BigDecimal.class
        );

        return resultat != null
                ? resultat
                : BigDecimal.ZERO;
    }

    private long nombre(String sql) {

        Long resultat = jdbc.queryForObject(
                sql,
                Long.class
        );

        return resultat != null
                ? resultat
                : 0L;
    }

    public record RecettesMensuelles(
            String mois,
            BigDecimal cotisationsReelles,
            BigDecimal cotisationsSimulees,
            BigDecimal donsReels,
            BigDecimal donsSimules
    ) {}
}
