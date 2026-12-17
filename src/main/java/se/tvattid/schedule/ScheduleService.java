package se.tvattid.schedule;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import se.tvattid.booking.Booking;
import se.tvattid.booking.BookingException;
import se.tvattid.booking.BookingProperties;
import se.tvattid.booking.BookingRepository;
import se.tvattid.booking.Slot;
import se.tvattid.room.LaundryRoom;
import se.tvattid.room.LaundryRoomRepository;
import se.tvattid.security.CurrentUser;

/** Builds the week view: every slot of every day, as the viewer is allowed to see it. */
@Service
public class ScheduleService {

    private final BookingRepository bookings;
    private final LaundryRoomRepository rooms;
    private final BookingProperties rules;
    private final Clock clock;

    public ScheduleService(BookingRepository bookings, LaundryRoomRepository rooms,
                           BookingProperties rules, Clock clock) {
        this.bookings = bookings;
        this.rooms = rooms;
        this.rules = rules;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<WeekSchedule.Room> rooms() {
        return rooms.findAllByOrderByIdAsc().stream().map(ScheduleService::toRoom).toList();
    }

    @Transactional(readOnly = true)
    public WeekSchedule week(CurrentUser viewer, Long roomId, LocalDate anyDayInWeek) {
        List<WeekSchedule.Room> allRooms = rooms();
        if (allRooms.isEmpty()) {
            throw new BookingException(BookingException.Reason.NOT_FOUND, "Föreningen har inga tvättstugor än.");
        }
        WeekSchedule.Room room = roomId == null ? allRooms.getFirst() : allRooms.stream()
                .filter(candidate -> candidate.id().equals(roomId))
                .findFirst()
                .orElseThrow(() -> new BookingException(BookingException.Reason.NOT_FOUND, "Tvättstugan finns inte."));

        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        LocalDate lastBookableDay = today.plusDays(rules.daysAhead());
        LocalDate monday = (anyDayInWeek == null ? today : anyDayInWeek).with(DayOfWeek.MONDAY);
        LocalDate sunday = monday.plusDays(6);

        Map<String, Booking> taken = bookings.findInRoom(room.id(), monday, sunday).stream()
                .collect(Collectors.toMap(booking -> key(booking.getDate(), booking.getSlot()), Function.identity()));

        List<WeekSchedule.Day> days = new ArrayList<>();
        for (LocalDate date = monday; !date.isAfter(sunday); date = date.plusDays(1)) {
            List<WeekSchedule.Cell> cells = new ArrayList<>();
            for (Slot slot : Slot.values()) {
                cells.add(cell(viewer, date, slot, taken.get(key(date, slot)), now, lastBookableDay));
            }
            days.add(new WeekSchedule.Day(date, date.equals(today), cells));
        }

        LocalDate currentMonday = today.with(DayOfWeek.MONDAY);
        LocalDate previous = monday.isAfter(currentMonday) ? monday.minusWeeks(1) : null;
        LocalDate next = monday.plusWeeks(1).isAfter(lastBookableDay) ? null : monday.plusWeeks(1);

        return new WeekSchedule(room, allRooms, monday.get(WeekFields.ISO.weekOfWeekBasedYear()),
                days, Arrays.asList(Slot.values()), previous, next);
    }

    static WeekSchedule.Cell cell(CurrentUser viewer, LocalDate date, Slot slot, Booking booking,
                                  LocalDateTime now, LocalDate lastBookableDay) {
        boolean started = !slot.startOn(date).isAfter(now);
        Long actionable = booking != null && viewer.isAdmin() ? booking.getId() : null;

        if (booking == null) {
            if (started) {
                return new WeekSchedule.Cell(date, slot, SlotState.PASSED, null, null);
            }
            SlotState state = date.isAfter(lastBookableDay) ? SlotState.NOT_OPEN : SlotState.FREE;
            return new WeekSchedule.Cell(date, slot, state, null, null);
        }
        if (booking.isBlocked()) {
            return new WeekSchedule.Cell(date, slot, started ? SlotState.PASSED : SlotState.BLOCKED,
                    started ? null : actionable, booking.getNote());
        }
        if (booking.belongsTo(viewer.householdId())) {
            return new WeekSchedule.Cell(date, slot, started ? SlotState.PASSED : SlotState.MINE,
                    started ? null : booking.getId(), "Ert pass");
        }
        // Residents only see that it is taken; the board sees by whom
        String who = viewer.isAdmin() ? "Lgh " + booking.getHousehold().getApartment() : null;
        return new WeekSchedule.Cell(date, slot, started ? SlotState.PASSED : SlotState.TAKEN,
                started ? null : actionable, who);
    }

    private static String key(LocalDate date, Slot slot) {
        return date + "/" + slot;
    }

    private static WeekSchedule.Room toRoom(LaundryRoom room) {
        return new WeekSchedule.Room(room.getId(), room.getName(), room.getDescription());
    }
}
