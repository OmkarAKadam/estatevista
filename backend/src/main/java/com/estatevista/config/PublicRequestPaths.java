package com.estatevista.config;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Classifies requests that target a public HTML document rather than an API,
 * Actuator, WebSocket or static-asset resource.
 *
 * <p>Stage 9.3 serves the packaged frontend from the Spring Boot origin, so an
 * unknown public page must reach the MVC dispatcher and render the branded
 * {@code 404.html}. The reserved prefixes keep the deny-by-default contract for
 * every non-document surface: an API, Actuator or WebSocket path is never
 * classified as a public document and is still evaluated by its explicit
 * security matcher.</p>
 */
public final class PublicRequestPaths {

    private PublicRequestPaths() {
    }

    /**
     * Returns the request path with any configured context path removed and a
     * leading slash guaranteed.
     */
    public static String pathWithinApplication(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri == null || uri.isBlank()) {
            return "/";
        }
        String contextPath = request.getContextPath();
        String path = contextPath != null
                && !contextPath.isEmpty()
                && uri.startsWith(contextPath)
                        ? uri.substring(contextPath.length())
                        : uri;
        if (path.isEmpty()) {
            return "/";
        }
        return path.startsWith("/") ? path : "/" + path;
    }

    /**
     * True for a {@code GET} request that addresses a public document route.
     */
    public static boolean isPublicDocumentGet(HttpServletRequest request) {
        return "GET".equalsIgnoreCase(request.getMethod())
                && isPublicDocumentPath(pathWithinApplication(request));
    }

    /**
     * True when the path is outside the reserved API, Actuator, WebSocket and
     * error prefixes and is shaped like an HTML document (no file extension or
     * an {@code .html} suffix).
     */
    public static boolean isPublicDocumentPath(String path) {
        String candidate = path == null || path.isBlank() ? "/" : path;
        return !isReserved(candidate) && isDocumentShaped(candidate);
    }

    private static boolean isReserved(String path) {
        return hasPrefix(path, "/api")
                || hasPrefix(path, "/actuator")
                || hasPrefix(path, "/ws")
                || hasPrefix(path, "/error")
                || hasPrefix(path, "/oauth2")
                || hasPrefix(path, "/login/oauth2");
    }

    private static boolean isDocumentShaped(String path) {
        String lastSegment = path.substring(path.lastIndexOf('/') + 1);
        int extension = lastSegment.lastIndexOf('.');
        return extension < 0 || lastSegment.substring(extension).equalsIgnoreCase(".html");
    }

    private static boolean hasPrefix(String path, String prefix) {
        return path.equals(prefix) || path.startsWith(prefix + "/");
    }
}
