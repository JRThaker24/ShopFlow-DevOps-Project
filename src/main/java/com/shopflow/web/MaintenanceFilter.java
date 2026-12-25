package com.shopflow.web;

import com.shopflow.config.ShopFlowProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Application-level maintenance fallback, switched on with
 * SHOPFLOW_MAINTENANCE_ENABLED=true. Probe and actuator addresses stay open so
 * that Kubernetes does not restart the pod and monitoring keeps working.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class MaintenanceFilter extends OncePerRequestFilter {

    private final boolean enabled;
    private final String livenessPath;
    private final String readinessPath;
    private final byte[] page;

    public MaintenanceFilter(ShopFlowProperties properties,
                             @Value("${shopflow.probes.liveness-path}") String livenessPath,
                             @Value("${shopflow.probes.readiness-path}") String readinessPath) throws IOException {
        this.enabled = properties.maintenance().enabled();
        this.livenessPath = livenessPath;
        this.readinessPath = readinessPath;
        try (InputStream html = new ClassPathResource("maintenance.html").getInputStream()) {
            this.page = html.readAllBytes();
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return !enabled
                || path.equals(livenessPath)
                || path.equals(readinessPath)
                || path.startsWith("/actuator/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        response.setHeader("Retry-After", "300");
        response.setContentType("text/html;charset=UTF-8");
        response.getOutputStream().write(page);
    }
}
