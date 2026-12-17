package se.tvattid.schedule;

import java.time.LocalDate;
import java.util.List;

import se.tvattid.booking.Slot;

/**
 * One room's week, Monday to Sunday, ready to draw.
 *
 * @param previousWeek a day in the week before, or null if that week is over
 * @param nextWeek     a day in the week after, or null if bookings are not open that far
 */
public record WeekSchedule(
        Room room,
        List<Room> rooms,
        int weekNumber,
        List<Day> days,
        List<Slot> slots,
        LocalDate previousWeek,
        LocalDate nextWeek) {

    public record Room(Long id, String name, String description) {
    }

    public record Day(LocalDate date, boolean today, List<Cell> cells) {

        public long freeCount() {
            return cells.stream().filter(cell -> cell.state() == SlotState.FREE).count();
        }

        /** Every slot has started: the day is over. */
        public boolean over() {
            return cells.stream().allMatch(cell -> cell.state() == SlotState.PASSED);
        }
    }

    /**
     * @param bookingId set when the viewer may act on it (their own booking, or anything for the board)
     * @param detail    a short text: who booked it (board only) or why it is blocked
     */
    public record Cell(LocalDate date, Slot slot, SlotState state, Long bookingId, String detail) {
    }
}
