package se.tvattid.web;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import se.tvattid.booking.BookingException;
import se.tvattid.booking.BookingService;
import se.tvattid.booking.BookingView;
import se.tvattid.booking.Slot;
import se.tvattid.schedule.ScheduleService;
import se.tvattid.security.CurrentUser;

/** The week schedule, booking a slot and cancelling one. Every form ends with a redirect (PRG). */
@Controller
class ScheduleController {

    private final ScheduleService schedules;
    private final BookingService bookings;

    ScheduleController(ScheduleService schedules, BookingService bookings) {
        this.schedules = schedules;
        this.bookings = bookings;
    }

    @GetMapping("/")
    String home() {
        return "redirect:/boka";
    }

    @GetMapping("/boka")
    String week(@AuthenticationPrincipal CurrentUser me,
                @RequestParam(name = "rum", required = false) Long roomId,
                @RequestParam(name = "vecka", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate week,
                Model model) {
        model.addAttribute("schedule", schedules.week(me, roomId, week));
        model.addAttribute("mine", bookings.upcomingFor(me));
        return "booking/week";
    }

    @PostMapping("/boka")
    String book(@AuthenticationPrincipal CurrentUser me,
                @RequestParam("rum") Long roomId,
                @RequestParam("datum") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                @RequestParam("pass") Slot slot,
                RedirectAttributes flash) {
        try {
            BookingView booked = bookings.book(me, roomId, date, slot);
            flash.addFlashAttribute("success", "Bokat: " + Pages.describe(booked) + ".");
            flash.addFlashAttribute("highlight", booked.id());
        } catch (BookingException rejected) {
            flash.addFlashAttribute("error", rejected.getMessage());
        }
        return "redirect:/boka?rum=" + roomId + "&vecka=" + date;
    }

    @PostMapping("/bokningar/{id}/avboka")
    String cancel(@AuthenticationPrincipal CurrentUser me,
                  @PathVariable Long id,
                  @RequestParam(name = "tillbaka", required = false) String back,
                  RedirectAttributes flash) {
        try {
            bookings.cancel(me, id);
            flash.addFlashAttribute("success", "Passet är avbokat och ledigt för andra.");
        } catch (BookingException rejected) {
            flash.addFlashAttribute("error", rejected.getMessage());
        }
        return "redirect:" + Pages.localPath(back, "/mina");
    }

    @GetMapping("/mina")
    String mine(@AuthenticationPrincipal CurrentUser me, Model model) {
        model.addAttribute("mine", bookings.upcomingFor(me));
        return "booking/mine";
    }
}
