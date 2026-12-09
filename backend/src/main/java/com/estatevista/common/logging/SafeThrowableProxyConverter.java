package com.estatevista.common.logging;

import ch.qos.logback.classic.pattern.ThrowableProxyConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.StackTraceElementProxy;

/**
 * Renders a conventional stack trace while preventing exception messages,
 * class names, and stack elements from injecting forged log lines.
 */
public final class SafeThrowableProxyConverter extends ThrowableProxyConverter {

    @Override
    public String convert(ILoggingEvent event) {
        IThrowableProxy throwable = event.getThrowableProxy();
        if (throwable == null) {
            return "";
        }
        StringBuilder output = new StringBuilder(2048);
        output.append('\n');
        render(throwable, output, "");
        return output.toString();
    }

    private static void render(IThrowableProxy throwable, StringBuilder output, String caption) {
        String message = throwable.getMessage();
        if (message == null && throwable.getOverridingMessage() != null) {
            message = throwable.getOverridingMessage();
        }
        output.append(SafeMessageConverter.sanitize(caption))
                .append(SafeMessageConverter.sanitize(throwable.getClassName()));
        if (message != null && !message.isBlank()) {
            output.append(": ").append(SafeMessageConverter.sanitize(message));
        }
        StackTraceElementProxy[] stack = throwable.getStackTraceElementProxyArray();
        if (stack != null) {
            for (StackTraceElementProxy element : stack) {
                output.append("\n\t")
                        .append(SafeMessageConverter.sanitize(element.getSTEAsString()));
            }
        }
        int commonFrames = throwable.getCommonFrames();
        if (commonFrames > 0) {
            output.append("\n\t... ").append(commonFrames).append(" common frames omitted");
        }
        IThrowableProxy cause = throwable.getCause();
        if (cause != null && !throwable.isCyclic()) {
            output.append('\n');
            render(cause, output, "Caused by: ");
        }
        IThrowableProxy[] suppressed = throwable.getSuppressed();
        if (suppressed != null) {
            for (IThrowableProxy suppressedThrowable : suppressed) {
                output.append('\n');
                render(suppressedThrowable, output, "Suppressed: ");
            }
        }
    }
}
