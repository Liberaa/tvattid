package se.tvattid.schedule;

/** How a slot looks to the person viewing the schedule. */
public enum SlotState {
    /** Free and bookable right now. */
    FREE,
    /** Booked by the viewer's household. */
    MINE,
    /** Booked by another household. */
    TAKEN,
    /** Closed by the board. */
    BLOCKED,
    /** Already started or over. */
    PASSED,
    /** Free, but further ahead than bookings are open. */
    NOT_OPEN
}
