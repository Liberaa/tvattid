package se.tvattid.api;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import se.tvattid.booking.BookingView;
import se.tvattid.booking.Slot;
import se.tvattid.schedule.SlotState;
import se.tvattid.schedule.WeekSchedule;

/** What the API sends and receives. Kept apart from the entities, so the database can change freely. */
final class ApiModels {

    private ApiModels() {
    }

    record RoomResponse(Long id, String name, String description) {

        static RoomResponse of(WeekSchedule.Room room) {
            return new RoomResponse(room.id(), room.name(), room.description());
        }
    }

    @Schema(description = "One slot, as the logged-in user sees it")
    record SlotResponse(
            LocalDate date,
            Slot slot,
            @Schema(example = "07–10") String time,
            SlotState state,
            @Schema(description = "Set when you may cancel it") Long bookingId) {
    }

    record WeekResponse(RoomResponse room, int week, LocalDate previousWeek, LocalDate nextWeek,
                        List<SlotResponse> slots) {

        static WeekResponse of(WeekSchedule schedule) {
            List<SlotResponse> slots = schedule.days().stream()
                    .flatMap(day -> day.cells().stream())
                    .map(cell -> new SlotResponse(cell.date(), cell.slot(), cell.slot().label(),
                            cell.state(), cell.bookingId()))
                    .toList();
            return new WeekResponse(RoomResponse.of(schedule.room()), schedule.weekNumber(),
                    schedule.previousWeek(), schedule.nextWeek(), slots);
        }
    }

    record BookingResponse(Long id, Long roomId, String roomName, LocalDate date, Slot slot,
                           @Schema(example = "16–19") String time) {

        static BookingResponse of(BookingView booking) {
            return new BookingResponse(booking.id(), booking.roomId(), booking.roomName(),
                    booking.date(), booking.slot(), booking.slot().label());
        }
    }

    record BookingRequest(
            @NotNull Long roomId,
            @NotNull @Schema(example = "2026-12-18") LocalDate date,
            @NotNull Slot slot) {
    }
}
