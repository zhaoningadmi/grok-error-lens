package lens;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GrokHttpTest {
    @Test void sendsBearerAndStreamsChineseText() throws Exception {
        var authorization = new AtomicReference<String>();
        var request = new AtomicReference<String>();
        HttpServer server = localServer();
        server.createContext("/responses", exchange -> {
            try (exchange) {
                authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                request.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                byte[] events = ("data: {\"type\":\"response.output_text.delta\",\"delta\":\"检查空值\"}\n\n"
                        + "data: {\"type\":\"response.completed\"}\n\n").getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
                exchange.sendResponseHeaders(200, events.length);
                exchange.getResponseBody().write(events);
            }
        });
        server.start();
        try {
            StringBuilder answer = new StringBuilder();
            client(server, Duration.ofSeconds(5)).stream(input(), answer::append);
            assertEquals("检查空值", answer.toString());
            assertEquals("Bearer local-test-placeholder", authorization.get());
            var body = new ObjectMapper().readTree(request.get());
            assertTrue(body.path("stream").asBoolean());
            assertFalse(body.path("store").asBoolean(true));
            assertEquals("grok-4.7", body.path("model").asText());
            assertEquals("NullPointerException", body.path("input").path(1).path("content").asText());
        } finally {
            server.stop(0);
        }
    }

    @Test void reportsRateLimitWithoutEchoingBody() throws Exception {
        HttpServer server = localServer();
        server.createContext("/responses", exchange -> {
            try (exchange) { exchange.sendResponseHeaders(429, -1); }
        });
        server.start();
        try {
            IOException failure = assertThrows(IOException.class,
                    () -> client(server, Duration.ofSeconds(5)).stream(input(), ignored -> {}));
            assertTrue(failure.getMessage().contains("限流"));
        } finally {
            server.stop(0);
        }
    }

    @Test void stopsWhenUpstreamStallsAfterSendingData() throws Exception {
        HttpServer server = localServer();
        CountDownLatch release = new CountDownLatch(1);
        server.createContext("/responses", exchange -> {
            try (exchange) {
                exchange.sendResponseHeaders(200, 0);
                exchange.getResponseBody().write(": ready\n\n".getBytes(StandardCharsets.UTF_8));
                exchange.getResponseBody().flush();
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        server.start();
        try {
            IOException failure = assertTimeoutPreemptively(Duration.ofSeconds(8),
                    () -> assertThrows(IOException.class,
                            () -> client(server, Duration.ofSeconds(2)).stream(input(), ignored -> {})));
            assertTrue(failure.getMessage().contains("超时"));
        } finally {
            release.countDown();
            server.stop(0);
        }
    }

    private HttpServer localServer() throws IOException {
        return HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
    }

    private GrokClient client(HttpServer server, Duration timeout) {
        URI url = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/responses");
        return new GrokClient("local-test-placeholder", "grok-4.7", timeout, url);
    }

    private List<GrokClient.Message> input() {
        return List.of(new GrokClient.Message("user", "NullPointerException"));
    }
}

