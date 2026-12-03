package edu.studentplanner.api;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {
    @GetMapping({"/dashboard", "/assignments", "/courses", "/schedule", "/login", "/signup"})
    public String page() { return "forward:/index.html"; }
}
