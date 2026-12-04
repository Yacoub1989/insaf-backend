
package mr.insaf.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "auth_otp")
public class AuthOtp {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false, unique = true, length = 36)
    public String reference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "militant_id", nullable = false)
    public MilitantReference militant;

    @Column(name = "otp", nullable = false, length = 6)
    public String otp;

    @Column(name = "date_creation", nullable = false)
    public LocalDateTime dateCreation;

    @Column(name = "date_expiration", nullable = false)
    public LocalDateTime dateExpiration;

    @Column(nullable = false)
    public int tentatives = 0;

    @Column(nullable = false)
    public boolean utilise = false;
}
