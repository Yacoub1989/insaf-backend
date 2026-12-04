package mr.insaf.repository;

import mr.insaf.model.DonateurExterne;
import mr.insaf.model.StatutVerificationDonateur;

import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface DonateurExterneRepository
        extends JpaRepository<DonateurExterne, Long> {

    Optional<DonateurExterne> findByTelephone(
            String telephone
    );

    Optional<DonateurExterne> findByNni(
            String nni
    );

    boolean existsByTelephone(
            String telephone
    );

    boolean existsByNni(
            String nni
    );

    boolean existsByNniAndIdNot(
            String nni,
            Long id
    );

    Page<DonateurExterne> findByStatutVerification(
            StatutVerificationDonateur statut,
            Pageable pageable
    );

    long countByStatutVerification(
            StatutVerificationDonateur statut
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
    SELECT d
    FROM DonateurExterne d
    WHERE d.id = :id
    """)
    Optional<DonateurExterne> findByIdForUpdate(
            @Param("id") Long id
    );
}