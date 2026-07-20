import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

public final class MockPlatformApplication {

    private static final int MAX_BODY_BYTES = 1_048_576;
    private static final Set<String> processedKeys = ConcurrentHashMap.newKeySet();
    private static final AtomicReference<Mode> mode = new AtomicReference<>(Mode.SUCCESS);

    private MockPlatformApplication() {
    }

    public static void main(String[] args) throws IOException {
        int port = positiveInteger("MOCK_API_PORT", 8080);
        int timeoutDelayMs = positiveInteger("MOCK_API_TIMEOUT_DELAY_MS", 5000);
        ExecutorService executor = Executors.newFixedThreadPool(8);
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        server.createContext("/health", MockPlatformApplication::handleHealth);
        server.createContext(
                "/events/order-completed",
                exchange -> handleOrderCompleted(exchange, timeoutDelayMs)
        );
        server.createContext("/admin/mode", MockPlatformApplication::handleMode);
        server.createContext("/admin/reset", MockPlatformApplication::handleReset);
        server.setExecutor(executor);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.stop(1);
            executor.shutdownNow();
        }));
        server.start();
        log("Mock platform started. port=" + port + ", mode=" + mode.get().value);
    }

    private static void handleHealth(HttpExchange exchange) throws IOException {
        if (!"GET".equals(exchange.getRequestMethod())) {
            respond(exchange, 405, "Method Not Allowed");
            return;
        }
        respond(exchange, 200, "{\"status\":\"UP\",\"mode\":\"" + mode.get().value + "\"}");
    }

    private static void handleOrderCompleted(HttpExchange exchange, int timeoutDelayMs)
            throws IOException {
        if (!"POST".equals(exchange.getRequestMethod())) {
            respond(exchange, 405, "Method Not Allowed");
            return;
        }

        String idempotencyKey = exchange.getRequestHeaders().getFirst("Idempotency-Key");
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            respond(exchange, 400, "Missing Idempotency-Key");
            return;
        }

        byte[] bodyBytes = exchange.getRequestBody().readNBytes(MAX_BODY_BYTES + 1);
        if (bodyBytes.length > MAX_BODY_BYTES) {
            respond(exchange, 413, "Payload Too Large");
            return;
        }
        String body = new String(bodyBytes, StandardCharsets.UTF_8);

        switch (mode.get()) {
            case CLIENT_ERROR -> {
                log("Client error response. idempotencyKey=" + idempotencyKey);
                respond(exchange, 400, "Configured client error");
            }
            case SERVER_ERROR -> {
                log("Server error response. idempotencyKey=" + idempotencyKey);
                respond(exchange, 500, "Configured server error");
            }
            case TIMEOUT -> {
                log("Timeout response delayed. idempotencyKey=" + idempotencyKey);
                sleep(timeoutDelayMs);
                respond(exchange, 504, "Configured timeout");
            }
            case SUCCESS -> {
                boolean firstDelivery = processedKeys.add(idempotencyKey);
                log((firstDelivery ? "Accepted" : "Duplicate skipped")
                        + ". idempotencyKey=" + idempotencyKey
                        + ", body=" + body);
                respondWithoutBody(exchange, 204);
            }
        }
    }

    private static void handleMode(HttpExchange exchange) throws IOException {
        if (!"PUT".equals(exchange.getRequestMethod())) {
            respond(exchange, 405, "Method Not Allowed");
            return;
        }
        String prefix = "/admin/mode/";
        String path = exchange.getRequestURI().getPath();
        if (!path.startsWith(prefix) || path.length() == prefix.length()) {
            respond(exchange, 400, "Mode is required");
            return;
        }
        try {
            Mode nextMode = Mode.from(path.substring(prefix.length()));
            mode.set(nextMode);
            log("Mode changed. mode=" + nextMode.value);
            respond(exchange, 200, "{\"mode\":\"" + nextMode.value + "\"}");
        } catch (IllegalArgumentException exception) {
            respond(exchange, 400, "Unsupported mode");
        }
    }

    private static void handleReset(HttpExchange exchange) throws IOException {
        if (!"POST".equals(exchange.getRequestMethod())) {
            respond(exchange, 405, "Method Not Allowed");
            return;
        }
        processedKeys.clear();
        mode.set(Mode.SUCCESS);
        log("Mock platform state reset.");
        respondWithoutBody(exchange, 204);
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static void respondWithoutBody(HttpExchange exchange, int status) throws IOException {
        exchange.sendResponseHeaders(status, -1);
        exchange.close();
    }

    private static void sleep(int timeoutDelayMs) {
        try {
            Thread.sleep(timeoutDelayMs);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private static int positiveInteger(String name, int defaultValue) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        int parsed = Integer.parseInt(value);
        if (parsed <= 0) {
            throw new IllegalArgumentException(name + " must be positive.");
        }
        return parsed;
    }

    private static void log(String message) {
        System.out.println(Instant.now() + " " + message);
    }

    private enum Mode {
        SUCCESS("success"),
        CLIENT_ERROR("client-error"),
        SERVER_ERROR("server-error"),
        TIMEOUT("timeout");

        private final String value;

        Mode(String value) {
            this.value = value;
        }

        private static Mode from(String value) {
            for (Mode mode : values()) {
                if (mode.value.equals(value)) {
                    return mode;
                }
            }
            throw new IllegalArgumentException("Unsupported mode: " + value);
        }
    }
}
