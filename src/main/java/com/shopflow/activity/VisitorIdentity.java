package com.shopflow.activity;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * Remembers the demo user and a demo session ID in two cookies that end when the
 * browser closes. They survive a pod restart and need no memory on the server.
 * This is not real security: the password is not checked, and a cookie can be edited.
 * The real session cookie is a credential, so it is never used or logged here.
 */
@Component
public class VisitorIdentity {

    private static final String USER_COOKIE = "shopflow_user";
    private static final String SESSION_COOKIE = "shopflow_session";

    private static final Pattern SESSION_ID = Pattern.compile("demo-session-[0-9a-f]{8}");

    public Visitor signIn(DemoUser user, HttpServletResponse response) {
        setCookie(response, USER_COOKIE, URLEncoder.encode(user.userName(), StandardCharsets.UTF_8));
        return new Visitor(user, newSession(response));
    }

    public void signOut(HttpServletResponse response) {
        for (String name : new String[] {USER_COOKIE, SESSION_COOKIE}) {
            response.addHeader(HttpHeaders.SET_COOKIE,
                    cookie(name, "").maxAge(Duration.ZERO).build().toString());
        }
    }

    /** Empty when nobody is signed in. The cookie must pass the same check as the login form. */
    public Optional<DemoUser> currentUser(HttpServletRequest request) {
        return read(request, USER_COOKIE).flatMap(VisitorIdentity::decode).flatMap(DemoUser::named);
    }

    private static Optional<String> decode(String value) {
        try {
            return Optional.of(URLDecoder.decode(value, StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public Optional<Visitor> identify(HttpServletRequest request, HttpServletResponse response) {
        return currentUser(request).map(user -> new Visitor(user, read(request, SESSION_COOKIE)
                .filter(value -> SESSION_ID.matcher(value).matches())
                .orElseGet(() -> newSession(response))));
    }

    private static Optional<String> read(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        return cookies == null ? Optional.empty() : Arrays.stream(cookies)
                .filter(cookie -> name.equals(cookie.getName()))
                .map(Cookie::getValue)
                .findFirst();
    }

    private static String newSession(HttpServletResponse response) {
        String id = "demo-session-" + UUID.randomUUID().toString().substring(0, 8);
        setCookie(response, SESSION_COOKIE, id);
        return id;
    }

    private static void setCookie(HttpServletResponse response, String name, String value) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(name, value).build().toString());
    }

    private static ResponseCookie.ResponseCookieBuilder cookie(String name, String value) {
        return ResponseCookie.from(name, value).path("/").httpOnly(true).sameSite("Lax");
    }
}
