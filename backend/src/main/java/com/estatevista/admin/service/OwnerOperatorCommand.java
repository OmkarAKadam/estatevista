package com.estatevista.admin.service;

import java.io.Console;
import java.util.Arrays;

import com.estatevista.EstateVistaApplication;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;

public final class OwnerOperatorCommand {

    private OwnerOperatorCommand() {
    }

    public static void run(String[] args) {
        Console console = System.console();
        if (!isInteractive(console) || args.length != 2
                || !Arrays.asList("bootstrap", "recover", "reissue").contains(args[1])) {
            throw new IllegalArgumentException("Use a trusted interactive console with owner-operator bootstrap, recover, or reissue.");
        }
        String email = console.readLine("Target account email: ");
        String firstName = args[1].equals("bootstrap") ? console.readLine("First name: ") : null;
        String lastName = args[1].equals("bootstrap") ? console.readLine("Last name: ") : null;
        if (!"AUTHORIZE".equals(console.readLine("Type AUTHORIZE to proceed: "))) {
            throw new IllegalStateException("Operator authorization was not provided.");
        }

        SpringApplication application = new SpringApplication(EstateVistaApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        // Supply the explicit setting at command-line precedence as well as on the launcher.
        try (var context = application.run("--spring.main.web-application-type=none")) {
            OperatorAccountService service = context.getBean(OperatorAccountService.class);
            OperatorAccountService.OperatorResult result = switch (args[1]) {
                case "bootstrap" -> service.bootstrap(email, firstName, lastName);
                case "recover" -> service.recover(email);
                case "reissue" -> service.reissue(email);
                default -> throw new IllegalStateException("Unknown operator command.");
            };
            console.printf("Account %s: %s complete.%n", result.accountId(), result.mode());
            if (result.rawActivationToken() != null) {
                console.printf("Activation token (expires %s): %s%n",
                        result.activationExpiresAt(), result.rawActivationToken());
            } else if (result.activationExpiresAt() != null) {
                console.printf("Invitation email requested. Check delivery before closing setup.%n");
            }
        }
    }

    private static boolean isInteractive(Console console) {
        if (console == null) {
            return false;
        }
        try {
            // Newer JDKs can supply a Console even when its streams are redirected.
            return Boolean.TRUE.equals(Console.class.getMethod("isTerminal").invoke(console));
        } catch (NoSuchMethodException exception) {
            // Java 21 exposes a Console only when it can attach to a terminal.
            return true;
        } catch (ReflectiveOperationException exception) {
            return false;
        }
    }
}
