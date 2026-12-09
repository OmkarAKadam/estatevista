package com.estatevista.common.logging;

import ch.qos.logback.classic.pattern.MessageConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

/** Prevents untrusted message content from creating forged log lines. */
public final class SafeMessageConverter extends MessageConverter {

    @Override
    public String convert(ILoggingEvent event) {
        return sanitize(super.convert(event));
    }

    /** Replaces line, tab and terminal-control separators with spaces. */
    public static String sanitize(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        StringBuilder result = new StringBuilder(value.length());
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (character < ' ' || character == '\u007F'
                    || character == '\u2028' || character == '\u2029') {
                result.append(' ');
            } else {
                result.append(character);
            }
        }
        return result.toString();
    }
}
