package com.estatevista.email;

import java.net.URI;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.email")
public record BrevoProperties(boolean enabled, String apiKey, String senderName, String senderEmail,
                              String contactRecipient, String publicOrigin) {
    void validate(boolean production) {
        if (!enabled) return;
        require(apiKey != null && apiKey.matches("[!-~]{10,512}"), "BREVO_API_KEY");
        require(senderName != null && !senderName.isBlank() && senderName.length() <= 100
                && senderName.chars().noneMatch(Character::isISOControl), "BREVO_SENDER_NAME");
        require(validAddress(senderEmail), "BREVO_SENDER_EMAIL");
        require(validAddress(contactRecipient), "CONTACT_RECIPIENT_EMAIL");
        require(validOrigin(publicOrigin, production), "EMAIL_PUBLIC_BASE_URL");
    }

    public static boolean validAddress(String address) {
        return address != null && address.length() <= 254
                && address.matches("[^\\s@<>(),;:\"\\p{Cntrl}]+@(?:[A-Za-z0-9-]+\\.)+[A-Za-z0-9-]+");
    }

    private static boolean validOrigin(String value, boolean production) {
        try {
            if (value == null) return false;
            URI uri = URI.create(value);
            String host = uri.getHost();
            return host != null && uri.getUserInfo() == null && uri.getRawPath().isEmpty()
                    && uri.getRawQuery() == null && uri.getRawFragment() == null
                    && uri.getPort() != 0 && uri.getPort() <= 65535
                    && ("https".equals(uri.getScheme()) || (!production && "http".equals(uri.getScheme())
                    && ("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host) || "[::1]".equals(host))));
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private static void require(boolean valid, String variable) {
        if (!valid) throw new IllegalStateException("Brevo enabled but invalid configuration for " + variable);
    }

    @Override
    public String toString() {
        return "Brevo configuration (enabled=" + enabled + ")";
    }
}
