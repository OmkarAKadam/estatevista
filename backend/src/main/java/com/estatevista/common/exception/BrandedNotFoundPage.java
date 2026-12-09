package com.estatevista.common.exception;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.util.StreamUtils;

/**
 * Loads the packaged branded {@code 404.html} for public document routes.
 *
 * <p>Stage 9.3 serves the frontend from the Spring Boot origin, so a missing
 * public page must render the same page a static host would have returned. Both
 * the MVC exception path and the container error dispatch use this helper so the
 * bytes stay identical. A small self-contained fallback is used only if the
 * classpath resource is unreadable.</p>
 */
final class BrandedNotFoundPage {

    private static final Resource PAGE = new ClassPathResource("static/404.html");
    private static final String FALLBACK = """
            <!doctype html>
            <html lang="en"><head><meta charset="utf-8"><title>Page not found</title></head>
            <body><main><h1>Page not found</h1><p>The page you requested could not be found.</p></main></body></html>
            """;

    private BrandedNotFoundPage() {
    }

    static String html() {
        try (InputStream input = PAGE.getInputStream()) {
            return StreamUtils.copyToString(input, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            return FALLBACK;
        }
    }
}
