package se.tvattid.demo;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Sort;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import se.tvattid.booking.Booking;
import se.tvattid.booking.BookingRepository;
import se.tvattid.booking.Slot;
import se.tvattid.household.Household;
import se.tvattid.household.HouseholdRepository;
import se.tvattid.room.LaundryRoom;
import se.tvattid.room.LaundryRoomRepository;
import se.tvattid.user.AppUser;
import se.tvattid.user.AppUserRepository;
import se.tvattid.user.Role;

/**
 * Fills the public demo with a housing association, BRF Lönnen: two laundry
 * rooms, twelve apartments, two accounts and a schedule that looks lived in.
 * The bookings are put back the way they were every six hours, so whatever
 * visitors book or cancel disappears again.
 */
@Component
@Profile("demo")
class DemoData {

    private static final Logger log = LoggerFactory.getLogger(DemoData.class);

    static final List<String> APARTMENTS = List.of(
            "1001", "1002", "1101", "1102", "1103", "1201", "1202", "1203", "1301", "1302", "1401", "1402");

    private final LaundryRoomRepository rooms;
    private final HouseholdRepository households;
    private final AppUserRepository users;
    private final BookingRepository bookings;
    private final PasswordEncoder passwords;
    private final TransactionTemplate transaction;
    private final Clock clock;

    DemoData(LaundryRoomRepository rooms, HouseholdRepository households, AppUserRepository users,
             BookingRepository bookings, PasswordEncoder passwords, TransactionTemplate transaction, Clock clock) {
        this.rooms = rooms;
        this.households = households;
        this.users = users;
        this.bookings = bookings;
        this.passwords = passwords;
        this.transaction = transaction;
        this.clock = clock;
    }

    @EventListener(ApplicationReadyEvent.class)
    void onStart() {
        reset();
    }

    @Scheduled(cron = "${tvattid.demo.reset-cron:0 0 */6 * * *}", zone = "${tvattid.booking.time-zone:Europe/Stockholm}")
    void onSchedule() {
        reset();
    }

    void reset() {
        transaction.executeWithoutResult(status -> {
            if (rooms.count() == 0) {
                createAssociation();
            }
            bookings.deleteAllInBatch();
            createBookings();
        });
        log.info("Demo data reset: {} bookings", bookings.count());
    }

    private void createAssociation() {
        rooms.save(new LaundryRoom("Tvättstuga A",
                "Källaren i hus A. Två tvättmaskiner, torktumlare och torkskåp."));
        rooms.save(new LaundryRoom("Tvättstuga B",
                "Bottenvåningen i hus B. En tvättmaskin, mangel och torkrum."));

        Map<String, Household> byApartment = new HashMap<>();
        for (String apartment : APARTMENTS) {
            byApartment.put(apartment, households.save(new Household(apartment)));
        }
        String hash = passwords.encode(DemoAccounts.PASSWORD);
        for (DemoAccounts.Account account : DemoAccounts.ALL) {
            users.save(new AppUser(account.email(), hash, account.name(),
                    account.board() ? Role.ADMIN : Role.RESIDENT, byApartment.get(account.apartment())));
        }
    }

    /**
     * Other households' bookings over the next two weeks, the same pattern every
     * time. Anna (the resident account) has one slot already, so she can book
     * one more and then meets the limit of two.
     */
    private void createBookings() {
        List<LaundryRoom> allRooms = rooms.findAllByOrderByIdAsc();
        LaundryRoom roomA = allRooms.get(0);
        LaundryRoom roomB = allRooms.get(1);
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        Set<String> used = new HashSet<>();

        // The board has closed two slots for service of the tumble dryer
        for (Slot slot : List.of(Slot.MORNING, Slot.LATE_MORNING)) {
            add(used, Booking.block(roomB, today.plusDays(3), slot, null, "Service av torktumlaren", clock.instant()));
        }

        List<Household> all = households.findAll(Sort.by("id"));
        Household anna = all.stream()
                .filter(household -> household.getApartment().equals(DemoAccounts.RESIDENT.apartment()))
                .findFirst()
                .orElseThrow();
        add(used, Booking.forHousehold(roomA, today.plusDays(2), Slot.EVENING, anna, null, clock.instant()));

        Random random = new Random(1103);
        for (Household household : all) {
            if (household.getId().equals(anna.getId())) {
                continue;
            }
            int wanted = 1 + random.nextInt(2);
            Set<LocalDate> days = new HashSet<>();
            for (int attempt = 0; attempt < 20 && days.size() < wanted; attempt++) {
                LocalDate date = today.plusDays(random.nextInt(10));
                // Most people do laundry in the evening
                Slot slot = random.nextInt(3) == 0
                        ? Slot.values()[random.nextInt(3)]
                        : Slot.values()[3 + random.nextInt(2)];
                LaundryRoom room = random.nextBoolean() ? roomA : roomB;
                if (days.contains(date) || !slot.startOn(date).isAfter(now)) {
                    continue;
                }
                if (add(used, Booking.forHousehold(room, date, slot, household, null, clock.instant()))) {
                    days.add(date);
                }
            }
        }
    }

    private boolean add(Set<String> used, Booking booking) {
        String key = booking.getRoom().getId() + "/" + booking.getDate() + "/" + booking.getSlot();
        if (!used.add(key)) {
            return false;
        }
        bookings.save(booking);
        return true;
    }
}
