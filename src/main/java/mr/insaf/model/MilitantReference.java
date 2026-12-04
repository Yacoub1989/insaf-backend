
package mr.insaf.model;

import jakarta.persistence.*;

@Entity
@Table(name = "militant_reference")
public class MilitantReference {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "crm_militant_id", unique = true)
    public String crmMilitantId;

    @Column(name = "nni", unique = true, length = 10)
    public String nni;

    public String nom;

    public String prenom;

    public String telephone;

    public String source = "LOCAL";

    public Long getId() {
        return id;
    }
}
