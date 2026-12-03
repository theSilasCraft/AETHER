package dev.aether.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.aether.net.UpdateChecker;
import dev.aether.net.Http;

class UpdateCheckerTest {

    @Test
    void comparesVersionsNumericallyAndNeverTrustsPlainHttp() {
        assertTrue(UpdateChecker.compare("1.10.0", "1.9.9") > 0);
        assertEquals(0, UpdateChecker.compare("1.0", "1.0.0"));
        assertTrue(UpdateChecker.compare("1.0.1", "1.0.0") > 0);
        IllegalArgumentException insecure = assertThrows(IllegalArgumentException.class,
                () -> UpdateChecker.check(Http.defaults(), "http://updates.example/aether.json", "1.0.0"));
        assertTrue(insecure.getMessage().toLowerCase().contains("https"));
        IllegalArgumentException invalid = assertThrows(IllegalArgumentException.class,
                () -> UpdateChecker.check(Http.defaults(), "not-a-url", "1.0.0"));
        assertTrue(invalid.getMessage().toLowerCase().contains("invalid"));
    }
}
