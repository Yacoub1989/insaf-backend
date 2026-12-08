package mr.insaf.repository;

import jakarta.persistence.LockModeType;

import mr.insaf.model.AuthOtpDonateur;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface AuthOtpDonateurRepository
        extends JpaRepository<AuthOtpDonateur, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT o FROM AuthOtpDonateur o
        WHERE o.reference = :reference
        """)
    Optional<AuthOtpDonateur> findByReferenceForUpdate(
            @Param("reference") String reference
    );

    Optional<AuthOtpDonateur>
    findFirstByTelephoneOrderByDateCreationDesc(
            String telephone
    );

    long countByTelephoneAndDateCreationAfter(
            String telephone,
            LocalDateTime date
    );


    @Modifying
    @Query("""
    UPDATE AuthOtpDonateur o
    SET o.utilise = true,
        o.otp = ''
    WHERE o.telephone = :telephone
      AND o.utilise = false
    """)
    int invaliderAnciensOtp(
            @Param("telephone") String telephone
    );


    @Modifying
    @Query("""
        DELETE FROM AuthOtpDonateur o
        WHERE o.dateExpiration < :date
        """)
    int supprimerOtpExpires(
            @Param("date") LocalDateTime date
    );

    boolean existsByReference(String reference);
}