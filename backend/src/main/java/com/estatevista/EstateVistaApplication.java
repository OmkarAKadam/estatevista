package com.estatevista;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

/**
 * EstateVista V2 backend entry point.
 *
 * <p>The application is a modular Spring Boot monolith that serves the packaged
 * static frontend, the REST API and the WebSocket/STOMP endpoint from one
 * origin. Authentication, authorization, property, inquiry, chat, dashboard,
 * notification and administrative modules are implemented and covered by the
 * automated suites.</p>
 *
 * <p>The non-web command entry points ({@code seed-demo}, {@code seed-full} and
 * {@code owner-operator}) run against an explicitly configured database and
 * never start the HTTP server. Boot's default in-memory user is excluded so the
 * application never starts with generated credentials.</p>
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
public class EstateVistaApplication {

    public static void main(String[] args) {
        if (args.length > 0 && args[0].equals("owner-operator")) {
            com.estatevista.admin.service.OwnerOperatorCommand.run(args);
            return;
        }
        if (args.length > 0
                && (args[0].equals("seed-demo") || args[0].equals("seed-full"))) {
            com.estatevista.seeding.SeedCommand.run(args);
            return;
        }
        SpringApplication.run(EstateVistaApplication.class, args);
    }
}
