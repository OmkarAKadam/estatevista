package com.estatevista.auth.oauth;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.auth.google")
public record GoogleAuthProperties(
        boolean enabled,
        String clientId,
        String clientSecret,
        /** Optional explicit public base URL; when blank request origin is validated against allowed origins. */
        String publicBaseUrl
) {
    public boolean credentialsPresent() {
        return clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank();
    }
    public boolean active() {
        return enabled && credentialsPresent();
    }
    public List<String> configurationProblems() {
        List<String> problems = new ArrayList<>();
        if (!enabled) return problems;
        if (!validCredential(clientId)) problems.add("GOOGLE_CLIENT_ID must be set");
        if (!validCredential(clientSecret)) problems.add("GOOGLE_CLIENT_SECRET must be set");
        if (hasPublicBaseUrl() && !isSafeOrigin(publicBaseUrl)) {
            problems.add("GOOGLE_PUBLIC_BASE_URL must be an HTTPS origin or a loopback HTTP origin");
        }
        return problems;
    }

    boolean hasPublicBaseUrl() {
        return publicBaseUrl != null && !publicBaseUrl.isBlank();
    }

    static boolean isSafeOrigin(String origin) {
        try {
            URI uri = URI.create(origin);
            String host = uri.getHost();
            if (host == null || uri.getRawUserInfo() != null || uri.getRawQuery() != null
                    || uri.getRawFragment() != null || !uri.getRawPath().isEmpty()
                    || uri.getPort() == 0 || uri.getPort() > 65535) return false;
            return "https".equals(uri.getScheme()) || ("http".equals(uri.getScheme())
                    && ("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host) || "[::1]".equals(host)));
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private static boolean validCredential(String value) {
        return value != null && !value.isBlank() && value.matches("[A-Za-z0-9._-]+");
    }

    @Override
    public String toString() {
        return "Google authentication configuration (enabled=" + enabled + ")";
    }
}
