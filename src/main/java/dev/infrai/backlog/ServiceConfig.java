package dev.infrai.backlog;

import java.net.URI;
import java.time.Duration;
import java.util.Map;

public record ServiceConfig(URI baseUrl, String apiKey, Duration requestTimeout, int maxAttempts) {
    public static ServiceConfig fromEnvironment(Map<String, String> environment) {
        String key = require(environment, "INFRAI_API_KEY");
        String rawBaseUrl = environment.getOrDefault("INFRAI_BASE_URL", "https://api.infrai.cc");
        return new ServiceConfig(URI.create(rawBaseUrl), key, Duration.ofSeconds(20), 4);
    }

    private static String require(Map<String, String> environment, String name) {
        String value = environment.get(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must be set");
        }
        return value;
    }
}
