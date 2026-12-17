package se.tvattid;

import java.time.Clock;
import java.util.Locale;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.FixedLocaleResolver;

import se.tvattid.booking.BookingProperties;

@Configuration
@EnableConfigurationProperties(BookingProperties.class)
class AppConfig {

    /** "Now" comes from here, in the building's time zone, so tests can stop the clock. */
    @Bean
    Clock clock(BookingProperties rules) {
        return Clock.system(rules.timeZone());
    }

    /** Swedish day and month names everywhere ("måndag 14 december"). */
    @Bean
    LocaleResolver localeResolver() {
        return new FixedLocaleResolver(Locale.of("sv", "SE"));
    }
}
