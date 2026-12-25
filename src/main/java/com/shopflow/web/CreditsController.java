package com.shopflow.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Names the photographers, as the photo licences require. Open without login. */
@Controller
public class CreditsController {

    @GetMapping("/credits")
    public String page() {
        return "credits";
    }
}
