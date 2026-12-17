package se.tvattid.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import se.tvattid.demo.DemoAccounts;
import se.tvattid.security.CurrentUser;

@Controller
class LoginController {

    @GetMapping("/login")
    String login(@AuthenticationPrincipal CurrentUser me, Model model) {
        if (me != null) {
            return "redirect:/boka";
        }
        model.addAttribute("demoAccounts", DemoAccounts.ALL);
        return "login";
    }
}
