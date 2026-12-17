package se.tvattid.booking;

/**
 * A booking that the rules do not allow. The message is written for the
 * resident and shown as it is; the reason tells the API which status to send.
 */
public class BookingException extends RuntimeException {

    public enum Reason {
        NOT_FOUND,
        SLOT_TAKEN,
        ALREADY_STARTED,
        TOO_FAR_AHEAD,
        ONE_PER_DAY,
        LIMIT_REACHED,
        NOT_YOURS,
        NO_HOUSEHOLD
    }

    private final Reason reason;

    public BookingException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
