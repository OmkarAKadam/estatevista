package com.estatevista.seeding;

import java.util.List;
import java.util.Locale;

/** Immutable outcome of one seeder run. */
public record SeedSummary(
        SeedMode mode,
        boolean dryRun,
        String catalog,
        int propertyTarget,
        int publishedTarget,
        int propertiesCreated,
        int propertiesReused,
        int publishedActual,
        int draftsActual,
        int accountsCreated,
        int accountsReused,
        int imagesUploaded,
        int favoritesCreated,
        int inquiriesCreated,
        int conversationsCreated,
        int messagesCreated,
        int notificationsCreated,
        List<String> warnings,
        List<String> blockers,
        long elapsedMillis) {

    public SeedSummary {
        warnings = List.copyOf(warnings);
        blockers = List.copyOf(blockers);
    }

    public boolean hasBlockers() {
        return !blockers.isEmpty();
    }

    public String toConsole() {
        StringBuilder out = new StringBuilder();
        out.append(System.lineSeparator());
        out.append("EstateVista ").append(mode.command()).append(" summary")
                .append(System.lineSeparator());
        out.append("  database:            ").append(catalog).append(System.lineSeparator());
        out.append("  mode:                ").append(dryRun ? "DRY RUN (no writes)" : "APPLIED")
                .append(System.lineSeparator());
        out.append("  properties:          ").append(propertiesCreated).append(" created, ")
                .append(propertiesReused).append(" reused, target ")
                .append(propertyTarget).append(System.lineSeparator());
        out.append("  publication:         ").append(publishedActual).append(" published, ")
                .append(draftsActual).append(" draft, target ")
                .append(publishedTarget).append(" published").append(System.lineSeparator());
        out.append("  accounts:            ").append(accountsCreated).append(" created, ")
                .append(accountsReused).append(" reused").append(System.lineSeparator());
        out.append("  images uploaded:     ").append(imagesUploaded).append(System.lineSeparator());
        out.append("  interactions:        ").append(favoritesCreated).append(" favorites, ")
                .append(inquiriesCreated).append(" inquiries, ")
                .append(conversationsCreated).append(" conversations, ")
                .append(messagesCreated).append(" messages, ")
                .append(notificationsCreated).append(" notifications")
                .append(System.lineSeparator());
        if (!warnings.isEmpty()) {
            out.append("  warnings:").append(System.lineSeparator());
            for (String warning : warnings) {
                out.append("    - ").append(warning).append(System.lineSeparator());
            }
        }
        if (!blockers.isEmpty()) {
            out.append("  blockers:").append(System.lineSeparator());
            for (String blocker : blockers) {
                out.append("    - ").append(blocker).append(System.lineSeparator());
            }
        }
        out.append(String.format(Locale.ROOT, "  elapsed:             %.2f s%n",
                elapsedMillis / 1000.0));
        return out.toString();
    }
}
