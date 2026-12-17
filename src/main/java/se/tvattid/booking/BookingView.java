package se.tvattid.booking;

import java.time.LocalDate;

/** A booking as the pages and the API show it, read inside the transaction. */
public record BookingView(
        Long id,
        Long roomId,
        String roomName,
        LocalDate date,
        Slot slot,
        BookingKind kind,
        String apartment,
        String note) {

    public static BookingView of(Booking booking) {
        return new BookingView(
                booking.getId(),
                booking.getRoom().getId(),
                booking.getRoom().getName(),
                booking.getDate(),
                booking.getSlot(),
                booking.getKind(),
                booking.getHousehold() == null ? null : booking.getHousehold().getApartment(),
                booking.getNote());
    }
}
