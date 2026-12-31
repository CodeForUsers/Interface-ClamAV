package clamavgui;

import java.nio.file.Path;

record Threat(Path file, String signature) {
}