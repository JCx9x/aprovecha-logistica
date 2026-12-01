package logistica.juncan.notifications;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** Push por FCM contra un servidor falso de Google: token de acceso, envío y token caducado. */
class FcmPushSenderTest {

    @TempDir
    Path dir;

    HttpServer server;
    final AtomicInteger tokenRequests = new AtomicInteger();
    final List<String> sent = new CopyOnWriteArrayList<>();
    final ObjectMapper json = JsonMapper.builder().build();
    FcmPushSender sender;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/token", exchange -> {
            String form = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            tokenRequests.incrementAndGet();
            boolean ok = form.contains("grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer")
                    && form.contains("&assertion=ey");
            respond(exchange, ok ? 200 : 400, "{\"access_token\":\"acceso\",\"expires_in\":3600}");
        });
        server.createContext("/v1/projects/demo/messages:send", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (!"Bearer acceso".equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                respond(exchange, 401, "{}");
            } else if (body.contains("\"token\":\"caducado\"")) {
                respond(exchange, 404, "{\"error\":{\"status\":\"NOT_FOUND\",\"details\":[{\"errorCode\":\"UNREGISTERED\"}]}}");
            } else {
                sent.add(body);
                respond(exchange, 200, "{\"name\":\"projects/demo/messages/1\"}");
            }
        });
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort();

        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        String pem = "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder().encodeToString(generator.generateKeyPair().getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n";
        Path credentials = dir.resolve("firebase.json");
        Files.writeString(credentials, json.writeValueAsString(Map.of("type", "service_account", "project_id", "demo",
                "client_email", "push@demo.iam.gserviceaccount.com", "private_key", pem, "token_uri", base + "/token")));
        sender = new FcmPushSender(credentials, base, json);
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void enviaYReutilizaElTokenDeAcceso() {
        assertThat(sender.send("dispositivo-1", "Nueva oferta", "180,00 €", Map.of("link", "/coincidencias/1")))
                .isEqualTo(PushSender.Result.SENT);
        assertThat(sender.send("dispositivo-2", "Mercancía recogida", "Córdoba → Sevilla", Map.of()))
                .isEqualTo(PushSender.Result.SENT);

        assertThat(tokenRequests).hasValue(1);
        assertThat(sent).hasSize(2);
        assertThat(sent.getFirst()).contains("\"token\":\"dispositivo-1\"").contains("\"title\":\"Nueva oferta\"")
                .contains("\"link\":\"/coincidencias/1\"");
    }

    @Test
    void tokenCaducado() {
        assertThat(sender.send("caducado", "Hola", "Hola", Map.of())).isEqualTo(PushSender.Result.INVALID_TOKEN);
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
