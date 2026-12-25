package com.shopflow.health;

import java.util.Map;
import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.LivenessState;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints for the Kubernetes probes. Kubernetes only looks at the HTTP status:
 * 200 means success and 503 means failure.
 *
 * <p>Liveness and readiness are read independently. Nothing here writes to the audit log.
 */
@RestController
public class ProbeController {

    private final ApplicationAvailability availability;

    public ProbeController(ApplicationAvailability availability) {
        this.availability = availability;
    }

    /** Startup and liveness probe: "should this container be restarted?" */
    @GetMapping("${shopflow.probes.liveness-path:/shopflow/isalive}")
    public ResponseEntity<Map<String, String>> isAlive() {
        return answer(availability.getLivenessState() == LivenessState.CORRECT);
    }

    /** Readiness probe: "should this pod receive traffic now?" */
    @GetMapping("${shopflow.probes.readiness-path:/shopflow/health}")
    public ResponseEntity<Map<String, String>> isReady() {
        return answer(availability.getReadinessState() == ReadinessState.ACCEPTING_TRAFFIC);
    }

    private static ResponseEntity<Map<String, String>> answer(boolean healthy) {
        return ResponseEntity
                .status(healthy ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("status", healthy ? "UP" : "DOWN"));
    }
}
