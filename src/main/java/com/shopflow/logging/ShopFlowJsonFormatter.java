package com.shopflow.logging;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.event.KeyValuePair;
import org.springframework.boot.json.JsonWriter;
import org.springframework.boot.logging.structured.StructuredLogFormatter;
import org.springframework.core.env.Environment;

/**
 * Writes every log entry as one line of JSON. Spring Boot creates this class
 * from logback-spring.xml and passes in the application settings.
 */
public class ShopFlowJsonFormatter implements StructuredLogFormatter<ILoggingEvent> {

    public static final String AUDIT_LOGGER = "shopflow.audit";

    private static final DateTimeFormatter TIMESTAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSX").withZone(ZoneOffset.UTC);

    private final JsonWriter<Map<String, Object>> writer = JsonWriter.standard();
    private final Map<String, Object> release = new LinkedHashMap<>();

    public ShopFlowJsonFormatter(Environment environment) {
        release.put("service", environment.getProperty("spring.application.name", "shopflow"));
        release.put("applicationVersion", environment.getProperty("shopflow.version", "unknown"));
        release.put("environment", environment.getProperty("shopflow.environment", "unknown"));
        release.put("podName", environment.getProperty("shopflow.pod-name", "unknown"));
        release.put("deploymentColor", environment.getProperty("shopflow.deployment-color", "none"));
    }

    @Override
    public String format(ILoggingEvent event) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("timestamp", TIMESTAMP.format(event.getInstant()));
        json.put("level", event.getLevel().toString());
        json.putAll(release);

        List<KeyValuePair> fields = event.getKeyValuePairs();
        if (fields != null) {
            fields.forEach(field -> json.put(field.key, field.value));
        }
        // requestId and anything else placed in the logging context
        json.putAll(event.getMDCPropertyMap());
        json.put("message", event.getFormattedMessage());

        if (!AUDIT_LOGGER.equals(event.getLoggerName())) {
            json.put("logger", event.getLoggerName());
        }
        if (event.getThrowableProxy() != null) {
            json.put("stackTrace", ThrowableProxyUtil.asString(event.getThrowableProxy()));
        }
        return writer.writeToString(json) + "\n";
    }
}
