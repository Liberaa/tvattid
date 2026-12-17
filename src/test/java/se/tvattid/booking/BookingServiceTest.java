package se.tvattid.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static se.tvattid.TestData.CLOCK;
import static se.tvattid.TestData.RULES;
import static se.tvattid.TestData.TODAY;
import static se.tvattid.TestData.board;
import static se.tvattid.TestData.household;
import static se.tvattid.TestData.resident;
import static se.tvattid.TestData.room;
import static se.tvattid.TestData.withId;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;

import se.tvattid.household.Household;
import se.tvattid.household.HouseholdRepository;
import se.tvattid.room.LaundryRoom;
import se.tvattid.room.LaundryRoomRepository;
import se.tvattid.security.CurrentUser;
import se.tvattid.user.AppUser;
import se.tvattid.user.AppUserRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BookingServiceTest {

    @Mock
    BookingRepository bookings;
    @Mock
    LaundryRoomRepository rooms;
    @Mock
    HouseholdRepository households;
    @Mock
    AppUserRepository users;

    BookingService service;

    final Household home = household(7, "1103");
    final Household neighbours = household(8, "1204");
    final LaundryRoom roomA = room(1, "Tvättstuga A");
    final CurrentUser anna = resident(1, home);

    @BeforeEach
    void setUp() {
        service = new BookingService(bookings, rooms, households, users, RULES, CLOCK);
        when(households.lockById(7L)).thenReturn(Optional.of(home));
        when(rooms.findById(1L)).thenReturn(Optional.of(roomA));
        when(users.getReferenceById(any())).thenReturn(mock(AppUser.class));
        when(bookings.findForHouseholdFrom(any(), any())).thenReturn(List.of());
        when(bookings.saveAndFlush(any())).thenAnswer(call -> withId(call.getArgument(0), 99));
    }

    @Nested
    @DisplayName("Booking a slot")
    class Book {

        @Test
        void booksAFreeSlotForTheHousehold() {
            BookingView booked = service.book(anna, 1L, TODAY.plusDays(1), Slot.EVENING);

            ArgumentCaptor<Booking> saved = ArgumentCaptor.forClass(Booking.class);
            verify(bookings).saveAndFlush(saved.capture());
            assertThat(saved.getValue().getHousehold()).isSameAs(home);
            assertThat(booked.id()).isEqualTo(99);
            assertThat(booked.roomName()).isEqualTo("Tvättstuga A");
            assertThat(booked.date()).isEqualTo(TODAY.plusDays(1));
        }

        @Test
        void allowsALaterSlotToday() {
            assertThat(service.book(anna, 1L, TODAY, Slot.LATE_MORNING).slot()).isEqualTo(Slot.LATE_MORNING);
        }

        @Test
        void refusesASlotThatHasStarted() {
            // It is 08:30, the 07–10 slot is under way
            assertRejected(() -> service.book(anna, 1L, TODAY, Slot.MORNING), BookingException.Reason.ALREADY_STARTED);
        }

        @Test
        void opensFourteenDaysAheadButNotFifteen() {
            assertThat(service.book(anna, 1L, TODAY.plusDays(14), Slot.NIGHT)).isNotNull();
            assertRejected(() -> service.book(anna, 1L, TODAY.plusDays(15), Slot.NIGHT),
                    BookingException.Reason.TOO_FAR_AHEAD);
        }

        @Test
        void allowsOneSlotPerDay() {
            hasBookings(booking(TODAY.plusDays(2), Slot.MORNING));

            assertRejected(() -> service.book(anna, 1L, TODAY.plusDays(2), Slot.EVENING),
                    BookingException.Reason.ONE_PER_DAY);
        }

        @Test
        void stopsAtTwoUpcomingSlots() {
            hasBookings(booking(TODAY.plusDays(1), Slot.EVENING), booking(TODAY.plusDays(2), Slot.EVENING));

            assertRejected(() -> service.book(anna, 1L, TODAY.plusDays(5), Slot.EVENING),
                    BookingException.Reason.LIMIT_REACHED);
        }

        @Test
        void aSlotThatHasStartedNoLongerCountsTowardsTheLimit() {
            hasBookings(booking(TODAY, Slot.MORNING), booking(TODAY.plusDays(2), Slot.EVENING));

            assertThat(service.book(anna, 1L, TODAY.plusDays(5), Slot.EVENING)).isNotNull();
        }

        @Test
        void refusesASlotSomeoneElseHas() {
            when(bookings.existsByRoomIdAndDateAndSlot(1L, TODAY.plusDays(1), Slot.EVENING)).thenReturn(true);

            assertRejected(() -> service.book(anna, 1L, TODAY.plusDays(1), Slot.EVENING),
                    BookingException.Reason.SLOT_TAKEN);
            verify(bookings, never()).saveAndFlush(any());
        }

        @Test
        void turnsALostRaceIntoSlotTaken() {
            // Both households passed the check; the database lets only one of them in
            doThrow(new DataIntegrityViolationException("uq_booking_slot")).when(bookings).saveAndFlush(any());

            assertRejected(() -> service.book(anna, 1L, TODAY.plusDays(1), Slot.EVENING),
                    BookingException.Reason.SLOT_TAKEN);
        }

        @Test
        void needsAHousehold() {
            assertRejected(() -> service.book(board(5), 1L, TODAY.plusDays(1), Slot.EVENING),
                    BookingException.Reason.NO_HOUSEHOLD);
        }

        @Test
        void needsARoomThatExists() {
            assertRejected(() -> service.book(anna, 404L, TODAY.plusDays(1), Slot.EVENING),
                    BookingException.Reason.NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("Cancelling")
    class Cancel {

        @Test
        void cancelsTheHouseholdsOwnSlot() {
            Booking own = booking(TODAY.plusDays(1), Slot.EVENING);
            when(bookings.findById(99L)).thenReturn(Optional.of(own));

            service.cancel(anna, 99L);

            verify(bookings).delete(own);
        }

        @Test
        void refusesAnotherHouseholdsSlot() {
            Booking theirs = withId(Booking.forHousehold(roomA, TODAY.plusDays(1), Slot.EVENING, neighbours, null,
                    Instant.EPOCH), 99);
            when(bookings.findById(99L)).thenReturn(Optional.of(theirs));

            assertRejected(() -> service.cancel(anna, 99L), BookingException.Reason.NOT_YOURS);
            verify(bookings, never()).delete(any());
        }

        @Test
        void theBoardCanCancelAnySlot() {
            Booking theirs = Booking.forHousehold(roomA, TODAY.plusDays(1), Slot.EVENING, neighbours, null, Instant.EPOCH);
            when(bookings.findById(99L)).thenReturn(Optional.of(theirs));

            service.cancel(board(5), 99L);

            verify(bookings).delete(theirs);
        }

        @Test
        void cannotCancelOnceTheSlotHasStarted() {
            when(bookings.findById(99L)).thenReturn(Optional.of(booking(TODAY, Slot.MORNING)));

            assertRejected(() -> service.cancel(anna, 99L), BookingException.Reason.ALREADY_STARTED);
        }

        @Test
        void saysSoWhenTheBookingIsGone() {
            assertRejected(() -> service.cancel(anna, 12345L), BookingException.Reason.NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("The board blocking a slot")
    class Block {

        @Test
        void blocksAFreeSlotWithAReason() {
            BookingView blocked = service.block(board(5), 1L, TODAY.plusDays(3), Slot.MORNING, "  Service  ");

            assertThat(blocked.kind()).isEqualTo(BookingKind.BLOCKED);
            assertThat(blocked.note()).isEqualTo("Service");
            assertThat(blocked.apartment()).isNull();
        }

        @Test
        void cannotBlockABookedSlot() {
            when(bookings.existsByRoomIdAndDateAndSlot(1L, TODAY.plusDays(3), Slot.MORNING)).thenReturn(true);

            assertRejected(() -> service.block(board(5), 1L, TODAY.plusDays(3), Slot.MORNING, "Service"),
                    BookingException.Reason.SLOT_TAKEN);
        }
    }

    @Test
    void listsOnlyUpcomingSlotsInOrder() {
        hasBookings(booking(TODAY.plusDays(3), Slot.MORNING), booking(TODAY, Slot.MORNING),
                booking(TODAY.plusDays(1), Slot.NIGHT));

        assertThat(service.upcomingFor(anna))
                .extracting(BookingView::date)
                .containsExactly(TODAY.plusDays(1), TODAY.plusDays(3));
    }

    private Booking booking(LocalDate date, Slot slot) {
        return withId(Booking.forHousehold(roomA, date, slot, home, null, Instant.EPOCH), 99);
    }

    private void hasBookings(Booking... existing) {
        when(bookings.findForHouseholdFrom(7L, TODAY)).thenReturn(List.of(existing));
    }

    private static void assertRejected(Runnable action, BookingException.Reason reason) {
        assertThatThrownBy(action::run)
                .isInstanceOf(BookingException.class)
                .extracting(error -> ((BookingException) error).getReason())
                .isEqualTo(reason);
    }
}
