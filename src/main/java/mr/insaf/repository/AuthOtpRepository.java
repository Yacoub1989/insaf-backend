
package mr.insaf.repository;

import jakarta.persistence.LockModeType;
import mr.insaf.model.AuthOtp;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface AuthOtpRepository
        extends JpaRepository<AuthOtp, Long> {


    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
    SELECT o FROM AuthOtp o
    JOIN FETCH o.militant
    WHERE o.reference = :reference
    """)
    Optional<AuthOtp> findByReferenceForUpdate(
            @Param("reference") String reference
    );

    Optional<AuthOtp>
    findFirstByMilitant_IdOrderByDateCreationDesc(
            Long militantId
    );

    @Modifying
    @Query("""
        UPDATE AuthOtp o
        SET o.utilise = true,
            o.otp = ''
        WHERE o.militant.id = :militantId
          AND o.utilise = false
        """)
    int invaliderAnciensOtp(
            @Param("militantId") Long militantId
    );

    long countByMilitant_IdAndDateCreationAfter(
            Long militantId,
            LocalDateTime date
    );

    @Modifying
    @Query("""
        DELETE FROM AuthOtp o
        WHERE o.dateExpiration < :date
        """)
    int supprimerOtpExpires(
            @Param("date") LocalDateTime date
    );

    boolean existsByReference(String reference);
}
