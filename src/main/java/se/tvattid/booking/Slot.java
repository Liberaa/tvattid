package se.tvattid.booking;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** The five laundry slots of a day, three hours each. */
public enum Slot {
    MORNING(LocalTime.of(7, 0), LocalTime.of(10, 0)),
    LATE_MORNING(LocalTime.of(10, 0), LocalTime.of(13, 0)),
    AFTERNOON(LocalTime.of(13, 0), LocalTime.of(16, 0)),
    EVENING(LocalTime.of(16, 0), LocalTime.of(19, 0)),
    NIGHT(LocalTime.of(19, 0), LocalTime.of(22, 0));

    private final LocalTime start;
    private final LocalTime end;

    Slot(LocalTime start, LocalTime end) {
        this.start = start;
        this.end = end;
    }

    public LocalTime start() {
        return start;
    }

    public LocalTime end() {
        return end;
    }

    public LocalDateTime startOn(LocalDate date) {
        return date.atTime(start);
    }

    /** "07–10", as shown in the schedule. */
    public String label() {
        return "%02d–%02d".formatted(start.getHour(), end.getHour());
    }
}
