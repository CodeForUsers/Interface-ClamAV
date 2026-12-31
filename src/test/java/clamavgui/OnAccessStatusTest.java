package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class OnAccessStatusTest {
    @BeforeAll
    static void installSpanish() throws Exception {
        Messages.install(AppLanguage.ES);
    }

    @Test
    void describesNonLinuxAndMissingDaemon() {
        assertEquals("Protección al abrir archivos: solo Linux",
                OnAccessStatus.describe(false, true, true, true));
        assertEquals("Protección al abrir archivos: clamd no está en ejecución",
                OnAccessStatus.describe(true, true, true, false));
    }

    @Test
    void describesMissingComponentsOnLinux() {
        assertEquals("Protección al abrir archivos: falta clamd o clamonacc",
                OnAccessStatus.describe(true, false, true, false));
        assertEquals("Protección al abrir archivos: falta clamd o clamonacc",
                OnAccessStatus.describe(true, true, false, false));
    }

    @Test
    void describesComponentsFoundWhenDaemonRuns() {
        assertEquals("Protección al abrir archivos: componentes encontrados",
                OnAccessStatus.describe(true, true, true, true));
    }

    @Test
    void unixSocketCheckReturnsFalseForInvalidPath() {
        assertFalse(OnAccessStatus.unixSocketClamdReachable("\0"));
    }
}