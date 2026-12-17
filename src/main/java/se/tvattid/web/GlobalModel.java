package se.tvattid.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import se.tvattid.booking.BookingProperties;
import se.tvattid.security.CurrentUser;

/** What every page needs: who is logged in, the rules, and whether this is the public demo. */
@ControllerAdvice(basePackages = "se.tvattid.web")
class GlobalModel {

    private final boolean demo;
    private final BookingProperties rules;

    GlobalModel(@Value("${tvattid.demo.enabled:false}") boolean demo, BookingProperties rules) {
        this.demo = demo;
        this.rules = rules;
    }

    @ModelAttribute("me")
    CurrentUser me(@AuthenticationPrincipal CurrentUser me) {
        return me;
    }

    @ModelAttribute("demo")
    boolean demo() {
        return demo;
    }

    @ModelAttribute("maxUpcoming")
    int maxUpcoming() {
        return rules.maxUpcoming();
    }

    @ModelAttribute("daysAhead")
    int daysAhead() {
        return rules.daysAhead();
    }
}
