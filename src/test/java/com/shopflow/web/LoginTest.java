package com.shopflow.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.shopflow.activity.DemoUser;
import com.shopflow.support.Browser;
import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LoginTest {

    @LocalServerPort
    int port;

    private static String location(HttpResponse<String> response) {
        return response.headers().firstValue("Location").orElseThrow();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "/electronics", "/grocery", "/products/ELEC-101", "/cart", "/checkout", "/orders"})
    void theShopStartsAtTheLoginPage(String path) {
        HttpResponse<String> response = new Browser(port).get(path);

        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(location(response)).endsWith("/login");
    }

    @Test
    void nothingCanBeAddedToACartBeforeLogin() {
        HttpResponse<String> response = new Browser(port)
                .post("/cart/items", Map.of("productId", "ELEC-101", "quantity", "1"));

        assertThat(location(response)).endsWith("/login");
    }

    private static HttpResponse<String> login(Browser browser, String userName, String password) {
        return browser.post("/login", Map.of("userName", userName, "password", password));
    }

    @Test
    void theLoginPageAsksForANameAndAPassword() {
        HttpResponse<String> page = new Browser(port).get("/login");

        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("name=\"userName\"", "type=\"password\"", "register");
    }

    @ParameterizedTest
    @ValueSource(strings = {"jigar_demo", "Test User 1", "\u0906\u0936\u093e", "x"})
    void anyNewNameWithAnyPasswordOpensTheShop(String userName) {
        Browser browser = new Browser(port);

        HttpResponse<String> response = login(browser, userName, "anything");

        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(browser.get("/").body()).contains("Signed in as " + userName, "Log out");
    }

    @Test
    void theSameNameIsTheSameCustomerInEveryBrowser() {
        assertThat(DemoUser.named("Asha").orElseThrow().customerId())
                .isEqualTo(DemoUser.named(" asha ").orElseThrow().customerId())
                .isNotEqualTo(DemoUser.named("rohan").orElseThrow().customerId());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "someone@example.com", "<script>", "a\nb",
            "a-name-that-is-much-longer-than-thirty-characters"})
    void aNameThatShouldNotReachTheLogsIsExplainedAndRejected(String userName) {
        Browser browser = new Browser(port);

        HttpResponse<String> response = login(browser, userName, "anything");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("letters, numbers", "name=\"userName\"").doesNotContain("<script>");
        assertThat(location(browser.get("/"))).endsWith("/login");
    }

    @Test
    void aPasswordMustBeTyped() {
        HttpResponse<String> response = login(new Browser(port), "asha", "");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("Type any password");
    }

    @Test
    void loggingOutEndsTheVisitAndEmptiesTheCart() {
        Browser browser = Browser.signedIn(port);
        browser.post("/cart/items", Map.of("productId", "ELEC-101", "quantity", "1"));
        String firstSession = browser.cookie("shopflow_session");

        assertThat(location(browser.post("/logout"))).endsWith("/login");
        assertThat(location(browser.get("/"))).endsWith("/login");

        login(browser, "rohan", "demo");
        assertThat(browser.get("/cart").body()).contains("Your cart is empty");
        assertThat(browser.cookie("shopflow_session")).isNotEqualTo(firstSession);
    }
}
