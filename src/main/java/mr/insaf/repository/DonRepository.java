package mr.insaf.repository;

import mr.insaf.model.Don;
import mr.insaf.model.StatutValidationDon;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface DonRepository
        extends JpaRepository<Don, Long> {

    // Verrouillage d'un don appartenant à un militant
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT d
        FROM Don d
        WHERE d.id = :donId
          AND d.militant.id = :militantId
        """)
    Optional<Don> verrouiller(
            @Param("donId") Long donId,
            @Param("militantId") Long militantId
    );

    // Verrouillage d'un donateur externe
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT d
        FROM Don d
        WHERE d.id = :donId
          AND d.donateur.id = :donateurId
        """)
    Optional<Don> verrouillerDonateur(
            @Param("donId") Long donId,
            @Param("donateurId") Long donateurId
    );

    // Verrouillage pour la validation administrative
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT d
        FROM Don d
        WHERE d.id = :donId
        """)
    Optional<Don> findByIdForUpdate(
            @Param("donId") Long donId
    );

    // Historique des dons d'un militant
    List<Don> findByMilitant_IdOrderByIdDesc(
            Long militantId
    );

    // Historique des dons d'un donateur externe
    List<Don> findByDonateur_IdOrderByIdDesc(
            Long donateurId
    );

    // Recherche par statut de validation
    Page<Don> findByStatutValidation(
            StatutValidationDon statutValidation,
            Pageable pageable
    );

    // Nombre de dons en attente de validation
    long countByStatutValidation(
            StatutValidationDon statutValidation
    );

    Page<Don> findAll(Pageable pageable);

    // Projection pour l'administration
    interface DonAdminProjection {

        Long getId();

        String getNomDonateur();

        BigDecimal getMontant();

        String getStatut();

        String getDescription();

        Long getMilitantId();

        Long getDonateurId();

        String getReferencePaiement();

        StatutValidationDon getStatutValidation();

        Long getValidePar();

        LocalDateTime getDateValidation();

        String getMotifRejet();
    }

    @Query("""
        SELECT
            d.id AS id,
            d.nomDonateur AS nomDonateur,
            d.montant AS montant,
            d.statut AS statut,
            d.description AS description,
            m.id AS militantId,
            de.id AS donateurId,
            d.referencePaiement AS referencePaiement,
            d.statutValidation AS statutValidation,
            d.validePar AS validePar,
            d.dateValidation AS dateValidation,
            d.motifRejet AS motifRejet
        FROM Don d
        LEFT JOIN d.militant m
        LEFT JOIN d.donateur de
        """)
    Page<DonAdminProjection> rechercherDonsAdmin(
            Pageable pageable
    );
}