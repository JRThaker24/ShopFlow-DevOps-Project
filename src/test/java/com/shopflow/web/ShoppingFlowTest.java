package com.shopflow.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.shopflow.support.Browser;
import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ShoppingFlowTest {

    @LocalServerPort
    int port;

    Browser browser;

    @BeforeEach
    void openBrowser() {
        browser = Browser.signedIn(port);
    }

    private void addToCart(String productId, int quantity) {
        HttpResponse<String> response = browser.post("/cart/items",
                Map.of("productId", productId, "quantity", String.valueOf(quantity)));
        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(location(response)).endsWith("/cart");
    }

    /** Puts one item in the cart, places the order and returns its page address. */
    private String placeOrder() {
        addToCart("ELEC-101", 1);
        HttpResponse<String> response = browser.post("/checkout");
        assertThat(response.statusCode()).isEqualTo(302);
        String location = location(response);
        return location.substring(location.indexOf("/orders/"));
    }

    private static String location(HttpResponse<String> response) {
        return response.headers().firstValue("Location").orElseThrow();
    }

    @Test
    void addedProductsAppearInTheCartWithATotal() {
        addToCart("ELEC-101", 1);
        addToCart("ELEC-101", 1);
        addToCart("GRO-101", 1);

        String cart = browser.get("/cart").body();

        assertThat(cart).contains("Wireless Headphones", "Basmati Rice", "10,747.00", "Cart (3)");
    }

    @Test
    void removingAProductTakesItOutOfTheCart() {
        addToCart("ELEC-101", 2);

        browser.post("/cart/items/ELEC-101/remove");

        assertThat(browser.get("/cart").body())
                .contains("Your cart is empty")
                .doesNotContain("Wireless Headphones");
    }

    @Test
    void eachBrowserHasItsOwnCart() {
        addToCart("ELEC-101", 1);

        assertThat(Browser.signedIn(port).get("/cart").body()).contains("Your cart is empty");
    }

    @Test
    void unknownProductCannotBeAdded() {
        assertThat(browser.post("/cart/items", Map.of("productId", "NOPE-1", "quantity", "1")).statusCode())
                .isEqualTo(404);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "11", "abc"})
    void quantityOutsideOneToTenIsRejected(String quantity) {
        assertThat(browser.post("/cart/items", Map.of("productId", "ELEC-101", "quantity", quantity)).statusCode())
                .isEqualTo(400);
    }

    @Test
    void checkoutWithAnEmptyCartGoesBackToTheCart() {
        assertThat(location(browser.get("/checkout"))).endsWith("/cart");
        assertThat(location(browser.post("/checkout"))).endsWith("/cart");
    }

    @Test
    void placingAnOrderEmptiesTheCartAndWaitsForPayment() {
        addToCart("ELEC-101", 1);
        assertThat(browser.get("/checkout").body()).contains("Wireless Headphones", "Place order");

        String order = browser.post("/checkout").headers().firstValue("Location").orElseThrow();
        String page = browser.get(order.substring(order.indexOf("/orders/"))).body();

        assertThat(page).contains("Placed", "Payment pending", "Waiting for payment");
        assertThat(browser.get("/cart").body()).contains("Your cart is empty");
        assertThat(browser.get("/orders").body()).contains("ORD-");
    }

    @Test
    void anOrderMovesFromPaymentToDelivery() {
        String order = placeOrder();

        browser.post(order + "/pay");
        assertThat(browser.get(order).body()).contains("Paid (simulated)", "Being prepared");
        browser.post(order + "/delivery");
        assertThat(browser.get(order).body()).contains("On the way");
        browser.post(order + "/delivery");
        assertThat(browser.get(order).body()).contains("Delivered");

        assertThat(browser.post(order + "/cancel").statusCode()).isEqualTo(409);
    }

    @Test
    void cancellingAPaidOrderRefundsIt() {
        String order = placeOrder();
        browser.post(order + "/pay");

        browser.post(order + "/cancel");

        assertThat(browser.get(order).body()).contains("Cancelled", "Refunded (simulated)");
    }

    @Test
    void stepsOutOfOrderAreRejected() {
        String order = placeOrder();

        assertThat(browser.post(order + "/delivery").statusCode()).isEqualTo(409);
        browser.post(order + "/pay");
        assertThat(browser.post(order + "/pay").statusCode()).isEqualTo(409);
    }

    @Test
    void anOrderIsOnlyVisibleToTheBrowserThatPlacedIt() {
        String order = placeOrder();

        assertThat(Browser.signedIn(port).get(order).statusCode()).isEqualTo(404);
        assertThat(browser.get("/orders/ORD-unknown").statusCode()).isEqualTo(404);
    }
}
