package com.estatevista.seeding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

class SeedArgumentsTest {

    @Test
    void demoDefaultsComeFromTheMode() {
        SeedArguments arguments = SeedArguments.parse(new String[] {"seed-demo"});

        assertThat(arguments.mode()).isEqualTo(SeedMode.DEMO);
        assertThat(arguments.propertyCount()).isEqualTo(40);
        assertThat(arguments.favoriteCount()).isEqualTo(8);
        assertThat(arguments.inquiryCount()).isEqualTo(6);
        assertThat(arguments.conversationCount()).isEqualTo(3);
        assertThat(arguments.messageCount()).isEqualTo(25);
        assertThat(arguments.notificationCount()).isEqualTo(15);
        assertThat(arguments.dryRun()).isFalse();
        assertThat(arguments.images()).isFalse();
        assertThat(arguments.interactions()).isTrue();
    }

    @Test
    void fullDefaultsComeFromTheMode() {
        SeedArguments arguments = SeedArguments.parse(new String[] {"seed-full"});

        assertThat(arguments.mode()).isEqualTo(SeedMode.FULL);
        assertThat(arguments.propertyCount()).isEqualTo(100);
        assertThat(arguments.favoriteCount()).isEqualTo(20);
        assertThat(arguments.inquiryCount()).isEqualTo(15);
        assertThat(arguments.conversationCount()).isEqualTo(8);
        assertThat(arguments.messageCount()).isEqualTo(80);
        assertThat(arguments.notificationCount()).isEqualTo(30);
    }

    @Test
    void everyDocumentedFlagIsAccepted() {
        SeedArguments arguments = SeedArguments.parse(new String[] {
                "seed-demo",
                "--dry-run",
                "--images",
                "--no-interactions",
                "--count=12",
                "--favorites=4",
                "--inquiries=2",
                "--conversations=1",
                "--messages=7",
                "--notifications=9",
                "--confirm-database=estatevista_demo",
                "--image-dir=C:\\seed-images"
        });

        assertThat(arguments.dryRun()).isTrue();
        assertThat(arguments.images()).isTrue();
        assertThat(arguments.interactions()).isFalse();
        assertThat(arguments.propertyCount()).isEqualTo(12);
        assertThat(arguments.favoriteCount()).isEqualTo(4);
        assertThat(arguments.inquiryCount()).isEqualTo(2);
        assertThat(arguments.conversationCount()).isEqualTo(1);
        assertThat(arguments.messageCount()).isEqualTo(7);
        assertThat(arguments.notificationCount()).isEqualTo(9);
        assertThat(arguments.confirmDatabase()).isEqualTo("estatevista_demo");
        assertThat(arguments.imageDirectory()).isEqualTo(Path.of("C:\\seed-images"));
    }

    @Test
    void unknownFlagsAndInvalidCountsAreRejected() {
        assertThatThrownBy(() -> SeedArguments.parse(new String[] {"seed-demo", "--typo"}))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unknown seed option");

        assertThatThrownBy(() -> SeedArguments.parse(new String[] {"seed-demo", "--count=0"}))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("--count");

        assertThatThrownBy(() -> SeedArguments.parse(new String[] {"seed-demo", "--count=abc"}))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("integer");

        assertThatThrownBy(() -> SeedArguments.parse(new String[] {"seed-demo", "--favorites=-1"}))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("--favorites");

        assertThatThrownBy(() -> SeedArguments.parse(new String[] {"seed-other"}))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unknown seed command");
    }

    @Test
    void usageListsTheSafetyFlags() {
        assertThat(SeedArguments.usage())
                .contains("--dry-run")
                .contains("--confirm-database")
                .contains("SEED_ADMIN_PASSWORD");
    }
}
