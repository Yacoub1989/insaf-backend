package mr.insaf.repository;

import mr.insaf.model.Don;
import mr.insaf.paiement.TransactionDon;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import mr.insaf.paiement.StatutPaiement;
import java.util.Collection;

import java.util.Optional;

public interface TransactionDonRepository
        extends JpaRepository<TransactionDon, Long> {

    // Recherche par référence
    Optional<TransactionDon> findByReference(
            String reference
    );

    // Transaction appartenant à un militant
    Optional<TransactionDon> findByReferenceAndMilitantId(
            String reference,
            Long militantId
    );

    // Transaction appartenant à un donateur externe
    Optional<TransactionDon> findByReferenceAndDonateurId(
            String reference,
            Long donateurId
    );

    // Idempotence pour les militants
    Optional<TransactionDon> findByMilitantIdAndCleIdempotence(
            Long militantId,
            String cleIdempotence
    );

    // Idempotence pour les donateurs externes
    Optional<TransactionDon> findByDonateurIdAndCleIdempotence(
            Long donateurId,
            String cleIdempotence
    );

    // Historique des paiements d'un militant
    Page<TransactionDon> findByMilitantIdOrderByCreeLeDesc(
            Long militantId,
            Pageable pageable
    );

    // Historique des paiements d'un donateur externe
    Page<TransactionDon> findByDonateurIdOrderByCreeLeDesc(
            Long donateurId,
            Pageable pageable
    );

    // Historique des transactions d'un don
    Page<TransactionDon> findByDonIdOrderByCreeLeDesc(
            Long donId,
            Pageable pageable
    );

    // Méthode existante conservée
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

    // Verrouillage d'une transaction militant
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT t
        FROM TransactionDon t
        WHERE t.reference = :reference
          AND t.militantId = :militantId
        """)
    Optional<TransactionDon> verrouiller(
            @Param("reference") String reference,
            @Param("militantId") Long militantId
    );

    // Verrouillage d'une transaction donateur externe
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT t
        FROM TransactionDon t
        WHERE t.reference = :reference
          AND t.donateurId = :donateurId
        """)
    Optional<TransactionDon> verrouillerDonateur(
            @Param("reference") String reference,
            @Param("donateurId") Long donateurId
    );

    boolean existsByDonIdAndStatutIn(
            Long donId,
            Collection<StatutPaiement> statuts
    );
}