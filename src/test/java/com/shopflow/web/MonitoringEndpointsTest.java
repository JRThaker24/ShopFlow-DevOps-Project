package com.shopflow.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.shopflow.support.Browser;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;

/** @AutoConfigureMetrics switches the Prometheus export on, which tests leave off by default. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMetrics
class MonitoringEndpointsTest {

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    @AfterEach
    void restoreReadiness() {
        AvailabilityChangeEvent.publish(context, ReadinessState.ACCEPTING_TRAFFIC);
    }

    private String scrape() {
        return new Browser(port).get("/actuator/prometheus").body();
    }

    @Test
    void prometheusHasJvmAndHttpMetricsWithTheApplicationName() {
        Browser.signedIn(port).get("/grocery");

        assertThat(scrape())
                .contains("jvm_memory_used_bytes", "jvm_threads_live_threads", "jvm_gc_")
                .contains("http_server_requests_seconds_count", "http_server_requests_seconds_bucket")
                .contains("application=\"shopflow\"");
    }

    @Test
    void shoppingEventsAreCountedWithoutHighCardinalityLabels() {
        Browser.signedIn(port).post("/cart/items", Map.of("productId", "ELEC-101", "quantity", "1"));

        String metrics = scrape();

        assertThat(metrics.lines().filter(line -> line.startsWith("shopflow_events_total{")))
                .anySatisfy(line -> assertThat(line)
                        .contains("type=\"ADD_TO_CART\"", "category=\"ELECTRONICS\""));
        assertThat(metrics).doesNotContain("ELEC-101", "demo-customer", "demo-session", "asha");
    }

    @Test
    void healthGaugesFollowTheProbeState() {
        assertThat(scrape()).containsPattern("shopflow_app_ready\\{[^}]*} 1\\.0")
                .containsPattern("shopflow_app_live\\{[^}]*} 1\\.0");

        AvailabilityChangeEvent.publish(context, ReadinessState.REFUSING_TRAFFIC);

        assertThat(scrape()).containsPattern("shopflow_app_ready\\{[^}]*} 0\\.0");
    }

    @Test
    void actuatorHealthGivesStatusOnly() {
        assertThat(new Browser(port).get("/actuator/health").body())
                .contains("\"status\":\"UP\"")
                .doesNotContain("diskSpace", "components");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/env", "/actuator/beans", "/actuator/heapdump", "/actuator/info",
            "/actuator/loggers", "/actuator/metrics"})
    void otherActuatorEndpointsAreNotExposed(String path) {
        assertThat(new Browser(port).get(path).statusCode()).isEqualTo(404);
    }
}
