package clamavgui;

record ScanRecord(String startedAt, String targets, int exitCode, int threats, String logFile, String kind) {
    boolean isScan() {
        if (kind != null && !kind.isBlank()) {
            return "scan".equals(kind) || "scheduled".equals(kind) || "watch".equals(kind);
        }
        return !ScanHistory.isLegacySignatureUpdate(targets);
    }
}
