package se.tvattid.booking;

import static se.tvattid.booking.BookingException.Reason.ALREADY_STARTED;
import static se.tvattid.booking.BookingException.Reason.LIMIT_REACHED;
import static se.tvattid.booking.BookingException.Reason.NOT_FOUND;
import static se.tvattid.booking.BookingException.Reason.NOT_YOURS;
import static se.tvattid.booking.BookingException.Reason.NO_HOUSEHOLD;
import static se.tvattid.booking.BookingException.Reason.ONE_PER_DAY;
import static se.tvattid.booking.BookingException.Reason.SLOT_TAKEN;
import static se.tvattid.booking.BookingException.Reason.TOO_FAR_AHEAD;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import se.tvattid.household.Household;
import se.tvattid.household.HouseholdRepository;
import se.tvattid.room.LaundryRoom;
import se.tvattid.room.LaundryRoomRepository;
import se.tvattid.security.CurrentUser;
import se.tvattid.user.AppUserRepository;

/**
 * Booking and cancelling, with the association's rules:
 * <ul>
 *   <li>a slot can be booked until it starts, at most {@code daysAhead} days ahead</li>
 *   <li>a household holds at most {@code maxUpcoming} upcoming slots, and one per day</li>
 *   <li>a slot belongs to one household; the database has the final say on that</li>
 *   <li>residents cancel their own household's slots, the board can cancel any</li>
 * </ul>
 */
@Service
public class BookingService {

    static final Comparator<BookingView> BY_TIME =
            Comparator.comparing(BookingView::date).thenComparing(BookingView::slot);

    private final BookingRepository bookings;
    private final LaundryRoomRepository rooms;
    private final HouseholdRepository households;
    private final AppUserRepository users;
    private final BookingProperties rules;
    private final Clock clock;

    public BookingService(BookingRepository bookings, LaundryRoomRepository rooms,
                          HouseholdRepository households, AppUserRepository users,
                          BookingProperties rules, Clock clock) {
        this.bookings = bookings;
        this.rooms = rooms;
        this.households = households;
        this.users = users;
        this.rules = rules;
        this.clock = clock;
    }

    @Transactional
    public BookingView book(CurrentUser user, Long roomId, LocalDate date, Slot slot) {
        if (user.householdId() == null) {
            throw new BookingException(NO_HOUSEHOLD, "Ditt konto hör inte till något hushåll, så du kan inte boka.");
        }
        // Locks the household's row: its bookings are made one at a time
        Household household = households.lockById(user.householdId())
                .orElseThrow(() -> new BookingException(NO_HOUSEHOLD, "Hushållet finns inte längre."));
        LaundryRoom room = findRoom(roomId);
        LocalDateTime now = LocalDateTime.now(clock);

        if (!slot.startOn(date).isAfter(now)) {
            throw new BookingException(ALREADY_STARTED, "Passet har redan börjat och går inte att boka.");
        }
        if (date.isAfter(now.toLocalDate().plusDays(rules.daysAhead()))) {
            throw new BookingException(TOO_FAR_AHEAD,
                    "Du kan boka högst %d dagar framåt.".formatted(rules.daysAhead()));
        }

        List<Booking> upcoming = upcomingFor(household.getId(), now);
        if (upcoming.stream().anyMatch(booking -> booking.getDate().equals(date))) {
            throw new BookingException(ONE_PER_DAY, "Ert hushåll har redan ett pass den dagen.");
        }
        if (upcoming.size() >= rules.maxUpcoming()) {
            throw new BookingException(LIMIT_REACHED,
                    "Ert hushåll har redan %d kommande pass. Avboka ett för att boka ett nytt."
                            .formatted(rules.maxUpcoming()));
        }
        if (bookings.existsByRoomIdAndDateAndSlot(roomId, date, slot)) {
            throw slotTaken();
        }

        Booking booking = Booking.forHousehold(room, date, slot, household,
                users.getReferenceById(user.id()), clock.instant());
        try {
            return BookingView.of(bookings.saveAndFlush(booking));
        } catch (DataIntegrityViolationException lostTheRace) {
            // Someone in another household took the slot a moment ago
            throw slotTaken();
        }
    }

    @Transactional
    public void cancel(CurrentUser user, Long bookingId) {
        Booking booking = bookings.findById(bookingId)
                .orElseThrow(() -> new BookingException(NOT_FOUND, "Bokningen finns inte, den kan redan vara avbokad."));

        if (!user.isAdmin() && !booking.belongsTo(user.householdId())) {
            throw new BookingException(NOT_YOURS, "Du kan bara avboka ert hushålls egna pass.");
        }
        if (!booking.isUpcoming(LocalDateTime.now(clock))) {
            throw new BookingException(ALREADY_STARTED, "Passet har redan börjat och kan inte avbokas.");
        }
        bookings.delete(booking);
    }

    /** The board closes a slot, for example for service. Only free slots can be closed. */
    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public BookingView block(CurrentUser boardMember, Long roomId, LocalDate date, Slot slot, String reason) {
        LaundryRoom room = findRoom(roomId);
        if (!slot.startOn(date).isAfter(LocalDateTime.now(clock))) {
            throw new BookingException(ALREADY_STARTED, "Passet har redan börjat.");
        }
        if (bookings.existsByRoomIdAndDateAndSlot(roomId, date, slot)) {
            throw new BookingException(SLOT_TAKEN, "Passet är redan bokat eller spärrat. Avboka det först.");
        }
        Booking block = Booking.block(room, date, slot, users.getReferenceById(boardMember.id()),
                reason.strip(), clock.instant());
        try {
            return BookingView.of(bookings.saveAndFlush(block));
        } catch (DataIntegrityViolationException lostTheRace) {
            throw new BookingException(SLOT_TAKEN, "Passet bokades precis av någon annan.");
        }
    }

    @Transactional(readOnly = true)
    public List<BookingView> upcomingFor(CurrentUser user) {
        if (user.householdId() == null) {
            return List.of();
        }
        return upcomingFor(user.householdId(), LocalDateTime.now(clock)).stream()
                .map(BookingView::of)
                .sorted(BY_TIME)
                .toList();
    }

    private List<Booking> upcomingFor(Long householdId, LocalDateTime now) {
        return bookings.findForHouseholdFrom(householdId, now.toLocalDate()).stream()
                .filter(booking -> booking.isUpcoming(now))
                .toList();
    }

    private LaundryRoom findRoom(Long roomId) {
        return rooms.findById(roomId)
                .orElseThrow(() -> new BookingException(NOT_FOUND, "Tvättstugan finns inte."));
    }

    private static BookingException slotTaken() {
        return new BookingException(SLOT_TAKEN, "Någon hann före, passet är redan bokat. Välj ett annat.");
    }
}
