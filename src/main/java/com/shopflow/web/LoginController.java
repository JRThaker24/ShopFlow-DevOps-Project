package com.shopflow.web;

import com.shopflow.activity.ActivityEvent;
import com.shopflow.activity.ActivityLogger;
import com.shopflow.activity.DemoUser;
import com.shopflow.activity.EventType;
import com.shopflow.activity.VisitorIdentity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.Optional;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Demo login: any name with any password opens the shop. */
@Controller
public class LoginController {

    private final VisitorIdentity identity;
    private final ActivityLogger activity;

    public LoginController(VisitorIdentity identity, ActivityLogger activity) {
        this.identity = identity;
        this.activity = activity;
    }

    @GetMapping("/login")
    public String page() {
        return "login";
    }

    /** A new name is registered simply by using it. The password is never checked, stored or logged. */
    @PostMapping("/login")
    public String login(@RequestParam(defaultValue = "") String userName,
                        @RequestParam(defaultValue = "") String password,
                        HttpServletRequest request, HttpServletResponse response, Model model) {
        Optional<DemoUser> user = DemoUser.named(userName);
        if (user.isEmpty() || password.isEmpty()) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            model.addAttribute("userName", userName);
            model.addAttribute("problem", user.isEmpty()
                    ? "Use up to 30 letters, numbers, spaces, dots, dashes or underscores, starting with a letter "
                            + "or number. Email addresses are not accepted, because the name is written to the logs."
                    : "Type any password to continue.");
            return "login";
        }
        forgetCartAndOrders(request);
        activity.record(ActivityEvent.of(EventType.LOGIN), identity.signIn(user.get(), response));
        return "redirect:/";
    }

    @PostMapping("/logout")
    public String logout(HttpServletRequest request, HttpServletResponse response) {
        identity.identify(request, response)
                .ifPresent(visitor -> activity.record(ActivityEvent.of(EventType.LOGOUT), visitor));
        forgetCartAndOrders(request);
        identity.signOut(response);
        return "redirect:/login";
    }

    /** The next user in the same browser must not see this user's cart. */
    private static void forgetCartAndOrders(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }
}
