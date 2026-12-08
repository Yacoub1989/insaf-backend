package mr.insaf.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "donateur_externe")
public class DonateurExterne {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 8)
    private String telephone;

    @Column(unique = true, length = 10)
    private String nni;

    @Column(length = 120)
    private String nom;

    @Column(length = 120)
    private String prenom;

    @Column(name = "carte_identite_recto", length = 500)
    private String carteIdentiteRecto;

    @Column(name = "carte_identite_verso", length = 500)
    private String carteIdentiteVerso;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut_verification",
            nullable = false, length = 30)
    private StatutVerificationDonateur statutVerification =
            StatutVerificationDonateur.INCOMPLET;

    @Column(name = "motif_rejet", length = 500)
    private String motifRejet;

    @Column(name = "valide_par")
    private Long validePar;

    @Column(name = "date_validation")
    private LocalDateTime dateValidation;

    @Column(name = "created_at", nullable = false,
            updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTelephone() {
        return telephone;
    }

    public void setTelephone(String telephone) {
        this.telephone = telephone;
    }

    public String getNni() {
        return nni;
    }

    public void setNni(String nni) {
        this.nni = nni;
    }

    public String getNom() {
        return nom;
    }

    public void setNom(String nom) {
        this.nom = nom;
    }

    public String getPrenom() {
        return prenom;
    }

    public void setPrenom(String prenom) {
        this.prenom = prenom;
    }

    public String getCarteIdentiteRecto() {
        return carteIdentiteRecto;
    }

    public void setCarteIdentiteRecto(String carteIdentiteRecto) {
        this.carteIdentiteRecto = carteIdentiteRecto;
    }

    public String getCarteIdentiteVerso() {
        return carteIdentiteVerso;
    }

    public void setCarteIdentiteVerso(String carteIdentiteVerso) {
        this.carteIdentiteVerso = carteIdentiteVerso;
    }

    public StatutVerificationDonateur getStatutVerification() {
        return statutVerification;
    }

    public void setStatutVerification(StatutVerificationDonateur statutVerification) {
        this.statutVerification = statutVerification;
    }

    public String getMotifRejet() {
        return motifRejet;
    }

    public void setMotifRejet(String motifRejet) {
        this.motifRejet = motifRejet;
    }

    public Long getValidePar() {
        return validePar;
    }

    public void setValidePar(Long validePar) {
        this.validePar = validePar;
    }

    public LocalDateTime getDateValidation() {
        return dateValidation;
    }

    public void setDateValidation(LocalDateTime dateValidation) {
        this.dateValidation = dateValidation;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public boolean estValide() {

        return dossierComplet()
                && (
                statutVerification ==
                        StatutVerificationDonateur.COMPLET

                        || statutVerification ==
                        StatutVerificationDonateur.VALIDE
        );
    }

    public boolean dossierComplet() {

        return nni != null
                && nni.matches("[0-9]{10}")
                && nonVide(nom)
                && nonVide(prenom)
                && nonVide(carteIdentiteRecto)
                && nonVide(carteIdentiteVerso);
    }

// Vérifier si le compte est suspendu.

    public boolean estSuspendu() {

        return statutVerification ==
                StatutVerificationDonateur.SUSPENDU;
    }

// Autorisation des dons jusqu'au seuil inclus.

    public boolean peutFaireUnDonSimple() {

        return !estSuspendu();
    }

// Autorisation de créer un don supérieur au seuil.
// La validation administrative reste obligatoire.

    public boolean peutFaireUnDonSuperieurAuSeuil() {

        return !estSuspendu() && estValide();
    }

// Compatibilité avec les services existants.

    public boolean peutFaireUnDon() {

        return peutFaireUnDonSuperieurAuSeuil();
    }

    public void actualiserStatutDossier() {

        if (estSuspendu()) {
            return;
        }

        statutVerification = dossierComplet()
                ? StatutVerificationDonateur.COMPLET
                : StatutVerificationDonateur.INCOMPLET;
    }

    private boolean nonVide(String valeur) {

        return valeur != null && !valeur.isBlank();
    }
}