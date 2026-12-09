package com.estatevista.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SafeMessageConverterTest {

    @Test
    void lineSeparatorsAndTerminalControlsCannotForgeLogLines() {
        String input = "safe\r\nFORGED level=ERROR\t\f\b\u001B\u2028\u2029";

        String sanitized = SafeMessageConverter.sanitize(input);

        assertThat(sanitized).doesNotContain("\r", "\n", "\t", "\f", "\b", "\u001B", "\u2028", "\u2029");
        assertThat(sanitized).contains("FORGED level=ERROR"); // content remains, structure cannot be injected
    }
}
