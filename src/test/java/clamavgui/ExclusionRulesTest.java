package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class ExclusionRulesTest {
    @Test
    void splitsFileAndDirectoryExclusions() {
        ExclusionRules rules = ExclusionRules.parseLines("""
                # caches
                \\.tmp$
                dir: (^|/)node_modules(/|$)
                """);
        assertEquals(List.of("\\.tmp$"), rules.files());
        assertEquals(List.of("(^|/)node_modules(/|$)"), rules.dirs());
    }

    @Test
    void warnsAboutShellWildcards() {
        assertEquals(List.of("*.tmp"), ExclusionRules.shellWildcardWarnings("*.tmp\n\\.tmp$\n"));
    }
}