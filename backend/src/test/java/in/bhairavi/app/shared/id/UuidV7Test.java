package in.bhairavi.app.shared.id;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class UuidV7Test {

    @Test
    void hasVersion7AndRfcVariant() {
        UUID id = UuidV7.next();
        assertThat(id.version()).isEqualTo(7);
        assertThat(id.variant()).isEqualTo(2);
    }

    @Test
    void encodesTheTimestamp() {
        long millis = 1_764_806_400_000L; // 4 Dec 2025 00:00 UTC
        assertThat(UuidV7.timestampOf(UuidV7.at(millis))).isEqualTo(millis);
    }

    @Test
    void sortsByCreationTimeAcrossMilliseconds() {
        UUID earlier = UuidV7.at(1_000L);
        UUID later = UuidV7.at(1_001L);
        assertThat(earlier.toString()).isLessThan(later.toString());
    }

    @Test
    void isUnique() {
        Set<UUID> ids = new HashSet<>();
        for (int i = 0; i < 100_000; i++) {
            ids.add(UuidV7.next());
        }
        assertThat(ids).hasSize(100_000);
    }

    @Test
    void rejectsOtherVersions() {
        assertThatThrownBy(() -> UuidV7.timestampOf(UUID.randomUUID())).isInstanceOf(IllegalArgumentException.class);
    }
}
