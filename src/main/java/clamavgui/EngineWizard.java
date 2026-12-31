package clamavgui;

final class EngineWizard {
    private EngineWizard() {
    }

    static boolean shouldOpen(boolean seen, boolean engineFound) {
        return !seen || !engineFound;
    }

    static boolean scansEnabled(boolean engineFound) {
        return engineFound;
    }
}
