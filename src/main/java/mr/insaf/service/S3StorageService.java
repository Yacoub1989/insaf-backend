package mr.insaf.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.ServerSideEncryption;
import software.amazon.awssdk.core.exception.SdkException;

import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.IOException;
import java.util.UUID;

@Service
public class S3StorageService {

    private static final long MAX_SIZE =
            5 * 1024 * 1024;

    private final S3Client s3Client;

    private final String bucket;

    public S3StorageService(
            S3Client s3Client,
            @Value("${app.aws.s3.bucket}") String bucket
    ) {
        this.s3Client = s3Client;
        this.bucket = bucket;
    }

    public record DocumentS3(
            byte[] contenu,
            String contentType
    ) {}

    public String enregistrerDocument(
            Long donateurId,
            String face,
            MultipartFile fichier
    ) {

        if (!"recto".equals(face)
                && !"verso".equals(face)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Type de document invalide"
            );
        }

        if (fichier == null || fichier.isEmpty()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Le fichier est obligatoire"
            );
        }

        if (fichier.getSize() > MAX_SIZE) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La taille maximale est de 5 Mo"
            );
        }

        try {

            byte[] contenu = fichier.getBytes();

            String contentType = detecterType(contenu);

            String extension =
                    "image/png".equals(contentType)
                            ? ".png"
                            : ".jpg";

            String key = "donateurs/"
                    + donateurId + "/"
                    + face + "-"
                    + UUID.randomUUID()
                    + extension;

            PutObjectRequest request =
                    PutObjectRequest.builder()
                            .bucket(bucket)
                            .key(key)
                            .contentType(contentType)
                            .serverSideEncryption(
                                    ServerSideEncryption.AES256
                            )
                            .build();

            s3Client.putObject(
                    request,
                    RequestBody.fromBytes(contenu)
            );

            return key;

        } catch (IOException e) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Impossible de lire le fichier",
                    e
            );

        } catch (SdkException e) {

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Stockage des documents indisponible",
                    e
            );
        }
    }

    public void supprimerDocument(String key) {

        if (key == null || key.isBlank()) {
            return;
        }

        if (!key.startsWith("donateurs/")) {

            throw new IllegalArgumentException(
                    "Clé S3 invalide"
            );
        }

        s3Client.deleteObject(
                DeleteObjectRequest.builder()
                        .bucket(bucket)
                        .key(key)
                        .build()
        );
    }

    private String detecterType(byte[] contenu) {

        // Signature JPEG
        if (contenu.length >= 3
                && (contenu[0] & 0xFF) == 0xFF
                && (contenu[1] & 0xFF) == 0xD8
                && (contenu[2] & 0xFF) == 0xFF) {

            return "image/jpeg";
        }

        // Signature PNG
        if (contenu.length >= 8
                && (contenu[0] & 0xFF) == 0x89
                && contenu[1] == 0x50
                && contenu[2] == 0x4E
                && contenu[3] == 0x47
                && contenu[4] == 0x0D
                && contenu[5] == 0x0A
                && contenu[6] == 0x1A
                && contenu[7] == 0x0A) {

            return "image/png";
        }

        throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Seules les images JPEG et PNG sont autorisées"
        );
    }

    public DocumentS3 recupererDocument(String key) {

        if (key == null || key.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Document introuvable"
            );
        }

        if (!key.startsWith("donateurs/")) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Accès au document interdit"
            );
        }

        try {

            GetObjectRequest request =
                    GetObjectRequest.builder()
                            .bucket(bucket)
                            .key(key)
                            .build();

            ResponseBytes<GetObjectResponse> response =
                    s3Client.getObjectAsBytes(request);

            String contentType =
                    response.response().contentType();

            if (!"image/jpeg".equals(contentType)
                    && !"image/png".equals(contentType)) {

                throw new ResponseStatusException(
                        HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                        "Format du document non autorisé"
                );
            }

            return new DocumentS3(
                    response.asByteArray(),
                    contentType
            );

        } catch (S3Exception e) {

            if (e.statusCode() == 404) {

                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Document introuvable"
                );
            }

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Impossible de récupérer le document"
            );

        } catch (SdkException e) {

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Service de stockage indisponible"
            );
        }
    }
}