package clamavgui;

import java.nio.file.Path;
import java.util.List;

interface UiBridge {
    void publish(String stateJson);

    boolean confirm(String title, String message);

    void alert(String title, String message);

    List<Path> choose(boolean directoriesOnly, boolean multiple);

    void showSection(String sectionId);

    boolean focused();
}
