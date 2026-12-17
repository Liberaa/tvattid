package se.tvattid;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.test.util.ReflectionTestUtils;

import se.tvattid.booking.BookingProperties;
import se.tvattid.household.Household;
import se.tvattid.room.LaundryRoom;
import se.tvattid.security.CurrentUser;
import se.tvattid.user.Role;

/** Shared test fixtures: a stopped clock and a small association. */
public final class TestData {

    public static final ZoneId ZONE = ZoneId.of("Europe/Stockholm");
    /** Wednesday 10 March 2027, 08:30: the morning slot has started, the rest of the day is open. */
    public static final LocalDateTime NOW = LocalDateTime.of(2027, 3, 10, 8, 30);
    public static final LocalDate TODAY = NOW.toLocalDate();
    public static final Clock CLOCK = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
    public static final BookingProperties RULES = new BookingProperties(14, 2, ZONE);

    private TestData() {
    }

    public static Household household(long id, String apartment) {
        return withId(new Household(apartment), id);
    }

    public static LaundryRoom room(long id, String name) {
        return withId(new LaundryRoom(name, "Källaren"), id);
    }

    public static CurrentUser resident(long id, Household household) {
        return new CurrentUser(id, "boende" + id + "@test", null, "Boende " + id, Role.RESIDENT,
                household.getId(), household.getApartment());
    }

    public static CurrentUser board(long id) {
        return new CurrentUser(id, "styrelsen" + id + "@test", null, "Styrelsen " + id, Role.ADMIN, null, null);
    }

    public static <T> T withId(T entity, long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }
}
