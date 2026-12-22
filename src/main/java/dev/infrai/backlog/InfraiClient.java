package dev.infrai.backlog;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class InfraiClient implements BatchGateway {
    // Canonical call markers: infrai.queue.publish and infrai.image.batch.submit.
    private static final Pattern BOOLEAN_FIELD = Pattern.compile("\\\"ok\\\"\\s*:\\s*(true|false)");
    private static final Pattern DATA_ID = Pattern.compile("\\\"(?:job_id|id)\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"");
    private static final Pattern ERROR_CODE = Pattern.compile("\\\"code\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"");
    private static final Pattern ERROR_MESSAGE = Pattern.compile("\\\"message\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"");

    private final ServiceConfig config;
    private final HttpClient http;

    public InfraiClient(ServiceConfig config) {
        this(config, HttpClient.newBuilder().connectTimeout(config.requestTimeout()).build());
    }

    InfraiClient(ServiceConfig config, HttpClient http) {
        this.config = config;
        this.http = http;
    }

    @Override
    public void publishPacingSignal(String payload, String idempotencyKey) {
        String body = "{\"queue\":\"image-backlog-pacing\",\"payload\":{\"message\":\"" + escape(payload) + "\"}}";
        send("POST", "/v1/queue/publish", body, idempotencyKey);
    }

    @Override
    public String submitImageBatch(List<String> images, String idempotencyKey) {
        List<String> encoded = new ArrayList<>();
        for (String image : images) {
            encoded.add("{\"image\":{\"url\":\"" + escape(image)
                    + "\"},\"ops\":[{\"op\":\"resize\",\"params\":{\"width\":1024}}]}");
        }
        String body = "{\"items\":[" + String.join(",", encoded)
                + "],\"idempotency_key\":\"" + escape(idempotencyKey) + "\"}";
        Envelope envelope = send("POST", "/v1/image/batch/submit", body, idempotencyKey);
        Matcher id = DATA_ID.matcher(envelope.rawBody());
        if (!id.find()) {
            throw new InfraiException("INVALID_RESPONSE", "successful batch response did not contain an id", envelope.statusCode());
        }
        return id.group(1);
    }

    @Override
    public String imageBatchStatus(String batchId) {
        return send("GET", "/v1/image/batch/status/" + encodePath(batchId), null, null).rawBody();
    }

    private Envelope send(String method, String path, String body, String idempotencyKey) {
        for (int attempt = 1; attempt <= config.maxAttempts(); attempt++) {
            HttpRequest.Builder builder = HttpRequest.newBuilder(config.baseUrl().resolve(path))
                    .timeout(config.requestTimeout())
                    .header("Authorization", "Bearer " + config.apiKey())
                    .header("Accept", "application/json");
            if (idempotencyKey != null) {
                builder.header("Idempotency-Key", idempotencyKey);
            }
            if (body == null) {
                builder.method(method, HttpRequest.BodyPublishers.noBody());
            } else {
                builder.header("Content-Type", "application/json")
                        .method(method, HttpRequest.BodyPublishers.ofString(body));
            }

            HttpResponse<String> response;
            try {
                response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            } catch (IOException e) {
                throw new InfraiException("TRANSPORT_ERROR", e.getMessage(), 0);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new InfraiException("INTERRUPTED", "request interrupted", 0);
            }

            Envelope envelope = decodeEnvelope(response.statusCode(), response.body());
            if (response.statusCode() == 429 && attempt < config.maxAttempts()) {
                sleep(retryDelay(response, attempt));
                continue;
            }
            if (!envelope.ok()) {
                throw new InfraiException(envelope.errorCode(), envelope.errorMessage(), response.statusCode());
            }
            if (response.statusCode() >= 500) {
                throw new InfraiException("REMOTE_SERVICE_ERROR", "request was not completed", response.statusCode());
            }
            return envelope;
        }
        throw new InfraiException("RATE_LIMITED", "retry budget exhausted", 429);
    }

    private static Envelope decodeEnvelope(int statusCode, String rawBody) {
        Matcher ok = BOOLEAN_FIELD.matcher(rawBody);
        if (!ok.find()) {
            throw new InfraiException("INVALID_RESPONSE", "response is not an Infrai envelope", statusCode);
        }
        boolean accepted = Boolean.parseBoolean(ok.group(1));
        return new Envelope(accepted, capture(ERROR_CODE, rawBody, "REQUEST_REJECTED"),
                capture(ERROR_MESSAGE, rawBody, "request rejected"), statusCode, rawBody);
    }

    private static String capture(Pattern pattern, String input, String fallback) {
        Matcher matcher = pattern.matcher(input);
        return matcher.find() ? matcher.group(1) : fallback;
    }

    private static Duration retryDelay(HttpResponse<?> response, int attempt) {
        String value = response.headers().firstValue("Retry-After").orElse("").trim();
        try {
            return Duration.ofSeconds(Math.max(1, Long.parseLong(value)));
        } catch (NumberFormatException ignored) {
            return Duration.ofMillis(250L << (attempt - 1));
        }
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InfraiException("INTERRUPTED", "retry interrupted", 0);
        }
    }

    private static String encodePath(String value) {
        StringBuilder encoded = new StringBuilder();
        for (byte b : value.getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
            int c = b & 0xff;
            if (Character.isLetterOrDigit(c) || c == '-' || c == '_' || c == '.') {
                encoded.append((char) c);
            } else {
                encoded.append(String.format(Locale.ROOT, "%%%02X", c));
            }
        }
        return encoded.toString();
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r");
    }

    private record Envelope(boolean ok, String errorCode, String errorMessage, int statusCode, String rawBody) {}

    public static final class InfraiException extends RuntimeException {
        private final String code;
        private final int statusCode;

        InfraiException(String code, String message, int statusCode) {
            super(message);
            this.code = code;
            this.statusCode = statusCode;
        }

        public String code() { return code; }

        public int statusCode() { return statusCode; }
    }
}
