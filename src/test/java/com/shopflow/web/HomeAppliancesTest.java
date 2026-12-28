package com.shopflow.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.shopflow.support.Browser;
import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "shopflow.categories=electronics,grocery,clothing,home-appliances")
@ExtendWith(OutputCaptureExtension.class)
class HomeAppliancesTest {

    @LocalServerPort
    int port;

    @Test
    void pageIsServedAndLinkedFromTheMenu() {
        Browser browser = Browser.signedIn(port);

        HttpResponse<String> page = browser.get("/home-appliances");

        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("Home Appliances", "Air Fryer", "Add to cart");
        assertThat(browser.get("/").body()).contains("href=\"/home-appliances\"");
        assertThat(page.body()).contains("/images/products/HOME-101.jpg");
        assertThat(browser.get("/credits").body()).contains("Air Fryer", "Water Purifier");
        for (int id = 101; id <= 104; id++) {
            assertThat(browser.get("/images/products/HOME-" + id + ".jpg").statusCode()).isEqualTo(200);
        }
    }

    @Test
    void anApplianceCanBeViewedAndBought(CapturedOutput output) {
        Browser browser = Browser.signedIn(port);
        assertThat(browser.get("/products/HOME-101").statusCode()).isEqualTo(200);

        browser.post("/cart/items", Map.of("productId", "HOME-101", "quantity", "1"));

        assertThat(browser.get("/cart").body()).contains("Air Fryer", "5,499.00");
        assertThat(browser.post("/checkout").statusCode()).isEqualTo(302);
        assertThat(output.getOut()).contains("\"category\":\"HOME_APPLIANCES\"");
    }
}
