package com.shopflow.activity;

import static org.assertj.core.api.Assertions.assertThat;

import com.shopflow.support.Browser;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ExtendWith(OutputCaptureExtension.class)
class ActivityLoggingTest {

    /** The path set in src/test/resources/config/application.properties. */
    private static final Path AUDIT_FILE = Path.of("target/test-logs/audit.log");

    @LocalServerPort
    int port;

    Browser browser;
    int linesBefore;

    @BeforeEach
    void rememberWhereTheAuditFileEnds() throws IOException {
        browser = Browser.signedIn(port);
        linesBefore = auditLines().size();
    }

    private static List<String> auditLines() throws IOException {
        return Files.exists(AUDIT_FILE) ? Files.readAllLines(AUDIT_FILE, StandardCharsets.UTF_8) : List.of();
    }

    private List<Map<String, Object>> newEvents() throws IOException {
        List<String> all = auditLines();
        return all.subList(linesBefore, all.size()).stream()
                .map(line -> JsonParserFactory.getJsonParser().parseMap(line))
                .toList();
    }

    private void addHeadphones(int quantity) {
        browser.post("/cart/items", Map.of("productId", "ELEC-101", "quantity", String.valueOf(quantity)));
    }

    private String placeOrder() {
        addHeadphones(1);
        String location = browser.post("/checkout").headers().firstValue("Location").orElseThrow();
        return location.substring(location.indexOf("/orders/"));
    }

    @Test
    void anActionIsWrittenOnceToTheAuditFileAndOnceToStdout(CapturedOutput output) throws IOException {
        addHeadphones(2);

        List<Map<String, Object>> events = newEvents();
        assertThat(events).hasSize(1);
        Map<String, Object> event = events.getFirst();
        assertThat(event)
                .containsEntry("level", "INFO")
                .containsEntry("service", "shopflow")
                .containsEntry("eventType", "ADD_TO_CART")
                .containsEntry("userName", "asha")
                .containsEntry("category", "ELECTRONICS")
                .containsEntry("productId", "ELEC-101")
                .containsEntry("productName", "Wireless Headphones")
                .containsEntry("quantity", 2)
                .containsEntry("message", "Product added to shopping cart")
                .containsKeys("timestamp", "applicationVersion", "environment", "podName", "requestId");
        assertThat((String) event.get("sessionId")).matches("demo-session-[0-9a-f]{8}");

        assertThat((String) event.get("customerId")).matches("demo-customer-[0-9a-f]{8}");

        String session = (String) event.get("sessionId");
        assertThat(Arrays.stream(output.getOut().split("\\R"))
                .filter(line -> line.contains(session) && line.contains("ADD_TO_CART")))
                .hasSize(1);
    }

    @Test
    void theWholeShoppingJourneyIsRecordedInOrder() throws IOException {
        browser.get("/grocery");
        browser.get("/products/GRO-101");
        addHeadphones(1);
        browser.post("/cart/items/ELEC-101/remove");
        addHeadphones(1);
        browser.get("/checkout");
        String order = browser.post("/checkout").headers().firstValue("Location").orElseThrow();
        order = order.substring(order.indexOf("/orders/"));
        browser.post(order + "/pay");
        browser.post(order + "/delivery");
        browser.post(order + "/delivery");

        assertThat(newEvents()).extracting(e -> e.get("eventType")).containsExactly(
                "VIEW_CATEGORY", "VIEW_PRODUCT", "ADD_TO_CART", "REMOVE_FROM_CART", "ADD_TO_CART",
                "CHECKOUT_STARTED", "ORDER_CREATED", "PAYMENT_COMPLETED", "ORDER_SHIPPED", "ORDER_DELIVERED");
        assertThat(newEvents()).extracting(e -> e.get("customerId")).doesNotContainNull()
                .containsOnly(newEvents().getFirst().get("customerId"));
        assertThat(newEvents().getLast()).containsKey("orderId");
    }

    @Test
    void cancellingAnOrderIsRecordedButARejectedStepIsNot() throws IOException {
        String order = placeOrder();
        browser.post(order + "/cancel");
        browser.post(order + "/pay");

        assertThat(newEvents()).extracting(e -> e.get("eventType"))
                .containsExactly("ADD_TO_CART", "ORDER_CREATED", "ORDER_CANCELLED");
    }

    @Test
    void probesAndMonitoringWriteNothingToTheAuditLog() throws IOException {
        browser.get("/shopflow/isalive");
        browser.get("/shopflow/health");
        browser.get("/actuator/health");
        browser.get("/actuator/prometheus");

        assertThat(newEvents()).isEmpty();
    }

    @Test
    void signingInAndOutIsRecordedWithTheUserNameButNeverThePassword(CapturedOutput output) throws IOException {
        Browser other = new Browser(port);
        other.post("/login", Map.of("userName", "rohan", "password", "never-log-me"));
        other.get("/grocery");
        other.post("/logout");

        assertThat(newEvents()).extracting(e -> e.get("eventType"))
                .containsExactly("LOGIN", "VIEW_CATEGORY", "LOGOUT");
        assertThat(newEvents()).extracting(e -> e.get("userName")).containsOnly("rohan");
        assertThat(newEvents()).extracting(e -> e.get("sessionId")).doesNotContainNull().hasSize(3)
                .containsOnly(newEvents().getFirst().get("sessionId"));
        assertThat(String.join("\n", auditLines())).doesNotContain("never-log-me");
        assertThat(output.getAll()).doesNotContain("never-log-me");
    }

    @Test
    void aForgedUserCookieIsNotAcceptedOrLogged() throws IOException {
        HttpResponse<String> response =
                new Browser(port).get("/", "Cookie", "shopflow_user=someone@example.com");

        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(newEvents()).isEmpty();
    }

    @Test
    void theRequestIdFromTheIngressIsKept() throws IOException {
        HttpResponse<String> response = browser.get("/", "X-Request-ID", "ingress-abc-123");

        assertThat(response.headers().firstValue("X-Request-ID")).contains("ingress-abc-123");
        assertThat(newEvents().getFirst()).containsEntry("requestId", "ingress-abc-123");
    }

    @Test
    void browsingKeepsNothingOnTheServer() throws IOException {
        // Load generators send no cookies: a server session per request would fill the memory.
        browser.get("/");
        browser.get("/products/ELEC-101");

        assertThat(browser.cookie("JSESSIONID")).isNull();
        assertThat(newEvents()).extracting(e -> e.get("sessionId"))
                .containsOnly(browser.cookie("shopflow_session"));
    }

    @Test
    void theRealSessionCookieIsNeverLogged(CapturedOutput output) throws IOException {
        addHeadphones(1);
        browser.get("/cart");

        String realSessionId = browser.cookie("JSESSIONID");
        assertThat(realSessionId).isNotBlank();
        assertThat(String.join("\n", auditLines())).doesNotContain(realSessionId);
        assertThat(output.getAll()).doesNotContain(realSessionId);
    }
}
