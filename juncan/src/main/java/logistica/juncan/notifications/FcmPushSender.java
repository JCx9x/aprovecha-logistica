package logistica.juncan.notifications;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Push con Firebase Cloud Messaging (API HTTP v1). Usa la cuenta de servicio de Firebase (el JSON
 * de {@code FCM_CREDENTIALS_FILE}): firma un JWT con su clave, lo cambia por un token de acceso
 * de Google (válido una hora, se reutiliza) y llama a {@code messages:send}. Sin SDK de Firebase:
 * la firma la hace Nimbus, que ya viene con Spring Security.
 */
class FcmPushSender implements PushSender {

    private static final Logger log = LoggerFactory.getLogger(FcmPushSender.class);
    private static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";

    private final String projectId;
    private final String clientEmail;
    private final URI tokenUri;
    private final RSAPrivateKey privateKey;
    private final String fcmBaseUrl;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private String accessToken;
    private Instant accessTokenExpiresAt = Instant.EPOCH;

    FcmPushSender(Path credentialsFile, String fcmBaseUrl, ObjectMapper json) {
        this.json = json;
        this.fcmBaseUrl = fcmBaseUrl;
        try {
            JsonNode credentials = json.readTree(Files.readString(credentialsFile));
            this.projectId = credentials.path("project_id").asString();
            this.clientEmail = credentials.path("client_email").asString();
            String uri = credentials.path("token_uri").asString();
            this.tokenUri = URI.create(uri == null || uri.isBlank() ? "https://oauth2.googleapis.com/token" : uri);
            this.privateKey = parseKey(credentials.path("private_key").asString());
        } catch (IOException | GeneralSecurityException | RuntimeException e) {
            throw new IllegalStateException("No se pueden leer las credenciales de FCM de " + credentialsFile, e);
        }
    }

    @Override
    public Result send(String token, String title, String body, Map<String, String> data) {
        try {
            String payload = json.writeValueAsString(Map.of("message", Map.of(
                    "token", token,
                    "notification", Map.of("title", title, "body", body),
                    "data", data)));
            HttpResponse<String> response = http.send(HttpRequest.newBuilder(
                            URI.create(fcmBaseUrl + "/v1/projects/" + projectId + "/messages:send"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + accessToken())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build(), HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status / 100 == 2) {
                return Result.SENT;
            }
            if (status == 404 || response.body().contains("UNREGISTERED")) {
                return Result.INVALID_TOKEN;
            }
            if (status == 401) {
                resetAccessToken();
            }
            log.warn("FCM respondió {}: {}", status, response.body());
            return Result.FAILED;
        } catch (IOException | JOSEException e) {
            log.warn("No se pudo enviar el push por FCM", e);
            return Result.FAILED;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Result.FAILED;
        }
    }

    private synchronized void resetAccessToken() {
        accessTokenExpiresAt = Instant.EPOCH;
    }

    /** Token de acceso de Google, renovado un minuto antes de caducar. */
    private synchronized String accessToken() throws IOException, InterruptedException, JOSEException {
        Instant now = Instant.now();
        if (accessToken != null && now.isBefore(accessTokenExpiresAt.minusSeconds(60))) {
            return accessToken;
        }
        SignedJWT assertion = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), new JWTClaimsSet.Builder()
                .issuer(clientEmail)
                .audience(tokenUri.toString())
                .claim("scope", SCOPE)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(3600)))
                .build());
        assertion.sign(new RSASSASigner(privateKey));
        String form = "grant_type=" + URLEncoder.encode("urn:ietf:params:oauth:grant-type:jwt-bearer",
                StandardCharsets.UTF_8) + "&assertion=" + assertion.serialize();
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(tokenUri)
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw new IOException("Google no dio token de acceso (" + response.statusCode() + "): " + response.body());
        }
        JsonNode body = json.readTree(response.body());
        accessToken = body.path("access_token").asString();
        accessTokenExpiresAt = now.plusSeconds(body.path("expires_in").asLong(3600));
        return accessToken;
    }

    private static RSAPrivateKey parseKey(String pem) throws GeneralSecurityException {
        String base64 = pem.replace("-----BEGIN PRIVATE KEY-----", "").replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        return (RSAPrivateKey) KeyFactory.getInstance("RSA")
                .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
    }
}
