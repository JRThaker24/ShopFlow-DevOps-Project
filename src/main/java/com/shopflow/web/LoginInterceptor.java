package com.shopflow.web;

import com.shopflow.activity.VisitorIdentity;
import com.shopflow.catalog.CatalogRegistry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Sends visitors who are not signed in to the login page. Only the shop pages are
 * covered, so probes, metrics, pictures and the 404 page always work without login.
 */
@Configuration
public class LoginInterceptor implements HandlerInterceptor, WebMvcConfigurer {

    private static final Set<Class<?>> SHOP_PAGES =
            Set.of(CatalogController.class, CartController.class, OrderController.class);

    private final VisitorIdentity identity;
    private final CatalogRegistry catalog;

    public LoginInterceptor(VisitorIdentity identity, CatalogRegistry catalog) {
        this.identity = identity;
        this.catalog = catalog;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this);
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        if (!(handler instanceof HandlerMethod method) || !SHOP_PAGES.contains(method.getBeanType())) {
            return true;
        }
        if (isUnknownCategory(request)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (identity.currentUser(request).isPresent()) {
            return true;
        }
        response.sendRedirect(request.getContextPath() + "/login");
        return false;
    }

    /** An address such as /books must stay a 404, not become a redirect to the login page. */
    private boolean isUnknownCategory(HttpServletRequest request) {
        return request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) instanceof Map<?, ?> variables
                && variables.get("slug") instanceof String slug
                && catalog.find(slug).isEmpty();
    }
}
