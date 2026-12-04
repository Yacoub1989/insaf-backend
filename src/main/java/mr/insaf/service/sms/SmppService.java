
package mr.insaf.service.sms;

import org.jsmpp.bean.*;
import org.jsmpp.session.BindParameter;
import org.jsmpp.session.SMPPSession;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;

@Service
public class SmppService {

 //   private final String host = "41.223.99.77";
 //   private final int port = 2775;
 //   private final String systemId = "amane";
 //   private final String password = "1m2n3";

    @Value("${app.sms.smpp.host}")
    private String host;

    @Value("${app.sms.smpp.port}")
    private int port;

    @Value("${app.sms.smpp.system-id}")
    private String systemId;

    @Value("${app.sms.smpp.password}")
    private String password;



    // 10 SMS/seconde
    private static final int DELAI_SMS_MS = 100;

    private SMPPSession ouvrirSession() throws Exception {

        if (systemId == null || password == null) {
            throw new IllegalStateException(
                    "Identifiants SMPP non configurés");
        }

        SMPPSession session = new SMPPSession();

        try {
            session.connectAndBind(
                    host,
                    port,
                    new BindParameter(
                            BindType.BIND_TX,
                            systemId,
                            password,
                            "default",
                            TypeOfNumber.UNKNOWN,
                            NumberingPlanIndicator.UNKNOWN,
                            null
                    )
            );

            System.out.println("Connexion SMPP établie");
            return session;

        } catch (Exception e) {
            session.close();
            throw e;
        }
    }

    private void fermerSession(SMPPSession session) {

        if (session == null) return;

        try {
            if (session.getSessionState().isBound()) {
                session.unbindAndClose();
            } else {
                session.close();
            }
        } catch (Exception e) {
            session.close();
        }
    }

    private String normaliserNumeroo(String numero) {

        if (numero == null) return null;

        String telephone = numero.trim()
                .replaceAll("[^0-9]", "");

        if (telephone.startsWith("222")) {
            telephone = telephone.substring(3);
        }

        if (!telephone.matches("\\d{8}")) {
            return null;
        }

        return "222" + telephone;
    }

    private byte[] preparerMessage(String text) {

        if (text == null || text.trim().isEmpty()) {
            throw new IllegalArgumentException(
                    "Le message SMS est vide");
        }

        // Les emojis ne sont pas représentables en UCS-2.
        for (int i = 0; i < text.length(); i++) {
            if (Character.isSurrogate(text.charAt(i))) {
                throw new IllegalArgumentException(
                        "Caractère non compatible UCS-2");
            }
        }

        byte[] messageBytes =
                text.getBytes(StandardCharsets.UTF_16BE);

        if (messageBytes.length > 140) {
            throw new IllegalArgumentException(
                    "Message arabe trop long : "
                            + messageBytes.length
                            + " octets. Maximum : 140 octets."
            );
        }

        return messageBytes;
    }

    private String soumettreSms(
            SMPPSession session,
            String from,
            String to,
            byte[] messageBytes) throws Exception {

        return session.submitShortMessage(
                "",
                TypeOfNumber.ALPHANUMERIC,
                NumberingPlanIndicator.UNKNOWN,
                from,
                TypeOfNumber.INTERNATIONAL,
                NumberingPlanIndicator.ISDN,
                to,
                new ESMClass(),
                (byte) 0,
                (byte) 1,
                null,
                null,
                new RegisteredDelivery(
                        SMSCDeliveryReceipt.SUCCESS_FAILURE
                ),
                (byte) 0,
                new GeneralDataCoding(
                        Alphabet.ALPHA_UCS2
                ),
                (byte) 0,
                messageBytes
        );
    }

    // SMS individuel
    public String sendSmss(
            String from,
            String to,
            String text) throws Exception {

        //    String telephone = normaliserNumero(to);

        if (to == null) {
            throw new IllegalArgumentException(
                    "Numéro invalide : " + to);
        }

        byte[] messageBytes = preparerMessage(text);

        SMPPSession session = null;

        try {
            session = ouvrirSession();

            return soumettreSms(
                    session,
                    from,
                    to,
                    messageBytes
            );

        } finally {
            fermerSession(session);
        }
    }

    // Plusieurs numéros avec une seule connexion
    public List<String> sendSmsMulti(
            String from,
            List<String> numeros,
            String text) throws Exception {

        List<String> resultats = new ArrayList<>();

        if (numeros == null || numeros.isEmpty()) {
            return resultats;
        }

        byte[] messageBytes = preparerMessage(text);

        Set<String> numerosUniques = new LinkedHashSet<>();

        for (String numero : numeros) {

            //     String telephone = normaliserNumero(numero);

            if (numero != null) {
                numerosUniques.add(numero);
            } else {
                resultats.add(
                        "Numéro invalide : " + numero
                );
            }
        }

        if (numerosUniques.isEmpty()) {
            return resultats;
        }

        SMPPSession session = null;

        try {
            session = ouvrirSession();

            int succes = 0;
            int erreurs = 0;

            for (String telephone : numerosUniques) {

                if (Thread.currentThread().isInterrupted()) {
                    break;
                }

                try {
                    String messageId = soumettreSms(
                            session,
                            from,
                            telephone,
                            messageBytes
                    );

                    resultats.add(
                            telephone
                                    + " : accepté SMPP ID="
                                    + messageId
                    );

                    succes++;

                    System.out.println(
                            "SMS accepté : " + telephone
                                    + " | ID=" + messageId
                    );

                } catch (Exception e) {

                    erreurs++;

                    resultats.add(
                            telephone
                                    + " : erreur " + e.getMessage()
                    );

                    System.err.println(
                            "Erreur SMPP : " + telephone
                                    + " - " + e.getMessage()
                    );

                    if (!session.getSessionState().isBound()) {
                        break;
                    }
                }

                // Pause entre les SMS
                try {
                    Thread.sleep(DELAI_SMS_MS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }

            System.out.println(
                    "Campagne terminée : "
                            + succes + " SMS acceptés, "
                            + erreurs + " erreurs."
            );

        } finally {
            fermerSession(session);
        }

        return resultats;
    }


    private String normaliserNumero(String numero) {

        if (numero == null) {
            return null;
        }

        String telephone = numero.trim()
                .replaceAll("[\\s-]", "");

        if (telephone.startsWith("+222")) {
            telephone = telephone.substring(4);

        } else if (telephone.startsWith("00222")) {
            telephone = telephone.substring(5);

        } else if (telephone.startsWith("222")
                && telephone.length() == 11) {
            telephone = telephone.substring(3);
        }

        if (!telephone.matches("[0-9]{8}")) {
            return null;
        }

        return "222" + telephone;
    }



    public String sendSms(
            String from,
            String to,
            String text) throws Exception {

        String telephone = normaliserNumero(to);

        if (telephone == null) {
            throw new IllegalArgumentException(
                    "Numéro de téléphone invalide"
            );
        }

        byte[] messageBytes = preparerMessage(text);

        SMPPSession session = null;

        try {

            session = ouvrirSession();

            return soumettreSms(
                    session,
                    from,
                    telephone,
                    messageBytes
            );

        } finally {

            fermerSession(session);
        }
    }

}
