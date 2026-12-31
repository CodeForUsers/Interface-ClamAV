package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class SectionCatalogTest {
    @Test
    void sidebarSectionsHaveStableIds() {
        assertEquals(List.of("home", "scan", "quarantine", "ports", "protection", "settings"),
                AppSection.ids());
    }
}
