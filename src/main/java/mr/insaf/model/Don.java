package mr.insaf.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "don")
public class Don {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "nom_donateur")
    public String nomDonateur;

    public BigDecimal montant;

    public String statut = "EN_ATTENTE";

    public String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "militant_id")
    public MilitantReference militant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "donateur_id")
    public DonateurExterne donateur;

    @Column(
            name = "reference_paiement",
            length = 36,
            unique = true
    )
    public String referencePaiement;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "statut_validation",
            nullable = false,
            length = 30
    )
    public StatutValidationDon statutValidation =
            StatutValidationDon.EN_ATTENTE_VALIDATION;

    @Column(name = "valide_par")
    public Long validePar;

    @Column(name = "date_validation")
    public LocalDateTime dateValidation;

    @Column(name = "motif_rejet", length = 500)
    public String motifRejet;

    public boolean estPaiementAutorise() {

        return statutValidation ==
                StatutValidationDon.NON_REQUISE

                || statutValidation ==
                StatutValidationDon.VALIDE;
    }
}