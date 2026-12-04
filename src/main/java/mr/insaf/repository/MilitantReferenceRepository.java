package mr.insaf.repository;

import mr.insaf.model.MilitantReference;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface MilitantReferenceRepository extends JpaRepository<MilitantReference, Long> {

    Optional<MilitantReference> findByNniAndTelephone(
            String nni,
            String telephone
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
    SELECT m FROM MilitantReference m
    WHERE m.id = :id
    """)
    Optional<MilitantReference> findByIdForUpdate(
            @Param("id") Long id
    );
}
