package se.tvattid.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import se.tvattid.booking.BookingService;
import se.tvattid.booking.BookingView;
import se.tvattid.schedule.ScheduleService;
import se.tvattid.schedule.SlotState;
import se.tvattid.schedule.WeekSchedule;
import se.tvattid.security.CurrentUser;

/** The public demo as a visitor meets it: the whole app on the in-memory database. */
@SpringBootTest(properties = "tvattid.embed.frame-ancestors=https://portfolio.example, http://evil.example")
@ActiveProfiles("demo")
@AutoConfigureMockMvc
class DemoSiteTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    DemoData demoData;
    @Autowired
    UserDetailsService accounts;
    @Autowired
    ScheduleService schedule;
    @Autowired
    BookingService bookings;

    @BeforeEach
    void freshDemo() {
        demoData.reset();
    }

    @Test
    void sendsVisitorsToTheLogin() throws Exception {
        mvc.perform(get("/boka"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", containsString("/login")));
    }

    @Test
    void offersTheDemoAccountsOnTheLoginPage() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Anna Lindqvist")))
                .andExpect(content().string(containsString("Karin Berg")));
    }

    @Test
    void logsInWithTheDemoPassword() throws Exception {
        mvc.perform(formLogin("/login").user(DemoAccounts.RESIDENT.email()).password(DemoAccounts.PASSWORD))
                .andExpect(redirectedUrl("/boka"))
                .andExpect(authenticated().withUsername(DemoAccounts.RESIDENT.email()));

        mvc.perform(formLogin("/login").user(DemoAccounts.RESIDENT.email()).password("fel"))
                .andExpect(redirectedUrl("/login?fel"))
                .andExpect(unauthenticated());
    }

    @Test
    void aResidentBooksAndCancelsASlot() throws Exception {
        CurrentUser anna = account(DemoAccounts.RESIDENT);
        WeekSchedule.Cell free = firstFreeSlot(anna);
        Long roomId = schedule.rooms().getFirst().id();

        // A form without the CSRF token is turned away
        mvc.perform(post("/boka").with(user(anna))
                        .param("rum", roomId.toString())
                        .param("datum", free.date().toString())
                        .param("pass", free.slot().name()))
                .andExpect(status().isForbidden());

        mvc.perform(post("/boka").with(user(anna)).with(csrf())
                        .param("rum", roomId.toString())
                        .param("datum", free.date().toString())
                        .param("pass", free.slot().name()))
                .andExpect(redirectedUrl("/boka?rum=" + roomId + "&vecka=" + free.date()))
                .andExpect(flash().attribute("success", containsString("Bokat:")));

        BookingView booked = bookings.upcomingFor(anna).stream()
                .filter(booking -> booking.date().equals(free.date()))
                .findFirst()
                .orElseThrow();

        mvc.perform(post("/bokningar/" + booked.id() + "/avboka").with(user(anna)).with(csrf())
                        .param("tillbaka", "https://evil.example/"))
                .andExpect(redirectedUrl("/mina"))
                .andExpect(flash().attribute("success", containsString("avbokat")));

        assertThat(bookings.upcomingFor(anna)).extracting(BookingView::id).doesNotContain(booked.id());
    }

    @Test
    void onlyTheBoardGetsIntoTheBoardPage() throws Exception {
        mvc.perform(get("/styrelsen").with(user(account(DemoAccounts.RESIDENT))))
                .andExpect(status().isForbidden());

        mvc.perform(get("/styrelsen").with(user(account(DemoAccounts.BOARD))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Spärra ett pass")));
    }

    @Test
    void mayOnlyBeFramedByTheSitesItWasToldAbout() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(header().string("Content-Security-Policy",
                        containsString("frame-ancestors 'self' https://portfolio.example")))
                .andExpect(header().string("Content-Security-Policy", not(containsString("evil.example"))))
                .andExpect(header().doesNotExist("X-Frame-Options"));
    }

    @Test
    void theApiTakesBasicAuthAndNoSession() throws Exception {
        mvc.perform(get("/api/v1/rooms").with(httpBasic(DemoAccounts.RESIDENT.email(), DemoAccounts.PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andExpect(jsonPath("$[0].name").value("Tvättstuga A"));

        mvc.perform(get("/api/v1/rooms").with(httpBasic(DemoAccounts.RESIDENT.email(), "fel")))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Content-Type", containsString(MediaType.APPLICATION_PROBLEM_JSON_VALUE)));
    }

    @Test
    void theHealthCheckAndApiDocsArePublic() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/bookings']").exists());
    }

    private CurrentUser account(DemoAccounts.Account account) {
        return (CurrentUser) accounts.loadUserByUsername(account.email());
    }

    /** A free slot on a day the household has nothing booked, this week or next. */
    private WeekSchedule.Cell firstFreeSlot(CurrentUser viewer) {
        Set<LocalDate> busy = bookings.upcomingFor(viewer).stream()
                .map(BookingView::date)
                .collect(Collectors.toSet());
        WeekSchedule thisWeek = schedule.week(viewer, null, null);
        List<WeekSchedule> weeks = thisWeek.nextWeek() == null ? List.of(thisWeek)
                : List.of(thisWeek, schedule.week(viewer, null, thisWeek.nextWeek()));
        return weeks.stream()
                .flatMap(week -> week.days().stream())
                .flatMap(day -> day.cells().stream())
                .filter(cell -> cell.state() == SlotState.FREE && !busy.contains(cell.date()))
                .findFirst()
                .orElseThrow();
    }
}
