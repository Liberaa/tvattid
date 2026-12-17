package se.tvattid.api;

import java.net.URI;
import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import se.tvattid.api.ApiModels.BookingRequest;
import se.tvattid.api.ApiModels.BookingResponse;
import se.tvattid.booking.BookingService;
import se.tvattid.booking.BookingView;
import se.tvattid.security.CurrentUser;

@RestController
@RequestMapping("/api/v1/bookings")
@Tag(name = "Bokningar")
class BookingApi {

    private final BookingService bookings;

    BookingApi(BookingService bookings) {
        this.bookings = bookings;
    }

    @GetMapping
    @Operation(summary = "Ditt hushålls kommande pass")
    List<BookingResponse> mine(@AuthenticationPrincipal CurrentUser me) {
        return bookings.upcomingFor(me).stream().map(BookingResponse::of).toList();
    }

    @PostMapping
    @Operation(summary = "Boka ett pass")
    @ApiResponse(responseCode = "201", description = "Bokat")
    @ApiResponse(responseCode = "409", description = "Passet är redan bokat")
    @ApiResponse(responseCode = "422", description = "Reglerna tillåter inte bokningen, se detail")
    ResponseEntity<BookingResponse> book(@AuthenticationPrincipal CurrentUser me,
                                         @Valid @RequestBody BookingRequest request) {
        BookingView booked = bookings.book(me, request.roomId(), request.date(), request.slot());
        return ResponseEntity.created(URI.create("/api/v1/bookings/" + booked.id()))
                .body(BookingResponse.of(booked));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Avboka ett pass")
    void cancel(@AuthenticationPrincipal CurrentUser me, @PathVariable Long id) {
        bookings.cancel(me, id);
    }
}
