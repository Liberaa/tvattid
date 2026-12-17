package se.tvattid.demo;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Scheduling is only needed for the demo's reset. */
@Configuration
@Profile("demo")
@EnableScheduling
class DemoConfig {
}
