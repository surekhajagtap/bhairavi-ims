package in.bhairavi.app.shared.numbering;

import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Starting values per series and period (INVT-04 "starting number configurable"), e.g.
 * {@code bhairavi.numbering.start.MOIN-2026=28} when the last paper note was MOIN027/2026. Used only when the
 * period's row is first created; after that the database row is the source of truth. Default start is 1.
 */
@ConfigurationProperties("bhairavi.numbering")
public record NumberingProperties(Map<String, Long> start) {

    public NumberingProperties {
        start = start == null ? Map.of() : Map.copyOf(start);
        start.forEach((k, v) -> {
            if (v == null || v < 1) {
                throw new IllegalStateException("bhairavi.numbering.start." + k + " must be 1 or more");
            }
        });
    }

    long startFor(SequenceKey key, String period) {
        return start.getOrDefault(key.name() + "-" + period, 1L);
    }
}
