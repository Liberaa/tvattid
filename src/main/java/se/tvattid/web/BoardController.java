package se.tvattid.web;

import java.time.Clock;
import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import se.tvattid.board.BoardService;
import se.tvattid.booking.BookingException;
import se.tvattid.booking.BookingService;
import se.tvattid.booking.BookingView;
import se.tvattid.booking.Slot;
import se.tvattid.security.CurrentUser;

/** The board's page (/styrelsen): the coming week, and closing slots for service. */
@Controller
@RequestMapping("/styrelsen")
class BoardController {

    private final BoardService board;
    private final BookingService bookings;
    private final Clock clock;

    BoardController(BoardService board, BookingService bookings, Clock clock) {
        this.board = board;
        this.bookings = bookings;
        this.clock = clock;
    }

    @GetMapping
    String overview(Model model) {
        model.addAttribute("overview", board.overview());
        model.addAttribute("slots", Slot.values());
        model.addAttribute("today", LocalDate.now(clock));
        return "board/overview";
    }

    @PostMapping("/sparra")
    String block(@AuthenticationPrincipal CurrentUser me,
                 @RequestParam("rum") Long roomId,
                 @RequestParam("datum") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                 @RequestParam("pass") Slot slot,
                 @RequestParam(name = "orsak", defaultValue = "") String reason,
                 RedirectAttributes flash) {
        String why = reason.isBlank() ? "Spärrat av styrelsen" : reason.strip();
        if (why.length() > 120) {
            flash.addFlashAttribute("error", "Skriv orsaken med högst 120 tecken.");
            return "redirect:/styrelsen";
        }
        try {
            BookingView blocked = bookings.block(me, roomId, date, slot, why);
            flash.addFlashAttribute("success", "Spärrat: " + Pages.describe(blocked) + ".");
        } catch (BookingException rejected) {
            flash.addFlashAttribute("error", rejected.getMessage());
        }
        return "redirect:/styrelsen";
    }
}
