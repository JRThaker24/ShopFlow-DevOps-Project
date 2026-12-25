package com.shopflow.activity;

/** The demo user who is signed in, and the ID of this visit. */
public record Visitor(DemoUser user, String sessionId) {
}
