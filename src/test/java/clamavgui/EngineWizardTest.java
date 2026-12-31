package clamavgui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class EngineWizardTest {
    @Test
    void opensOnFirstLaunchAndWheneverEngineIsMissing() {
        assertTrue(EngineWizard.shouldOpen(false, true));
        assertTrue(EngineWizard.shouldOpen(false, false));
        assertTrue(EngineWizard.shouldOpen(true, false));
        assertFalse(EngineWizard.shouldOpen(true, true));
    }

    @Test
    void closingWizardLeavesScanningDisabledWhenEngineIsMissing() {
        assertFalse(EngineWizard.scansEnabled(false));
        assertTrue(EngineWizard.scansEnabled(true));
    }
}
