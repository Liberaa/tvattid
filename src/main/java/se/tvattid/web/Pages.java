package se.tvattid.web;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import se.tvattid.booking.BookingView;

/** Small helpers shared by the page controllers. */
final class Pages {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.of("sv", "SE"));

    private Pages() {
    }

    /** "onsdag 16 december, 16–19 i Tvättstuga A" */
    static String describe(BookingView booking) {
        return "%s, %s i %s".formatted(day(booking.date()), booking.slot().label(), booking.roomName());
    }

    static String day(LocalDate date) {
        return date.format(DAY);
    }

    /** Only a path on this site, so a crafted link cannot send people elsewhere after a form. */
    static String localPath(String path, String fallback) {
        boolean local = path != null && path.startsWith("/") && !path.startsWith("//")
                && !path.contains("\\") && !path.contains(":");
        return local ? path : fallback;
    }
}
