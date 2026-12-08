
package mr.insaf.paiement;

import mr.insaf.auth.CurrentUserService;
import mr.insaf.auth.AuthenticatedUser;

import mr.insaf.model.StatutValidationDon;

import mr.insaf.repository.DonRepository;
import mr.insaf.repository.DonateurExterneRepository;
import mr.insaf.repository.TransactionDonRepository;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import mr.insaf.model.DonateurExterne;
import mr.insaf.model.StatutVerificationDonateur;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import java.util.List;

@Service
public class PaiementDonService {

    private final CurrentUserService currentUser;

    private final DonRepository dons;

    private final TransactionDonRepository transactions;

    private final DonateurExterneRepository donateurs;

    private final BigDecimal seuilValidation;

    private final Map<OperateurPaiement, ClientPaiement> clients =
            new EnumMap<>(OperateurPaiement.class);

    public PaiementDonService(
            CurrentUserService currentUser,
            DonRepository dons,
            TransactionDonRepository transactions,
            DonateurExterneRepository donateurs,
            ObjectProvider<BankilyClient> bankily,
            ObjectProvider<SedadClient> sedad,
            ObjectProvider<MasrviClient> masrvi,

            @Value("${app.dons.seuil-validation:100000}")
            BigDecimal seuilValidation
    ) {

        this.currentUser = currentUser;
        this.dons = dons;
        this.transactions = transactions;
        this.donateurs = donateurs;
        this.seuilValidation = seuilValidation;

        bankily.ifAvailable(c ->
                clients.put(OperateurPaiement.BANKILY, c));

        sedad.ifAvailable(c ->
                clients.put(OperateurPaiement.SEDAD, c));

        masrvi.ifAvailable(c ->
                clients.put(OperateurPaiement.MASRVI, c));
    }

    public record Vue(
            String reference,
            Long donId,
            BigDecimal montant,
            String devise,
            OperateurPaiement operateur,
            StatutPaiement statut,
            boolean simulation,
            Instant creeLe,
            Instant confirmeLe
    ) {}

    @Transactional
    public Vue payer(
            Long donId,
            OperateurPaiement operateur,
            UUID idempotence
    ) {

        AuthenticatedUser user = utilisateurAutorise();

        Long militantId = user.militantId();

        Long donateurId = user.donateurId();

        if (donId == null || donId <= 0
                || operateur == null
                || idempotence == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Demande de paiement invalide"
            );
        }

        // Récupérer et verrouiller le donateur externe.
        DonateurExterne donateur = null;

