package se.tvattid.schedule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static se.tvattid.TestData.CLOCK;
import static se.tvattid.TestData.NOW;
import static se.tvattid.TestData.RULES;
import static se.tvattid.TestData.TODAY;
import static se.tvattid.TestData.board;
import static se.tvattid.TestData.household;
import static se.tvattid.TestData.resident;
import static se.tvattid.TestData.room;
import static se.tvattid.TestData.withId;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import se.tvattid.booking.Booking;
import se.tvattid.booking.BookingRepository;
import se.tvattid.booking.Slot;
import se.tvattid.household.Household;
import se.tvattid.room.LaundryRoom;
import se.tvattid.room.LaundryRoomRepository;
import se.tvattid.security.CurrentUser;

class ScheduleServiceTest {

    final Household home = household(7, "1103");
    final Household neighbours = household(8, "1204");
    final LaundryRoom roomA = room(1, "Tvättstuga A");
    final CurrentUser anna = resident(1, home);
    final LocalDate lastBookable = TODAY.plusDays(14);

    @Test
    void aFreeSlotLaterIsBookable() {
        assertThat(cell(anna, TODAY.plusDays(1), Slot.EVENING, null).state()).isEqualTo(SlotState.FREE);
    }

    @Test
    void aSlotThatHasStartedIsPassed() {
        assertThat(cell(anna, TODAY, Slot.MORNING, null).state()).isEqualTo(SlotState.PASSED);
    }

    @Test
    void slotsBeyondTheBookingWindowAreNotOpenYet() {
        assertThat(cell(anna, TODAY.plusDays(15), Slot.EVENING, null).state()).isEqualTo(SlotState.NOT_OPEN);
    }

    @Test
    void theHouseholdsOwnSlotCanBeCancelled() {
        Booking own = booking(home, TODAY.plusDays(1), Slot.EVENING);

        WeekSchedule.Cell cell = cell(anna, TODAY.plusDays(1), Slot.EVENING, own);

        assertThat(cell.state()).isEqualTo(SlotState.MINE);
        assertThat(cell.bookingId()).isEqualTo(42L);
    }

    @Test
    void residentsDoNotSeeWhoBookedTheirNeighboursSlot() {
        WeekSchedule.Cell cell = cell(anna, TODAY.plusDays(1), Slot.EVENING, booking(neighbours, TODAY.plusDays(1), Slot.EVENING));

        assertThat(cell.state()).isEqualTo(SlotState.TAKEN);
        assertThat(cell.detail()).isNull();
        assertThat(cell.bookingId()).isNull();
    }

    @Test
    void theBoardSeesTheApartmentAndCanCancel() {
        WeekSchedule.Cell cell = cell(board(5), TODAY.plusDays(1), Slot.EVENING, booking(neighbours, TODAY.plusDays(1), Slot.EVENING));

        assertThat(cell.detail()).isEqualTo("Lgh 1204");
        assertThat(cell.bookingId()).isEqualTo(42L);
    }

    @Test
    void aBlockedSlotShowsWhy() {
        Booking block = withId(Booking.block(roomA, TODAY.plusDays(2), Slot.MORNING, null, "Service", Instant.EPOCH), 42);

        WeekSchedule.Cell cell = cell(anna, TODAY.plusDays(2), Slot.MORNING, block);

        assertThat(cell.state()).isEqualTo(SlotState.BLOCKED);
        assertThat(cell.detail()).isEqualTo("Service");
    }

    @Test
    void buildsTheWholeWeekAndOnlyLetsYouGoForwardWhileBookingIsOpen() {
        BookingRepository bookings = mock(BookingRepository.class);
        LaundryRoomRepository rooms = mock(LaundryRoomRepository.class);
        when(rooms.findAllByOrderByIdAsc()).thenReturn(List.of(roomA));
        when(bookings.findInRoom(any(), any(), any())).thenReturn(List.of(booking(home, TODAY.plusDays(1), Slot.EVENING)));
        ScheduleService service = new ScheduleService(bookings, rooms, RULES, CLOCK);

        WeekSchedule week = service.week(anna, null, null);

        assertThat(week.days()).hasSize(7);
        assertThat(week.days().getFirst().date().getDayOfWeek()).isEqualTo(DayOfWeek.MONDAY);
        assertThat(week.days()).allSatisfy(day -> assertThat(day.cells()).hasSize(Slot.values().length));
        assertThat(week.weekNumber()).isEqualTo(10);
        assertThat(week.previousWeek()).as("this week has already begun").isNull();
        assertThat(week.nextWeek()).isEqualTo(TODAY.with(DayOfWeek.MONDAY).plusWeeks(1));
        assertThat(week.days()).filteredOn(WeekSchedule.Day::today).singleElement()
                .extracting(WeekSchedule.Day::date).isEqualTo(TODAY);

        WeekSchedule farAhead = service.week(anna, null, TODAY.plusWeeks(2));
        assertThat(farAhead.nextWeek()).as("bookings are not open that far").isNull();
        assertThat(farAhead.previousWeek()).isNotNull();
    }

    private WeekSchedule.Cell cell(CurrentUser viewer, LocalDate date, Slot slot, Booking booking) {
        return ScheduleService.cell(viewer, date, slot, booking, NOW, lastBookable);
    }

    private Booking booking(Household household, LocalDate date, Slot slot) {
        return withId(Booking.forHousehold(roomA, date, slot, household, null, Instant.EPOCH), 42);
    }
}
