package com.shopflow.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.shopflow.support.Browser;
import java.net.http.HttpResponse;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * The categories are fixed here on purpose: this test stays valid after a new
 * category is added to application.yml during the upgrade demonstration.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "shopflow.categories=electronics,grocery,clothing")
class NotFoundPageTest {

    @LocalServerPort
    int port;

    @ParameterizedTest
    @ValueSource(strings = {"/jewellery", "/books", "/random-page", "/a/b/c", "/home-appliances", "/Grocery"})
    void unsupportedPathShowsTheShopFlow404Page(String path) {
        HttpResponse<String> page = new Browser(port).get(path);

        assertThat(page.statusCode()).isEqualTo(404);
        assertThat(page.headers().firstValue("Location")).isEmpty();
        assertThat(page.body())
                .contains("Page not found", "ShopFlow", "href=\"/grocery\"")
                .doesNotContain("Whitelabel");
    }
}
