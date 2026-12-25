package com.shopflow.health;

import static org.assertj.core.api.Assertions.assertThat;

import com.shopflow.support.Browser;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.LivenessState;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ProbeEndpointsTest {

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    Browser browser;

    @BeforeEach
    void openBrowser() {
        browser = new Browser(port);
    }

    @AfterEach
    void restoreState() {
        AvailabilityChangeEvent.publish(context, LivenessState.CORRECT);
        AvailabilityChangeEvent.publish(context, ReadinessState.ACCEPTING_TRAFFIC);
    }

    @Test
    void bothProbesReturn200WhenTheApplicationIsHealthy() {
        assertThat(browser.get("/shopflow/isalive").statusCode()).isEqualTo(200);
        assertThat(browser.get("/shopflow/health").statusCode()).isEqualTo(200);
    }

    @Test
    void readinessFailsOnItsOwnWithoutAffectingLiveness() {
        AvailabilityChangeEvent.publish(context, ReadinessState.REFUSING_TRAFFIC);

        HttpResponse<String> readiness = browser.get("/shopflow/health");

        assertThat(readiness.statusCode()).isEqualTo(503);
        assertThat(readiness.body()).contains("DOWN");
        assertThat(browser.get("/shopflow/isalive").statusCode()).isEqualTo(200);
    }

    @Test
    void brokenLivenessReturns503WithoutChangingReadiness() {
        AvailabilityChangeEvent.publish(context, LivenessState.BROKEN);

        assertThat(browser.get("/shopflow/isalive").statusCode()).isEqualTo(503);
        assertThat(browser.get("/shopflow/health").statusCode()).isEqualTo(200);
    }

    @Test
    void probesDoNotCreateSessionsOrCookies() {
        HttpResponse<String> response = browser.get("/shopflow/health");

        assertThat(response.headers().allValues("Set-Cookie")).isEmpty();
    }
}
