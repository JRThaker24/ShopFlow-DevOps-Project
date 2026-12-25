package com.shopflow.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.shopflow.support.Browser;
import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "shopflow.maintenance.enabled=true")
class MaintenanceModeTest {

    @LocalServerPort
    int port;

    @ParameterizedTest
    @ValueSource(strings = {"/", "/grocery", "/cart", "/orders", "/jewellery"})
    void everyShopPathShowsTheMaintenancePage(String path) {
        HttpResponse<String> page = new Browser(port).get(path);

        assertThat(page.statusCode()).isEqualTo(503);
        assertThat(page.headers().firstValue("Retry-After")).isPresent();
        assertThat(page.body()).contains(
                "ShopFlow is currently undergoing scheduled maintenance. Please check back soon.");
    }

    @Test
    void nothingCanBeOrderedDuringMaintenance() {
        assertThat(new Browser(port)
                .post("/cart/items", Map.of("productId", "ELEC-101", "quantity", "1"))
                .statusCode()).isEqualTo(503);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/shopflow/isalive", "/shopflow/health", "/actuator/health"})
    void probesKeepWorkingSoPodsAreNotRestarted(String path) {
        assertThat(new Browser(port).get(path).statusCode()).isEqualTo(200);
    }
}
