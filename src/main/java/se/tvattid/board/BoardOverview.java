package se.tvattid.board;

import java.time.LocalDate;
import java.util.List;

import se.tvattid.booking.BookingView;
import se.tvattid.schedule.WeekSchedule;

/**
 * The board's view of the coming seven days.
 *
 * @param capacity how many slots are left to use in the period, over all rooms
 */
public record BoardOverview(
        LocalDate from,
        LocalDate to,
        List<BookingView> bookings,
        List<WeekSchedule.Room> rooms,
        long booked,
        long blocked,
        long capacity) {

    /** Share of the remaining slots that are booked, 0–100. */
    public long percentBooked() {
        long open = capacity - blocked;
        return open <= 0 ? 0 : Math.round(100.0 * booked / open);
    }
}
