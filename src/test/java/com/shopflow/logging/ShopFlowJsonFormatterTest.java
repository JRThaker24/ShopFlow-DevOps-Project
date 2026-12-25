package com.shopflow.logging;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.LoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxy;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.slf4j.event.KeyValuePair;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.mock.env.MockEnvironment;

class ShopFlowJsonFormatterTest {

    private final ShopFlowJsonFormatter formatter = new ShopFlowJsonFormatter(new MockEnvironment()
            .withProperty("spring.application.name", "shopflow")
            .withProperty("shopflow.version", "1.0.7")
            .withProperty("shopflow.environment", "dev")
            .withProperty("shopflow.pod-name", "shopflow-blue-0")
            .withProperty("shopflow.deployment-color", "blue"));

    private static LoggingEvent event(String logger, Level level, String message) {
        LoggingEvent event = new LoggingEvent();
        event.setInstant(Instant.parse("2026-12-24T10:30:00Z"));
        event.setLoggerName(logger);
        event.setLevel(level);
        event.setMessage(message);
        event.setMDCPropertyMap(Map.of());
        return event;
    }

    private Map<String, Object> parse(String line) {
        assertThat(line).endsWith("\n");
        assertThat(line.strip()).doesNotContain("\n");
        return JsonParserFactory.getJsonParser().parseMap(line);
    }

    @Test
    void anActivityEventHasTheExpectedFields() {
        LoggingEvent event = event("shopflow.audit", Level.INFO, "Product added to shopping cart");
        event.addKeyValuePair(new KeyValuePair("eventType", "ADD_TO_CART"));
        event.addKeyValuePair(new KeyValuePair("quantity", 1));

        assertThat(parse(formatter.format(event)))
                .containsEntry("timestamp", "2026-12-24T10:30:00.000Z")
                .containsEntry("level", "INFO")
                .containsEntry("service", "shopflow")
                .containsEntry("applicationVersion", "1.0.7")
                .containsEntry("environment", "dev")
                .containsEntry("podName", "shopflow-blue-0")
                .containsEntry("deploymentColor", "blue")
                .containsEntry("eventType", "ADD_TO_CART")
                .containsEntry("quantity", 1)
                .containsEntry("message", "Product added to shopping cart")
                .doesNotContainKey("logger");
    }

    @Test
    void anErrorStaysOnOneLineWithItsStackTrace() {
        LoggingEvent event = event("com.shopflow.Something", Level.ERROR, "Failed: \"quoted\"\nsecond line");
        event.setThrowableProxy(new ThrowableProxy(new IllegalStateException("boom")));

        Map<String, Object> json = parse(formatter.format(event));

        assertThat(json)
                .containsEntry("logger", "com.shopflow.Something")
                .containsEntry("message", "Failed: \"quoted\"\nsecond line");
        assertThat((String) json.get("stackTrace")).contains("IllegalStateException: boom");
    }
}
