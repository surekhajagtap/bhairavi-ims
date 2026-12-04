package in.bhairavi.app;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/** Module boundaries (TRD section 3): modules use each other only through their public API. */
class ModularityTest {

    @Test
    void moduleBoundariesAreRespected() {
        ApplicationModules.of(BhairaviApplication.class).verify();
    }
}