        if (donateurId != null) {
            donateur = donateurs
                    .findByIdForUpdate(donateurId)
                    .orElseThrow(() ->
                            new ResponseStatusException(
                                    HttpStatus.NOT_FOUND,
                                    "Donateur introuvable"
                            ));

            if (donateur.getStatutVerification()
                    == StatutVerificationDonateur.SUSPENDU) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Le compte du donateur est suspendu"
                );
            }
        }

        // Verrouiller le don et vérifier son propriétaire.

        var don = (
                militantId != null
                        ? dons.verrouiller(
                        donId,
                        militantId
                )
                        : dons.verrouillerDonateur(
                        donId,
                        donateurId
                )
        ).orElseThrow(() ->
                new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Don introuvable"
                ));

        String cle = idempotence.toString();

        // Vérifier l'idempotence.

        var existante = militantId != null

                ? transactions
                .findByMilitantIdAndCleIdempotence(
                        militantId,
                        cle
                )

                : transactions
                .findByDonateurIdAndCleIdempotence(
                        donateurId,
                        cle
                );

        if (existante.isPresent()) {

            var t = existante.get();

            if (!donId.equals(t.donId)
                    || t.operateur != operateur) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Clé d'idempotence déjà utilisée"
                );
            }

            return vue(t);
        }

        // Vérifier le montant.

        if (don.montant == null
                || don.montant.signum() <= 0
                || don.montant.scale() > 2) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Montant du don invalide"
            );
        }

        // Vérifier le dossier selon le montant du don.

        if (donateur != null
                && don.montant.compareTo(seuilValidation) > 0
                && !donateur.peutFaireUnDon()) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Veuillez compléter votre dossier "
                            + "avant de payer ce don"
            );
        }

        // Vérifier la validation administrative.

        if (don.statutValidation ==
                StatutValidationDon.REJETE) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ce don a été rejeté par l'administrateur"
            );
        }

        if (don.statutValidation ==
                StatutValidationDon.EN_ATTENTE_VALIDATION) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ce don est en attente de validation administrative"
            );
        }

        if (!don.estPaiementAutorise()) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Le paiement de ce don n'est pas autorisé"
            );
        }

        // Contrôle supplémentaire du seuil.

        if (don.montant.compareTo(seuilValidation) > 0
                && (
                don.statutValidation !=
                        StatutValidationDon.VALIDE
                        || don.validePar == null
                        || don.dateValidation == null
        )) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Une validation administrative est obligatoire"
            );
        }

        // Vérifier que le don n'a pas déjà été payé.

        if (!"EN_ATTENTE".equals(don.statut)
                || don.referencePaiement != null) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ce don n'est plus disponible au paiement"
            );
        }

        // Vérifier l'absence d'une transaction active.

        if (transactions.existsByDonIdAndStatutIn(
                donId,
                List.of(
                        StatutPaiement.INITIE,
                        StatutPaiement.EN_ATTENTE,
                        StatutPaiement.CONFIRME
                )
        )) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Une transaction existe déjà pour ce don"
            );
        }

        // Pour le moment, seuls les simulateurs
        // sont autorisés.

        ClientPaiement client = clients.get(operateur);

        if (!(client instanceof SimulationPaiement.Simulateur)) {

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Opérateur indisponible"
            );
        }

        TransactionDon paiement = new TransactionDon();

        paiement.reference = UUID.randomUUID().toString();

        paiement.donId = donId;

        paiement.militantId = militantId;

        paiement.donateurId = donateurId;

        paiement.montant = don.montant;

        paiement.devise = "MRU";

        paiement.operateur = operateur;

        paiement.statut = StatutPaiement.INITIE;

        paiement.cleIdempotence = cle;

        paiement.simule = true;

        paiement.creeLe = Instant.now();

        paiement.modifieLe = paiement.creeLe;

        transactions.saveAndFlush(paiement);

        // Initiation du paiement.

        var resultat = client.initier(
                new ClientPaiement.Demande(
                        paiement.reference,
                        paiement.montant,
                        paiement.devise
                )
        );

        // Vérifier la cohérence du résultat.

        if (resultat == null
                || resultat.operateur() != operateur
                || !paiement.reference.equals(
                resultat.reference()
        )
                || !paiement.devise.equals(
                resultat.devise()
        )
                || resultat.montant() == null
                || paiement.montant.compareTo(
                resultat.montant()
        ) != 0
                || resultat.referenceOperateur() == null
                || resultat.referenceOperateur().isBlank()
                || resultat.statut() == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Résultat de paiement incompatible"
            );
        }

        paiement.referenceOperateur =
                resultat.referenceOperateur();

        paiement.statut = resultat.statut();

        paiement.modifieLe = Instant.now();

        if (paiement.statut == StatutPaiement.CONFIRME) {

            paiement.confirmeLe = paiement.modifieLe;

            don.statut = "CONFIRME";

            don.referencePaiement = paiement.reference;

        } else if (
                paiement.statut == StatutPaiement.ECHOUE
                        || paiement.statut == StatutPaiement.ANNULE
        ) {

            don.statut = "EN_ATTENTE";
        }

        transactions.save(paiement);

        dons.save(don);

        return vue(paiement);
    }

    @Transactional(readOnly = true)
    public Vue consulter(String reference) {

        AuthenticatedUser user = utilisateurAutorise();

        var resultat = user.militantId() != null

                ? transactions
                .findByReferenceAndMilitantId(
                        reference,
                        user.militantId()
                )

                : transactions
                .findByReferenceAndDonateurId(
                        reference,
                        user.donateurId()
                );

        return resultat
                .map(PaiementDonService::vue)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND
                        ));
    }

    private AuthenticatedUser utilisateurAutorise() {

        var user = currentUser.requireUser();

        if (user.roles().contains("MILITANT")
                && user.militantId() != null
                && user.donateurId() == null) {

            return user;
        }

        if (user.roles().contains("DONATEUR")
                && user.donateurId() != null
                && user.militantId() == null) {

            return user;
        }

        throw new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Utilisateur non autorisé"
        );
    }

    private static Vue vue(TransactionDon p) {

        return new Vue(
                p.reference,
                p.donId,
                p.montant,
                p.devise,
                p.operateur,
                p.statut,
                p.simule,
                p.creeLe,
                p.confirmeLe
        );
    }

    public record Historique(
            List<Vue> paiements,
            int page,
            boolean pageSuivante
    ) {}

    @Transactional(readOnly = true)
    public Historique historique(
            int numero,
            int taille
    ) {

        AuthenticatedUser user = utilisateurAutorise();

        if (numero < 0 || taille < 1 || taille > 100) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Pagination invalide"
            );
        }

        var pagination = PageRequest.of(
                numero,
                taille,
                Sort.by(
                        Sort.Direction.DESC,
                        "creeLe",
                        "id"
                )
        );

        var resultat = user.militantId() != null

                ? transactions
                .findByMilitantIdOrderByCreeLeDesc(
                        user.militantId(),
                        pagination
                )

                : transactions
                .findByDonateurIdOrderByCreeLeDesc(
                        user.donateurId(),
                        pagination
                );

        return new Historique(
                resultat.getContent()
                        .stream()
                        .map(PaiementDonService::vue)
                        .toList(),
                numero,
                resultat.hasNext()
        );
    }
}

