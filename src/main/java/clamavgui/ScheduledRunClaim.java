package clamavgui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;

final class ScheduledRunClaim {
    enum Result {
        CLAIMED,
        ALREADY,
        FAILED
    }

    private ScheduledRunClaim() {
    }

    static Result claim(Path dataDir, LocalDate day) {
        if (dataDir == null || day == null) {
            return Result.FAILED;
        }
        try {
            Path directory = claimsDir(dataDir);
            Files.createDirectories(directory);
            Path file = directory.resolve(day.toString());
            Files.writeString(
                    file,
                    day.toString(),
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE_NEW,
                    StandardOpenOption.WRITE);
            return Result.CLAIMED;
        } catch (FileAlreadyExistsException e) {
            return Result.ALREADY;
        } catch (IOException e) {
            return Result.FAILED;
        }
    }

    static boolean alreadyClaimed(Path dataDir, LocalDate day) {
        if (dataDir == null || day == null) {
            return false;
        }
        return Files.exists(claimsDir(dataDir).resolve(day.toString()));
    }

    static Path claimsDir(Path dataDir) {
        return dataDir.resolve("scheduled-claims");
    }
}
