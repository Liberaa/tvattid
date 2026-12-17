package se.tvattid.board;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import se.tvattid.booking.Booking;
import se.tvattid.booking.BookingRepository;
import se.tvattid.booking.BookingView;
import se.tvattid.booking.Slot;
import se.tvattid.room.LaundryRoomRepository;
import se.tvattid.schedule.WeekSchedule;

/** What the board sees: every booking in the coming week, and how full the rooms are. */
@Service
public class BoardService {

    static final int DAYS = 7;

    private final BookingRepository bookings;
    private final LaundryRoomRepository rooms;
    private final Clock clock;

    public BoardService(BookingRepository bookings, LaundryRoomRepository rooms, Clock clock) {
        this.bookings = bookings;
        this.rooms = rooms;
        this.clock = clock;
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public BoardOverview overview() {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate from = now.toLocalDate();
        LocalDate to = from.plusDays(DAYS - 1);

        List<WeekSchedule.Room> allRooms = rooms.findAllByOrderByIdAsc().stream()
                .map(room -> new WeekSchedule.Room(room.getId(), room.getName(), room.getDescription()))
                .toList();
        List<Booking> upcoming = bookings.findAllBetween(from, to).stream()
                .filter(booking -> booking.isUpcoming(now))
                .toList();

        long blocked = upcoming.stream().filter(Booking::isBlocked).count();
        long slotsLeft = from.datesUntil(to.plusDays(1))
                .mapToLong(date -> Arrays.stream(Slot.values())
                        .filter(slot -> slot.startOn(date).isAfter(now))
                        .count())
                .sum();

        return new BoardOverview(from, to,
                upcoming.stream().map(BookingView::of).sorted(
                        Comparator.comparing(BookingView::date)
                                .thenComparing(BookingView::slot)
                                .thenComparing(BookingView::roomId)).toList(),
                allRooms,
                upcoming.size() - blocked,
                blocked,
                slotsLeft * allRooms.size());
    }
}
