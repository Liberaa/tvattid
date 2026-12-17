package se.tvattid.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static se.tvattid.TestData.TODAY;
import static se.tvattid.TestData.household;
import static se.tvattid.TestData.resident;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import se.tvattid.booking.BookingException;
import se.tvattid.booking.BookingException.Reason;
import se.tvattid.booking.BookingKind;
import se.tvattid.booking.BookingProperties;
import se.tvattid.booking.BookingService;
import se.tvattid.booking.BookingView;
import se.tvattid.booking.Slot;
import se.tvattid.security.CurrentUser;
import se.tvattid.security.SecurityConfig;

/** The HTTP side of the bookings API: status codes, problem details and who gets in. */
@WebMvcTest(BookingApi.class)
@Import(SecurityConfig.class)
class BookingApiTest {

    @TestConfiguration
    @EnableConfigurationProperties(BookingProperties.class)
    static class Rules {
    }

    @Autowired
    MockMvc mvc;

    @MockitoBean
    BookingService bookings;

    final CurrentUser anna = resident(1, household(7, "1103"));
    final LocalDate tomorrow = TODAY.plusDays(1);

    @Test
    void asksForCredentialsAsAProblemDetail() throws Exception {
        mvc.perform(get("/api/v1/bookings"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Basic realm=\"Tvattid\""))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401));
        verifyNoInteractions(bookings);
    }

    @Test
    void booksASlotAndSaysWhereItIs() throws Exception {
        when(bookings.book(any(), eq(1L), eq(tomorrow), eq(Slot.EVENING))).thenReturn(
                new BookingView(55L, 1L, "Tvättstuga A", tomorrow, Slot.EVENING, BookingKind.BOOKING, "1103", null));

        mvc.perform(post("/api/v1/bookings").with(user(anna))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(1, tomorrow, "EVENING")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/bookings/55"))
                .andExpect(jsonPath("$.id").value(55))
                .andExpect(jsonPath("$.roomName").value("Tvättstuga A"))
                .andExpect(jsonPath("$.time").value("16–19"));
    }

    @Test
    void aTakenSlotIsAConflict() throws Exception {
        when(bookings.book(any(), any(), any(), any()))
                .thenThrow(new BookingException(Reason.SLOT_TAKEN, "Någon hann före."));

        mvc.perform(post("/api/v1/bookings").with(user(anna))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(1, tomorrow, "EVENING")))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.reason").value("SLOT_TAKEN"))
                .andExpect(jsonPath("$.detail").value("Någon hann före."));
    }

    @Test
    void aBrokenRuleIsUnprocessable() throws Exception {
        when(bookings.book(any(), any(), any(), any()))
                .thenThrow(new BookingException(Reason.LIMIT_REACHED, "Ert hushåll har redan 2 kommande pass."));

        mvc.perform(post("/api/v1/bookings").with(user(anna))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(1, tomorrow, "EVENING")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.reason").value("LIMIT_REACHED"));
    }

    @Test
    void anIncompleteRequestIsABadRequest() throws Exception {
        mvc.perform(post("/api/v1/bookings").with(user(anna))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roomId\": 1, \"date\": \"" + tomorrow + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        verifyNoInteractions(bookings);
    }

    @Test
    void anUnknownSlotIsABadRequest() throws Exception {
        mvc.perform(post("/api/v1/bookings").with(user(anna))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(1, tomorrow, "MIDNIGHT")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(bookings);
    }

    @Test
    void cancelsWithNoContent() throws Exception {
        mvc.perform(delete("/api/v1/bookings/55").with(user(anna)))
                .andExpect(status().isNoContent());

        verify(bookings).cancel(anna, 55L);
    }

    @Test
    void cancellingSomeoneElsesSlotIsForbidden() throws Exception {
        doThrow(new BookingException(Reason.NOT_YOURS, "Du kan bara avboka ert hushålls egna pass."))
                .when(bookings).cancel(any(), eq(55L));

        mvc.perform(delete("/api/v1/bookings/55").with(user(anna)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.reason").value("NOT_YOURS"));
    }

    private static String request(long roomId, LocalDate date, String slot) {
        return """
                {"roomId": %d, "date": "%s", "slot": "%s"}""".formatted(roomId, date, slot);
    }
}
