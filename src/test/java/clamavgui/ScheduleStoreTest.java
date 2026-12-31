package clamavgui;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ScheduleStoreTest {
    @BeforeAll
    static void installSpanish() throws Exception {
        Messages.install(AppLanguage.ES);
    }

    @Test
    void rejectsATimeThatIsNotHourAndMinute(@TempDir Path temp) {
        ScheduleStore store = new ScheduleStore(temp.resolve("schedule.properties"));
        assertThrows(IllegalArgumentException.class,
                () -> store.save(new ScanSchedule(true, temp.toString(), "25:00")));
    }
}