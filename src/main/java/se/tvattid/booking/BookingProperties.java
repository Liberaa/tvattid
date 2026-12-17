package se.tvattid.booking;

import java.time.ZoneId;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * The association's rules, set in application.properties (tvattid.booking.*).
 *
 * @param daysAhead   how many days ahead a slot can be booked
 * @param maxUpcoming how many upcoming slots a household may hold at once
 * @param timeZone    the building's time zone, for "has the slot started yet"
 */
@ConfigurationProperties("tvattid.booking")
public record BookingProperties(
        @DefaultValue("14") int daysAhead,
        @DefaultValue("2") int maxUpcoming,
        @DefaultValue("Europe/Stockholm") ZoneId timeZone) {
}
