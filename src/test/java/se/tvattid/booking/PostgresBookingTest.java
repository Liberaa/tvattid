package se.tvattid.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import se.tvattid.household.Household;
import se.tvattid.household.HouseholdRepository;
import se.tvattid.room.LaundryRoom;
import se.tvattid.room.LaundryRoomRepository;
import se.tvattid.security.CurrentUser;
import se.tvattid.user.AppUser;
import se.tvattid.user.AppUserRepository;
import se.tvattid.user.Role;

/**
 * The rules that only a real database can keep, on a real PostgreSQL: the
 * Flyway schema, the unique slot, and two households pressing "Boka" at the
 * same moment. Runs on an embedded PostgreSQL, so no Docker is needed.
 */
@SpringBootTest
class PostgresBookingTest {

    static final EmbeddedPostgres postgres = start();

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> postgres.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
    }

    @AfterAll
    static void stop() throws IOException {
        postgres.close();
    }

    @Autowired
    BookingService service;
    @Autowired
    BookingRepository bookings;
    @Autowired
    LaundryRoomRepository rooms;
    @Autowired
    HouseholdRepository households;
    @Autowired
    AppUserRepository users;
    @Autowired
    JdbcTemplate jdbc;

    final LocalDate soon = LocalDate.now(ZoneId.of("Europe/Stockholm")).plusDays(3);
    LaundryRoom roomA;
    LaundryRoom roomB;

    @BeforeEach
    void association() {
        roomA = rooms.save(new LaundryRoom("Tvättstuga A", "Källaren"));
        roomB = rooms.save(new LaundryRoom("Tvättstuga B", "Gården"));
    }

    @AfterEach
    void empty() {
        jdbc.execute("truncate booking, app_user, household, laundry_room restart identity cascade");
    }

    @Test
    void flywayBuiltTheSchemaHibernateExpects() {
        Integer migrations = jdbc.queryForObject(
                "select count(*) from flyway_schema_history where success", Integer.class);
        assertThat(migrations).isPositive();
    }

    @Test
    void theDatabaseRefusesTheSameSlotTwice() {
        Household first = households.save(new Household("1101"));
        Household second = households.save(new Household("1102"));
        bookings.saveAndFlush(Booking.forHousehold(roomA, soon, Slot.EVENING, first, null, Instant.now()));

        assertThatThrownBy(() -> bookings.saveAndFlush(
                Booking.forHousehold(roomA, soon, Slot.EVENING, second, null, Instant.now())))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void whenEveryoneWantsTheSameSlotExactlyOneHouseholdGetsIt() throws Exception {
        List<CurrentUser> neighbours = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            neighbours.add(resident("12" + i));
        }

        List<Outcome> outcomes = allAtOnce(neighbours.stream()
                .map(neighbour -> (Callable<Outcome>) () -> attempt(() -> service.book(neighbour, roomA.getId(), soon, Slot.EVENING)))
                .toList());

        assertThat(outcomes).filteredOn(Outcome::booked).hasSize(1);
        assertThat(outcomes).filteredOn(outcome -> !outcome.booked())
                .extracting(Outcome::reason)
                .containsOnly(BookingException.Reason.SLOT_TAKEN);
        assertThat(bookings.count()).isEqualTo(1);
    }

    @Test
    void aHouseholdCannotSlipPastTheLimitByBookingInParallel() throws Exception {
        CurrentUser anna = resident("1103");
        CurrentUser annasPartner = sameHousehold(anna);

        // Two people in one apartment, six different slots on six days, all at once
        List<Callable<Outcome>> attempts = new ArrayList<>();
        for (int day = 0; day < 6; day++) {
            CurrentUser who = day % 2 == 0 ? anna : annasPartner;
            LocalDate date = soon.plusDays(day);
            LaundryRoom room = day % 2 == 0 ? roomA : roomB;
            attempts.add(() -> attempt(() -> service.book(who, room.getId(), date, Slot.MORNING)));
        }

        List<Outcome> outcomes = allAtOnce(attempts);

        assertThat(outcomes).filteredOn(Outcome::booked).hasSize(2);
        assertThat(outcomes).filteredOn(outcome -> !outcome.booked())
                .extracting(Outcome::reason)
                .containsOnly(BookingException.Reason.LIMIT_REACHED);
        assertThat(service.upcomingFor(anna)).hasSize(2);
    }

    private CurrentUser resident(String apartment) {
        Household household = households.save(new Household(apartment));
        AppUser user = users.save(new AppUser(apartment + "@test", "{noop}x", "Boende " + apartment,
                Role.RESIDENT, household));
        return CurrentUser.from(user);
    }

    private CurrentUser sameHousehold(CurrentUser someone) {
        Household household = households.findById(someone.householdId()).orElseThrow();
        AppUser user = users.save(new AppUser("partner." + someone.getUsername(), "{noop}x", "Partner",
                Role.RESIDENT, household));
        return CurrentUser.from(user);
    }

    private static Outcome attempt(Runnable booking) {
        try {
            booking.run();
            return new Outcome(true, null);
        } catch (BookingException rejected) {
            return new Outcome(false, rejected.getReason());
        }
    }

    /** Runs every task at the same moment, as far as threads allow. */
    private static List<Outcome> allAtOnce(List<Callable<Outcome>> tasks) throws Exception {
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch go = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(tasks.size())) {
            List<Future<Outcome>> futures = new ArrayList<>();
            for (Callable<Outcome> task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return task.call();
                }));
            }
            ready.await();
            go.countDown();
            List<Outcome> outcomes = new ArrayList<>();
            for (Future<Outcome> future : futures) {
                outcomes.add(future.get());
            }
            return outcomes;
        }
    }

    record Outcome(boolean booked, BookingException.Reason reason) {
    }

    private static EmbeddedPostgres start() {
        try {
            return EmbeddedPostgres.builder().start();
        } catch (IOException e) {
            throw new IllegalStateException("Could not start the embedded PostgreSQL", e);
        }
    }
}
