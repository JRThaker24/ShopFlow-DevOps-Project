package com.shopflow.health;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.LivenessState;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.stereotype.Component;

/** Publishes the probe states as metrics: 1 means healthy, 0 means not. */
@Component
public class AvailabilityMetrics implements MeterBinder {

    private final ApplicationAvailability availability;

    public AvailabilityMetrics(ApplicationAvailability availability) {
        this.availability = availability;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder("shopflow.app.live", availability,
                        a -> a.getLivenessState() == LivenessState.CORRECT ? 1 : 0)
                .register(registry);
        Gauge.builder("shopflow.app.ready", availability,
                        a -> a.getReadinessState() == ReadinessState.ACCEPTING_TRAFFIC ? 1 : 0)
                .register(registry);
    }
}
