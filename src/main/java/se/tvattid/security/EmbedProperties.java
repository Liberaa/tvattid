package se.tvattid.security;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Sites that may show Tvättid inside a frame (tvattid.embed.frame-ancestors),
 * for example a portfolio. Empty means only Tvättid itself.
 */
@ConfigurationProperties("tvattid.embed")
public record EmbedProperties(@DefaultValue List<String> frameAncestors) {

    /** The frame-ancestors part of the Content Security Policy. */
    public String frameAncestorsDirective() {
        return "frame-ancestors 'self'" + frameAncestors.stream()
                .map(String::strip)
                .filter(origin -> origin.startsWith("https://") || origin.startsWith("http://localhost"))
                .map(origin -> " " + origin)
                .reduce("", String::concat);
    }
}
