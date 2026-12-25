package com.shopflow.activity;

import com.shopflow.logging.ShopFlowJsonFormatter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.spi.LoggingEventBuilder;
import org.springframework.stereotype.Component;

/** The only place that writes shopping events. Each one is also counted as a metric. */
@Component
public class ActivityLogger {

    private static final Logger AUDIT = LoggerFactory.getLogger(ShopFlowJsonFormatter.AUDIT_LOGGER);

    private final MeterRegistry meters;

    public ActivityLogger(MeterRegistry meters) {
        this.meters = meters;
    }

    public void record(ActivityEvent event, Visitor visitor) {
        // Labels stay few on purpose: a label per customer or product would overload Prometheus.
        meters.counter("shopflow.events",
                "type", event.type().name(),
                "category", event.category() == null ? "NONE" : event.category()).increment();

        LoggingEventBuilder entry = AUDIT.atInfo()
                .addKeyValue("eventType", event.type().name())
                .addKeyValue("userName", visitor.user().userName())
                .addKeyValue("customerId", visitor.user().customerId())
                .addKeyValue("sessionId", visitor.sessionId());
        add(entry, "category", event.category());
        add(entry, "productId", event.productId());
        add(entry, "productName", event.productName());
        add(entry, "quantity", event.quantity());
        add(entry, "orderId", event.orderId());
        entry.log(event.type().message());
    }

    private static void add(LoggingEventBuilder entry, String key, Object value) {
        if (value != null) {
            entry.addKeyValue(key, value);
        }
    }
}
