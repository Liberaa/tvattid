package se.tvattid.api;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import se.tvattid.api.ApiModels.RoomResponse;
import se.tvattid.api.ApiModels.WeekResponse;
import se.tvattid.schedule.ScheduleService;
import se.tvattid.security.CurrentUser;

@RestController
@RequestMapping("/api/v1/rooms")
@Tag(name = "Tvättstugor")
class RoomApi {

    private final ScheduleService schedules;

    RoomApi(ScheduleService schedules) {
        this.schedules = schedules;
    }

    @GetMapping
    @Operation(summary = "Föreningens tvättstugor")
    List<RoomResponse> rooms() {
        return schedules.rooms().stream().map(RoomResponse::of).toList();
    }

    @GetMapping("/{roomId}/week")
    @Operation(summary = "Alla pass en vecka i en tvättstuga",
            description = "Veckan som innehåller datumet, måndag till söndag. Utan datum: den här veckan.")
    WeekResponse week(@AuthenticationPrincipal CurrentUser me,
                      @PathVariable Long roomId,
                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return WeekResponse.of(schedules.week(me, roomId, date));
    }
}
