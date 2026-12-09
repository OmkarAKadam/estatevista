package com.estatevista.common.logging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxy;
import org.junit.jupiter.api.Test;

class SafeThrowableProxyConverterTest {

    @Test
    void exceptionMessageCannotInjectForgedLogLinesButStackShapeRemains() {
        ILoggingEvent event = mock(ILoggingEvent.class);
        when(event.getThrowableProxy()).thenReturn(new ThrowableProxy(
                new IllegalStateException("failure\r\nFORGED level=ERROR\tsecret-shaped-value")));
        SafeThrowableProxyConverter converter = new SafeThrowableProxyConverter();

        String rendered = converter.convert(event);

        assertThat(rendered).contains("java.lang.IllegalStateException", "FORGED level=ERROR");
        assertThat(rendered).doesNotContain("\r");
        assertThat(rendered.lines()).noneMatch(line -> line.startsWith("FORGED"));
        assertThat(rendered.lines()).anyMatch(line -> line.contains("\tat com.estatevista.common.logging"));
    }
}
