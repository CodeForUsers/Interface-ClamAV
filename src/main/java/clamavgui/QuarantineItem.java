package clamavgui;

import java.nio.file.Path;

record QuarantineItem(String id, Path original, Path stored, String signature) {
}