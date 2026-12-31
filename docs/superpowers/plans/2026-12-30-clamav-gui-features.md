# ClamAV GUI Features Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Convertir ClamAV GUI 3.0 en una suite gratuita de análisis basada en ClamAV: resultados accionables, cuarentena, firmas extra, reglas YARA, contexto de hashes, vigilancia de carpetas y, en Linux, detección de protección al acceso y comprobaciones complementarias.

**Architecture:** La ventana sigue lanzando `clamscan` y `freshclam` con `ProcessBuilder`, sin shell. La lógica nueva vive en clases pequeñas: opciones de escaneo, parser de amenazas, cuarentena, firmas, preferencias e historial. `MainFrame` solo coordina. Cada fase deja la aplicación usable.

**Tech Stack:** Java 21, Maven, Swing, FlatLaf 3.8, JUnit 5.11.4, ClamAV 1.5 instalado en el equipo, `jpackage` del JDK 21.

## Global Constraints

- Java 21 o posterior. No bajar `maven.compiler.release`.
- No invocar `cmd.exe`, `bash` ni concatenar rutas en una sola cadena de shell.
- Toda ruta de escaneo va detrás de `--` y como argumento separado.
- La aplicación no incluye ni descarga el motor ClamAV, Fangfrisch, YARA, rkhunter ni Lynis. Los invoca si ya están instalados.
- Las herramientas externas se lanzan como procesos aparte, con argumentos separados.
- Una consulta de hash envía solo el SHA-256. Nunca sube el archivo.
- Un acierto en CIRCL hashlookup significa archivo conocido, no archivo limpio.
- La vigilancia de carpetas en Windows y macOS avisa y escanea después de que el archivo ya está en disco. El bloqueo al abrir un archivo solo existe en Linux con `clamonacc`.
- La licencia del proyecto pasa a GPL-3.0. Cada motor externo conserva la suya.
- Las firmas y los datos de la aplicación siguen en el directorio de usuario de `AppPaths`.
- Textos de la interfaz en español, en frase normal, sin reclamos que el código no cumpla.
- `--remove` y el vaciado de cuarentena piden confirmación.
- Un commit por tarea solo si el usuario ha pedido commits. Si no, dejar los cambios en el árbol de trabajo.
- Comando de prueba: `mvn -q test`. Comando de paquete: `mvn -q -DskipTests package`.
- Punto de partida: el código local de la versión 3.0 en `src/main/java/clamavgui/`. Esa base todavía no está en `origin/main`.

## File Structure

- Modify: `src/main/java/clamavgui/ClamCommands.java` — construye los argumentos de escaneo, versión y actualización.
- Create: `src/main/java/clamavgui/ScanRequest.java` — destino, límite, acción ante amenaza y exclusiones.
- Create: `src/main/java/clamavgui/ThreatAction.java` — `REPORT`, `QUARANTINE`, `DELETE`.
- Create: `src/main/java/clamavgui/Threat.java` — una detección: ruta y nombre.
- Create: `src/main/java/clamavgui/ThreatParser.java` — lee líneas `ruta: nombre FOUND`.
- Create: `src/main/java/clamavgui/QuarantineStore.java` — mueve, lista, restaura y borra en cuarentena.
- Create: `src/main/java/clamavgui/SignatureInfo.java` — versión y fecha de la base.
- Create: `src/main/java/clamavgui/PreferencesStore.java` — última ruta y opciones.
- Create: `src/main/java/clamavgui/ScanHistory.java` — últimos escaneos en JSON Lines.
- Create: `src/main/java/clamavgui/ExclusionRules.java` — valida y normaliza exclusiones.
- Modify: `src/main/java/clamavgui/AppPaths.java` — añade cuarentena, preferencias e historial.
- Modify: `src/main/java/clamavgui/MainFrame.java` — lista de amenazas, acciones, exclusiones, arrastre, historial.
- Modify: `src/main/java/clamavgui/ScanLog.java` — un archivo por escaneo además del último registro.
- Modify: `src/test/java/clamavgui/ClamCommandsTest.java` — nueva firma de `scan`.
- Create: tests espejo para parser, cuarentena, firmas, preferencias, historial y exclusiones.
- Modify: `README.md` — uso de las funciones nuevas.
- Create: `scripts/package-app.sh` y `scripts/package-app.ps1` — `jpackage` por sistema.
- Modify: `pom.xml` — versión `3.1.0` al cerrar la fase 1, `3.2.0` al cerrar la fase 2, `3.3.0` al cerrar el empaquetado.

## Phase order

1. Resultados accionables: registro solo de infectados, lista de amenazas, cuarentena, estado de firmas.
2. Uso diario: exclusiones, varios destinos, arrastrar y soltar, preferencias, historial, aviso al terminar, abrir carpetas de datos.
3. Paquete instalable con `jpackage`.
4. Después: escaneo programado y `clamdscan` si el demonio está disponible. El instalador no descarga ClamAV; comprueba el motor y abre la página oficial si falta.
5. Suite: reglas YARA, Fangfrisch, consulta CIRCL de los archivos detectados, vigilancia de una carpeta, estado de `clamonacc` en Linux, y ejecución de rkhunter o Lynis si están instalados.
6. Licencia GPL-3.0 y README de la suite.

---

### Task 1: Scan options and infected-only command

**Files:**
- Create: `src/main/java/clamavgui/ThreatAction.java`
- Create: `src/main/java/clamavgui/ScanRequest.java`
- Modify: `src/main/java/clamavgui/ClamCommands.java`
- Modify: `src/test/java/clamavgui/ClamCommandsTest.java`

**Interfaces:**
- Consumes: `ClamCommands.scan(Path, Path, Path, int, boolean)` actual.
- Produces:
  - `enum ThreatAction { REPORT, QUARANTINE, DELETE }`
  - `record ScanRequest(List<Path> targets, Path database, int maxFileSizeMb, ThreatAction action, Path quarantineDir, List<String> excludeFiles, List<String> excludeDirs)`
  - `ClamCommands.scan(Path clamscan, ScanRequest request)` returns `List<String>`

- [ ] **Step 1: Write the failing test**

Replace the two scan tests in `ClamCommandsTest` and add:

```java
@Test
void reportScanPrintsOnlyInfectedFiles() throws Exception {
    Path folder = Files.createDirectory(temp.resolve("docs folder"));
    Path db = Files.createDirectory(temp.resolve("database"));
    ScanRequest request = new ScanRequest(
            List.of(folder), db, 40, ThreatAction.REPORT, null, List.of(), List.of());

    List<String> command = ClamCommands.scan(temp.resolve("clamscan"), request);

    assertTrue(command.contains("--infected"));
    assertTrue(command.contains("--recursive"));
    assertTrue(command.contains("--max-filesize=40M"));
    assertFalse(command.contains("--remove"));
    assertFalse(command.stream().anyMatch(part -> part.startsWith("--move=")));
    assertEquals("--", command.get(command.size() - 2));
    assertEquals(folder.toAbsolutePath().toString(), command.get(command.size() - 1));
}

@Test
void quarantineScanMovesIntoTheSessionDirectory() throws Exception {
    Path file = Files.writeString(temp.resolve("sample.txt"), "ok");
    Path quarantine = temp.resolve("quarantine");
    ScanRequest request = new ScanRequest(
            List.of(file), null, 0, ThreatAction.QUARANTINE, quarantine, List.of(), List.of());

    List<String> command = ClamCommands.scan(temp.resolve("clamscan"), request);

    assertTrue(command.contains("--move=" + quarantine.toAbsolutePath()));
    assertFalse(command.contains("--remove"));
    assertFalse(command.contains("--recursive"));
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -Dtest=ClamCommandsTest test`

Expected: FAIL because `ScanRequest` and `ThreatAction` do not exist.

- [ ] **Step 3: Write minimal implementation**

`ThreatAction.java`:

```java
package clamavgui;

enum ThreatAction {
    REPORT,
    QUARANTINE,
    DELETE
}
```

`ScanRequest.java`:

```java
package clamavgui;

import java.nio.file.Path;
import java.util.List;

record ScanRequest(
        List<Path> targets,
        Path database,
        int maxFileSizeMb,
        ThreatAction action,
        Path quarantineDir,
        List<String> excludeFiles,
        List<String> excludeDirs
) {
}
```

Replace `ClamCommands.scan` with:

```java
static List<String> scan(Path clamscan, ScanRequest request) {
    List<String> command = new ArrayList<>();
    command.add(clamscan.toString());
    command.add("--infected");
    boolean recursive = request.targets().stream().anyMatch(Files::isDirectory);
    if (recursive) {
        command.add("--recursive");
    }
    if (request.database() != null) {
        command.add("--database=" + request.database().toAbsolutePath());
    }
    if (request.maxFileSizeMb() > 0) {
        command.add("--max-filesize=" + request.maxFileSizeMb() + "M");
    }
    if (request.action() == ThreatAction.DELETE) {
        command.add("--remove");
    }
    if (request.action() == ThreatAction.QUARANTINE) {
        command.add("--move=" + request.quarantineDir().toAbsolutePath());
    }
    for (String pattern : request.excludeFiles()) {
        command.add("--exclude=" + pattern);
    }
    for (String pattern : request.excludeDirs()) {
        command.add("--exclude-dir=" + pattern);
    }
    command.add("--");
    for (Path target : request.targets()) {
        command.add(target.toAbsolutePath().toString());
    }
    return command;
}
```

Update `MainFrame.startScan` to build a `ScanRequest` with one target, `ThreatAction.DELETE` when the current checkbox is selected, otherwise `ThreatAction.REPORT`, and empty exclusion lists. Keep the confirmation dialog for delete.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q test`

Expected: PASS. Existing zero-limit test must use `ScanRequest` and still omit `--max-filesize`.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/clamavgui/ThreatAction.java src/main/java/clamavgui/ScanRequest.java src/main/java/clamavgui/ClamCommands.java src/main/java/clamavgui/MainFrame.java src/test/java/clamavgui/ClamCommandsTest.java
git commit -m "feat: scan with infected-only output and explicit threat actions"
```

Skip this step unless the user asked to commit.

---

### Task 2: Threat parser

**Files:**
- Create: `src/main/java/clamavgui/Threat.java`
- Create: `src/main/java/clamavgui/ThreatParser.java`
- Create: `src/test/java/clamavgui/ThreatParserTest.java`

**Interfaces:**
- Consumes: scan lines already shown by `LogView`.
- Produces:
  - `record Threat(Path file, String signature)`
  - `ThreatParser.parse(String line)` returns `Optional<Threat>`
  - `ThreatParser.parseAll(List<String> lines)` returns `List<Threat>`

ClamAV infected line format used by this parser:

```text
/tmp/clamav gui scan/eicar.com: Win.Test.EICAR_HDB-1 FOUND
```

- [ ] **Step 1: Write the failing test**

```java
package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class ThreatParserTest {
    @Test
    void parsesFoundLineWithSpacesInThePath() {
        var threat = ThreatParser.parse("/tmp/clamav gui scan/eicar.com: Win.Test.EICAR_HDB-1 FOUND");
        assertTrue(threat.isPresent());
        assertEquals(Path.of("/tmp/clamav gui scan/eicar.com"), threat.get().file());
        assertEquals("Win.Test.EICAR_HDB-1", threat.get().signature());
    }

    @Test
    void ignoresSummaryAndOkLines() {
        assertTrue(ThreatParser.parse("Infected files: 1").isEmpty());
        assertTrue(ThreatParser.parse("/tmp/limpio.txt: OK").isEmpty());
        assertEquals(1, ThreatParser.parseAll(List.of(
                "/tmp/a.txt: Eicar-Test-Signature FOUND",
                "Infected files: 1"
        )).size());
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -Dtest=ThreatParserTest test`

Expected: FAIL with `ThreatParser` missing.

- [ ] **Step 3: Write minimal implementation**

```java
package clamavgui;

import java.nio.file.Path;

record Threat(Path file, String signature) {
}
```

```java
package clamavgui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ThreatParser {
    private static final Pattern FOUND = Pattern.compile("^(.*): (.+) FOUND$");

    private ThreatParser() {
    }

    static Optional<Threat> parse(String line) {
        Matcher matcher = FOUND.matcher(line);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        return Optional.of(new Threat(Path.of(matcher.group(1)), matcher.group(2)));
    }

    static List<Threat> parseAll(List<String> lines) {
        List<Threat> threats = new ArrayList<>();
        for (String line : lines) {
            parse(line).ifPresent(threats::add);
        }
        return threats;
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q -Dtest=ThreatParserTest test`

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add src/main/java/clamavgui/Threat.java src/main/java/clamavgui/ThreatParser.java src/test/java/clamavgui/ThreatParserTest.java
git commit -m "feat: parse ClamAV FOUND lines into threats"
```

Skip this step unless the user asked to commit.

---

### Task 3: Quarantine store

**Files:**
- Modify: `src/main/java/clamavgui/AppPaths.java`
- Create: `src/main/java/clamavgui/QuarantineStore.java`
- Create: `src/test/java/clamavgui/QuarantineStoreTest.java`

**Interfaces:**
- Consumes: `AppPaths.dataDir()`
- Produces:
  - `AppPaths.quarantineDir()` → `dataDir()/quarantine`
  - `record QuarantineItem(String id, Path original, Path stored, String signature)`
  - `QuarantineStore.sessionDir()` creates `quarantine/<yyyyMMdd-HHmmss>`
  - `QuarantineStore.record(Path session, Threat threat)` writes `index.tsv` and returns the item
  - `QuarantineStore.list()` returns `List<QuarantineItem>`
  - `QuarantineStore.restore(QuarantineItem item)` moves the stored file back if the original path is free
  - `QuarantineStore.delete(QuarantineItem item)` deletes the stored file and its index row

Index format, one item per line, tab separated:

```text
id	original	stored	signature
```

`--move` already places the infected file in the session directory. `record` must locate that file by original file name inside the session directory. If two originals share a file name, ClamAV may rename the second; `record` then picks the newest unmatched file in the session.

- [ ] **Step 1: Write the failing test**

```java
@Test
void recordsRestoresAndDeletesAQuarantinedFile(@TempDir Path temp) throws Exception {
    Path session = Files.createDirectory(temp.resolve("session"));
    Path stored = Files.writeString(session.resolve("sample.txt"), "bad");
    Path original = temp.resolve("inbox").resolve("sample.txt");
    Files.createDirectories(original.getParent());

    QuarantineStore store = new QuarantineStore(temp.resolve("quarantine"));
    QuarantineItem item = store.record(session, new Threat(original, "Test.Signature"));

    assertEquals(stored, item.stored());
    assertEquals(1, store.list().size());

    store.restore(item);
    assertTrue(Files.exists(original));
    assertTrue(store.list().isEmpty());
}
```

The test constructs `QuarantineStore` with an explicit root so it does not touch the real user directory.

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -Dtest=QuarantineStoreTest test`

Expected: FAIL because `QuarantineStore` does not exist.

- [ ] **Step 3: Write minimal implementation**

Add to `AppPaths`:

```java
static Path quarantineDir() {
    return dataDir().resolve("quarantine");
}
```

Implement `QuarantineStore` with the root passed to the constructor. Production code uses `new QuarantineStore(AppPaths.quarantineDir())`. `restore` fails with `IOException` if `item.original()` already exists. `delete` removes the stored file only after the caller has confirmed.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q -Dtest=QuarantineStoreTest test`

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add src/main/java/clamavgui/AppPaths.java src/main/java/clamavgui/QuarantineStore.java src/test/java/clamavgui/QuarantineStoreTest.java
git commit -m "feat: store quarantined files with restore metadata"
```

Skip this step unless the user asked to commit.

---

### Task 4: Signature status

**Files:**
- Create: `src/main/java/clamavgui/SignatureInfo.java`
- Create: `src/test/java/clamavgui/SignatureInfoTest.java`
- Modify: `src/main/java/clamavgui/ClamCommands.java`

**Interfaces:**
- Consumes: `clamscan --version --database=<dir>` output observed on this machine: `ClamAV 1.5.5/28226/Wed Dec 30 07:25:04 2026`
- Produces:
  - `ClamCommands.version(Path clamscan, Path database)` includes `--database=` when database is not null
  - `record SignatureInfo(String engine, String dailyVersion, LocalDateTime dailyDate)`
  - `SignatureInfo.parse(String versionLine)` 
  - `SignatureInfo.stale(LocalDateTime now, int maxAgeDays)` returns true when `dailyDate` is older than `maxAgeDays`. Use `7`.

- [ ] **Step 1: Write the failing test**

```java
@Test
void parsesEngineDailyVersionAndDate() {
    SignatureInfo info = SignatureInfo.parse("ClamAV 1.5.5/28226/Wed Dec 30 07:25:04 2026");
    assertEquals("1.5.5", info.engine());
    assertEquals("28226", info.dailyVersion());
    assertEquals(LocalDateTime.of(2026, 12, 30, 7, 25, 4), info.dailyDate());
}

@Test
void marksSignaturesOlderThanSevenDays() {
    SignatureInfo info = SignatureInfo.parse("ClamAV 1.5.5/28226/Wed Dec 30 07:25:04 2026");
    assertFalse(info.stale(LocalDateTime.of(2027, 1, 5, 7, 25, 4), 7));
    assertTrue(info.stale(LocalDateTime.of(2027, 1, 7, 7, 25, 5), 7));
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -Dtest=SignatureInfoTest test`

Expected: FAIL because `SignatureInfo` does not exist.

- [ ] **Step 3: Write minimal implementation**

Parse with:

```java
private static final Pattern VERSION = Pattern.compile(
        "^ClamAV ([^/]+)/([^/]+)/(.+)$");
private static final DateTimeFormatter DATE =
        DateTimeFormatter.ofPattern("EEE MMM d HH:mm:ss yyyy", Locale.ENGLISH);
```

`MainFrame.refreshEnvironment` runs the version command off the Swing thread only when tools and database exist, then sets `engineStatus` to `Firmas 28226 · 30 dic 2026` or `Firmas antiguas · 30 dic 2026`.

Also add `--fail-if-cvd-older-than=7` to scan commands so an old database cannot look like a clean scan. Cover that flag in `ClamCommandsTest`.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q test`

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add src/main/java/clamavgui/SignatureInfo.java src/main/java/clamavgui/ClamCommands.java src/main/java/clamavgui/MainFrame.java src/test/java/clamavgui/SignatureInfoTest.java src/test/java/clamavgui/ClamCommandsTest.java
git commit -m "feat: show signature version and refuse scans with stale databases"
```

Skip this step unless the user asked to commit.

---

### Task 5: Threat list and action selector in the window

**Files:**
- Modify: `src/main/java/clamavgui/MainFrame.java`
- Modify: `src/main/java/clamavgui/LogView.java`

**Interfaces:**
- Consumes: `ThreatParser`, `QuarantineStore`, `ThreatAction`, `ScanRequest`
- Produces: the window shows a `JTable` named by model columns `Archivo` and `Detección`, and a combo `Acción` with `Solo informar`, `Mover a cuarentena`, `Eliminar`.

- [ ] **Step 1: Replace the delete checkbox**

Remove `removeBox`. Add `JComboBox<String> actionBox` with those three labels. Default is `Solo informar`. `setBusy` disables `actionBox`.

Map labels:

```java
private ThreatAction selectedAction() {
    return switch (actionBox.getSelectedIndex()) {
        case 1 -> ThreatAction.QUARANTINE;
        case 2 -> ThreatAction.DELETE;
        default -> ThreatAction.REPORT;
    };
}
```

- [ ] **Step 2: Confirm destructive actions**

Before scan:

- `QUARANTINE`: `Los archivos infectados se moverán a la cuarentena de la aplicación.`
- `DELETE`: keep the current irreversible-delete warning.

Create the session directory only for `QUARANTINE`, and pass it as `quarantineDir`.

- [ ] **Step 3: Collect threats while the scan runs**

In `runCommand`, keep a `List<String> scanLines`. Each published line is appended to the log and to `scanLines`. In `finishScan`, call `ThreatParser.parseAll(scanLines)` and fill the table.

If the action was `QUARANTINE`, call `quarantineStore.record(sessionDir, threat)` for each threat.

Add buttons under the table, enabled only when a row is selected:

- `Abrir carpeta` uses `Desktop.getDesktop().open(threat.file().getParent().toFile())` for report results, or the quarantine folder for quarantined items.
- `Restaurar` and `Eliminar de cuarentena` appear only for quarantine items. Delete asks `Se borrará el archivo en cuarentena. Esta acción no se puede deshacer.`

- [ ] **Step 4: Verify the window**

Run: `mvn -q -DskipTests package && java -jar target/clamav-gui.jar`

Expected:

- A clean folder ends with `Sin amenazas` and an empty table.
- A scan of a path with spaces still completes.
- Choosing `Eliminar` without confirming does not start the scan.
- The log no longer lists every `OK` file.

Do not use an EICAR file as the only proof on macOS: this Mac removed that test file before ClamAV could read it. Verify the table with `ThreatParserTest` and, if a detection is available, with a real `FOUND` line.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/clamavgui/MainFrame.java src/main/java/clamavgui/LogView.java
git commit -m "feat: show threats and quarantine actions in the window"
```

Skip this step unless the user asked to commit.

---

### Task 6: Exclusions

**Files:**
- Create: `src/main/java/clamavgui/ExclusionRules.java`
- Create: `src/test/java/clamavgui/ExclusionRulesTest.java`
- Modify: `src/main/java/clamavgui/MainFrame.java`

**Interfaces:**
- Consumes: `ScanRequest.excludeFiles` and `ScanRequest.excludeDirs`
- Produces: `ExclusionRules.parseLines(String text)` returns two lists. A line starting with `dir:` is a directory exclusion. Any other non-blank line is a file exclusion. Blank lines and lines starting with `#` are ignored. A pattern containing a tab or a newline is rejected with `IllegalArgumentException`.

- [ ] **Step 1: Write the failing test**

```java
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
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -Dtest=ExclusionRulesTest test`

Expected: FAIL because `ExclusionRules` does not exist.

- [ ] **Step 3: Add the exclusions field**

Add a `JTextArea` under the options, label `Exclusiones`, with the hint `Una por línea. Usa dir: para carpetas.` Pass `ExclusionRules.parseLines(exclusions.getText())` into `ScanRequest`. If parsing throws, show `Hay una exclusión no válida.` and do not start the scan.

Add a `ClamCommandsTest` that expects `--exclude=\\.tmp$` and `--exclude-dir=(^|/)node_modules(/|$)`.

- [ ] **Step 4: Run tests**

Run: `mvn -q test`

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add src/main/java/clamavgui/ExclusionRules.java src/main/java/clamavgui/MainFrame.java src/main/java/clamavgui/ClamCommands.java src/test/java/clamavgui/ExclusionRulesTest.java src/test/java/clamavgui/ClamCommandsTest.java
git commit -m "feat: pass file and directory exclusions to clamscan"
```

Skip this step unless the user asked to commit.

---

### Task 7: Multiple targets and drag and drop

**Files:**
- Modify: `src/main/java/clamavgui/MainFrame.java`
- Modify: `src/test/java/clamavgui/ClamCommandsTest.java`

**Interfaces:**
- Consumes: `ScanRequest.targets`
- Produces: the path field accepts several paths separated by the platform path separator only in a new list model. Simpler UI: keep one visible path, and add dropped or extra chosen paths to `List<Path> extraTargets`. The scan command includes every target after `--`.

- [ ] **Step 1: Write the failing command test**

```java
@Test
void scanAcceptsSeveralTargetsAfterTheSeparator() throws Exception {
    Path first = Files.writeString(temp.resolve("a.txt"), "a");
    Path second = Files.createDirectory(temp.resolve("b dir"));
    ScanRequest request = new ScanRequest(
            List.of(first, second), null, 0, ThreatAction.REPORT, null, List.of(), List.of());

    List<String> command = ClamCommands.scan(temp.resolve("clamscan"), request);

    assertTrue(command.contains("--recursive"));
    assertEquals(first.toAbsolutePath().toString(), command.get(command.size() - 2));
    assertEquals(second.toAbsolutePath().toString(), command.get(command.size() - 1));
}
```

- [ ] **Step 2: Run test to verify it fails or passes against Task 1**

Run: `mvn -q -Dtest=ClamCommandsTest#scanAcceptsSeveralTargetsAfterTheSeparator test`

Expected: PASS if Task 1 already emits every target. If it fails, fix `ClamCommands.scan` before changing the window.

- [ ] **Step 3: Accept drops on the window**

```java
frame.setTransferHandler(new TransferHandler() {
    @Override
    public boolean canImport(TransferSupport support) {
        return support.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
    }

    @Override
    public boolean importData(TransferSupport support) {
        try {
            @SuppressWarnings("unchecked")
            List<File> files = (List<File>) support.getTransferable()
                    .getTransferData(DataFlavor.javaFileListFlavor);
            applyDroppedFiles(files);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
});
```

`applyDroppedFiles` sets the first path as the visible target and stores the rest in `extraTargets`. The status line shows `3 destinos` when more than one path is selected. `Elegir` with multi-selection enabled on `JFileChooser` does the same.

- [ ] **Step 4: Verify**

Drop two files onto the window and scan. Expected: both absolute paths appear after `--` in the first log line, and both are scanned.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/clamavgui/MainFrame.java src/test/java/clamavgui/ClamCommandsTest.java
git commit -m "feat: scan several dropped or selected targets"
```

Skip this step unless the user asked to commit.

---

### Task 8: Preferences, history, notification, and data folders

**Files:**
- Modify: `src/main/java/clamavgui/AppPaths.java`
- Create: `src/main/java/clamavgui/PreferencesStore.java`
- Create: `src/main/java/clamavgui/ScanHistory.java`
- Create: `src/test/java/clamavgui/PreferencesStoreTest.java`
- Create: `src/test/java/clamavgui/ScanHistoryTest.java`
- Modify: `src/main/java/clamavgui/ScanLog.java`
- Modify: `src/main/java/clamavgui/MainFrame.java`

**Interfaces:**
- Produces:
  - `AppPaths.preferencesFile()` → `dataDir()/preferences.properties`
  - `AppPaths.historyFile()` → `dataDir()/history.jsonl`
  - `AppPaths.historyDir()` → `dataDir()/history`
  - `record Preferences(String mode, String target, int maxFileSizeMb, String action, String exclusions)`
  - `PreferencesStore.load()` and `PreferencesStore.save(Preferences preferences)`
  - `record ScanRecord(String startedAt, String targets, int exitCode, int threats, String logFile)`
  - `ScanHistory.append(ScanRecord record)` keeps the newest 30 records
  - `ScanHistory.list()` returns newest first
  - `ScanLog.writeHistory(String contents)` writes `history/<yyyyMMdd-HHmmss>.log` and still updates `last-scan.log`

Preferences keys: `mode`, `target`, `maxFileSizeMb`, `action`, `exclusions`.

History line example:

```json
{"startedAt":"2026-12-30T19:45:30","targets":"/tmp/clamav gui scan","exitCode":0,"threats":0,"logFile":"history/20261230-194530.log"}
```

Write JSON by hand with escaped backslashes and quotes. Do not add a JSON library.

- [ ] **Step 1: Write failing tests**

`PreferencesStoreTest` saves and reloads a target containing spaces.

`ScanHistoryTest` appends 31 records and asserts `list()` has 30, newest first.

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn -q -Dtest=PreferencesStoreTest,ScanHistoryTest test`

Expected: FAIL because the classes do not exist.

- [ ] **Step 3: Implement stores and wire the window**

On startup, `PreferencesStore.load()` restores mode, path, limit, action, and exclusions. If the file is missing, keep current defaults.

When a scan or update finishes, save preferences, append history, and write the history log.

Add footer buttons:

- `Historial` opens a dialog with the saved records. Selecting one loads that log into `LogView`.
- `Abrir datos` opens `AppPaths.dataDir()`.
- `Cuarentena` opens `AppPaths.quarantineDir()`, creating it first.

When a scan ends and the window is not focused, call:

```java
if (SystemTray.isSupported()) {
    // show a TrayIcon message: "Escaneo terminado" and the run status text
}
```

If the tray is unavailable, leave the status label as the only notice. Do not fail the scan.

- [ ] **Step 4: Run tests and a manual restart**

Run: `mvn -q test`

Then launch the app, change the limit, close, and reopen.

Expected: the limit and the last path are restored. `Historial` shows the scan just completed.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/clamavgui/AppPaths.java src/main/java/clamavgui/PreferencesStore.java src/main/java/clamavgui/ScanHistory.java src/main/java/clamavgui/ScanLog.java src/main/java/clamavgui/MainFrame.java src/test/java/clamavgui/PreferencesStoreTest.java src/test/java/clamavgui/ScanHistoryTest.java
git commit -m "feat: remember options and keep a scan history"
```

Skip this step unless the user asked to commit.

---

### Task 9: Version bump and README for phases 1 and 2

**Files:**
- Modify: `pom.xml`
- Modify: `src/main/java/clamavgui/MainFrame.java`
- Modify: `README.md`

**Interfaces:**
- Consumes: finished behavior from Tasks 1-8
- Produces: version `3.2.0` in `pom.xml` and in the About dialog

- [ ] **Step 1: Update version strings**

Set `<version>3.2.0</version>`. About dialog text starts with `ClamAV GUI 3.2`.

- [ ] **Step 2: Update README**

Document:

- `Solo informar`, `Mover a cuarentena`, `Eliminar`
- exclusiones, one per line, `dir:` prefix
- drag and drop
- history and data folders
- stale signatures older than 7 days block the scan until **Actualizar firmas**
- data directories already listed, plus `quarantine`, `history`, and `preferences.properties`

- [ ] **Step 3: Run the full test suite**

Run: `mvn -q test`

Expected: PASS

- [ ] **Step 4: Commit**

```bash
git add pom.xml README.md src/main/java/clamavgui/MainFrame.java
git commit -m "docs: describe ClamAV GUI 3.2 usage"
```

Skip this step unless the user asked to commit.

---

### Task 10: jpackage installers

**Files:**
- Create: `scripts/package-app.sh`
- Create: `scripts/package-app.ps1`
- Modify: `README.md`
- Modify: `pom.xml` version to `3.3.0` after the scripts work

**Interfaces:**
- Consumes: `target/clamav-gui.jar` and the JDK 21 `jpackage` tool
- Produces: a platform package under `target/dist/`

- [ ] **Step 1: Write the macOS and Linux script**

`scripts/package-app.sh`:

```bash
#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
mvn -q -DskipTests package
rm -rf target/dist
mkdir -p target/dist
TYPE="app-image"
if [[ "$(uname -s)" == "Darwin" ]]; then
  TYPE="dmg"
elif [[ "$(uname -s)" == "Linux" ]]; then
  TYPE="deb"
fi
jpackage \
  --type "$TYPE" \
  --name "ClamAV GUI" \
  --app-version 3.3.0 \
  --input target \
  --main-jar clamav-gui.jar \
  --main-class clamavgui.App \
  --dest target/dist
```

- [ ] **Step 2: Write the Windows script**

`scripts/package-app.ps1` runs `mvn -q -DskipTests package` and:

```powershell
jpackage --type exe --name "ClamAV GUI" --app-version 3.3.0 --input target --main-jar clamav-gui.jar --main-class clamavgui.App --dest target/dist --win-shortcut
```

- [ ] **Step 3: Build on this Mac**

Run: `chmod +x scripts/package-app.sh && scripts/package-app.sh`

Expected: `target/dist` contains a `.dmg`. Open it and launch **ClamAV GUI**. The window must find the Homebrew `clamscan`.

- [ ] **Step 4: Document the packages**

README section `Paquetes` says the scripts create the installer for the current system, ClamAV must already be installed, and `target/dist` is the output. Add `target/` stays ignored.

- [ ] **Step 5: Commit**

```bash
git add scripts/package-app.sh scripts/package-app.ps1 README.md pom.xml src/main/java/clamavgui/MainFrame.java
git commit -m "build: add jpackage scripts for desktop installs"
```

Skip this step unless the user asked to commit.

---

### Task 11: Scheduled scan

**Files:**
- Create: `src/main/java/clamavgui/ScheduleStore.java`
- Create: `src/test/java/clamavgui/ScheduleStoreTest.java`
- Modify: `src/main/java/clamavgui/App.java`
- Modify: `src/main/java/clamavgui/MainFrame.java`
- Modify: `src/main/java/clamavgui/AppPaths.java`

**Interfaces:**
- Produces:
  - `AppPaths.scheduleFile()` → `dataDir()/schedule.properties`
  - `record ScanSchedule(boolean enabled, String target, String dailyTime)`
  - `ScanSchedule.dailyTime` uses `HH:mm`
  - `App.main` accepts `--scan <path>` and runs one scan without opening the window only when that flag is present. Without flags, the window opens as today.
  - The window gets `Programar` with a target and a daily time. Saving writes the properties file. The running window checks the clock once a minute and starts the saved scan if the current `HH:mm` matches and that minute has not already run.

This phase does not install a system service. A scheduled scan runs only while the application is open. The README must say that.

- [ ] **Step 1: Write the failing test**

```java
@Test
void rejectsATimeThatIsNotHourAndMinute(@TempDir Path temp) {
    ScheduleStore store = new ScheduleStore(temp.resolve("schedule.properties"));
    assertThrows(IllegalArgumentException.class,
            () -> store.save(new ScanSchedule(true, temp.toString(), "25:00")));
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -Dtest=ScheduleStoreTest test`

Expected: FAIL because `ScheduleStore` does not exist.

- [ ] **Step 3: Implement schedule storage and the once-a-minute check**

Use `javax.swing.Timer` with a 60_000 ms delay. Compare `LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))` with the saved time. Keep `lastRunDate` in memory so the same minute does not start two scans.

`--scan` is for a later system scheduler. Document the command, do not register launchd, Task Scheduler, or cron automatically.

- [ ] **Step 4: Run tests**

Run: `mvn -q test`

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add src/main/java/clamavgui/ScheduleStore.java src/main/java/clamavgui/App.java src/main/java/clamavgui/MainFrame.java src/main/java/clamavgui/AppPaths.java src/test/java/clamavgui/ScheduleStoreTest.java README.md
git commit -m "feat: run a saved daily scan while the app is open"
```

Skip this step unless the user asked to commit.

---

### Task 12: Optional clamdscan

**Files:**
- Modify: `src/main/java/clamavgui/ClamAvLocator.java`
- Modify: `src/main/java/clamavgui/ClamCommands.java`
- Modify: `src/main/java/clamavgui/MainFrame.java`
- Modify: `src/test/java/clamavgui/ClamCommandsTest.java`

**Interfaces:**
- Consumes: `ClamAvLocator.find()`
- Produces: `Tools` gains `Path clamdscan`, nullable. If `clamdscan` exists, the window shows a checkbox `Usar clamd si está disponible`, off by default. When checked, the scan command starts with `clamdscan` and still passes `--` and the targets. If `clamdscan` is missing, the checkbox stays hidden and scans keep using `clamscan`.

- [ ] **Step 1: Write the failing test**

```java
@Test
void clamdScanStillSeparatesOptionsFromTargets() throws Exception {
    Path target = Files.writeString(temp.resolve("sample.txt"), "ok");
    List<String> command = ClamCommands.clamdScan(temp.resolve("clamdscan"), List.of(target));
    assertEquals(temp.resolve("clamdscan").toString(), command.get(0));
    assertEquals("--", command.get(command.size() - 2));
    assertEquals(target.toAbsolutePath().toString(), command.get(command.size() - 1));
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -Dtest=ClamCommandsTest#clamdScanStillSeparatesOptionsFromTargets test`

Expected: FAIL because `clamdScan` does not exist.

- [ ] **Step 3: Implement locator and command**

Search for `clamdscan` in the same directories as `clamscan`. Do not start `clamd` from the GUI. If the daemon is not running, show the `clamdscan` error in the log and leave the status as `El escaneo terminó con errores`.

- [ ] **Step 4: Run tests**

Run: `mvn -q test`

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add src/main/java/clamavgui/ClamAvLocator.java src/main/java/clamavgui/ClamCommands.java src/main/java/clamavgui/MainFrame.java src/test/java/clamavgui/ClamCommandsTest.java
git commit -m "feat: optionally scan through clamdscan"
```

Skip this step unless the user asked to commit.

---

### Task 13: Missing-engine guidance

**Files:**
- Modify: `src/main/java/clamavgui/MainFrame.java`
- Modify: `README.md`

**Interfaces:**
- Consumes: `ClamAvLocator.find()`
- Produces: when ClamAV is missing, the status stays `Instala ClamAV para escanear` and a button `Cómo instalar ClamAV` opens `https://www.clamav.net/downloads`.

- [ ] **Step 1: Add the button**

Show `Cómo instalar ClamAV` only when `tools == null`. The click uses `Desktop.getDesktop().browse(URI.create("https://www.clamav.net/downloads"))`.

- [ ] **Step 2: Document the limit**

README states that the installer and the app do not download ClamAV. The user installs the official package, then opens ClamAV GUI.

- [ ] **Step 3: Verify**

Temporarily rename nothing on the real machine. Unit-test is unnecessary for the button. Launch with `PATH` that cannot see `clamscan` only in a manual check if a second environment is available. Otherwise confirm the button is hidden when `clamscan` is found.

- [ ] **Step 4: Commit**

```bash
git add src/main/java/clamavgui/MainFrame.java README.md
git commit -m "feat: link to the official ClamAV download when the engine is missing"
```

Skip this step unless the user asked to commit.

---

### Task 14: YARA rules

**Files:**
- Modify: `src/main/java/clamavgui/AppPaths.java`
- Create: `src/main/java/clamavgui/YaraRules.java`
- Create: `src/test/java/clamavgui/YaraRulesTest.java`
- Modify: `src/main/java/clamavgui/ClamCommands.java`
- Modify: `src/main/java/clamavgui/MainFrame.java`

**Interfaces:**
- Produces:
  - `AppPaths.rulesDir()` → `dataDir()/rules`
  - `YaraRules.present(Path rulesDir)` is true when the directory contains at least one `.yar` or `.yara` file
  - When rules are present, `ClamCommands.scan` adds a second `--database=` pointing at `rulesDir`, after the official database argument
  - The window shows `Reglas YARA listas` or `Sin reglas YARA` and a button `Abrir reglas` that creates the directory and opens it

- [ ] **Step 1: Write the failing test**

```java
@Test
void detectsYaraFilesAndIgnoresOtherFiles(@TempDir Path temp) throws Exception {
    Path rules = Files.createDirectory(temp.resolve("rules"));
    Files.writeString(rules.resolve("notes.txt"), "no");
    assertFalse(YaraRules.present(rules));
    Files.writeString(rules.resolve("local.yar"), "rule local { condition: false }");
    assertTrue(YaraRules.present(rules));
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -Dtest=YaraRulesTest test`

Expected: FAIL because `YaraRules` does not exist.

- [ ] **Step 3: Load the rules directory during scans**

Create the directory on startup. Add the second `--database=` only when `YaraRules.present` is true. Cover that argument in `ClamCommandsTest`. Do not download third-party rule packs.

- [ ] **Step 4: Run tests**

Run: `mvn -q test`

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add src/main/java/clamavgui/AppPaths.java src/main/java/clamavgui/YaraRules.java src/main/java/clamavgui/ClamCommands.java src/main/java/clamavgui/MainFrame.java src/test/java/clamavgui/YaraRulesTest.java src/test/java/clamavgui/ClamCommandsTest.java
git commit -m "feat: load local YARA rules during scans"
```

Skip this step unless the user asked to commit.

---

### Task 15: Fangfrisch unofficial signatures

**Files:**
- Modify: `src/main/java/clamavgui/ClamAvLocator.java`
- Modify: `src/main/java/clamavgui/AppPaths.java`
- Create: `src/main/java/clamavgui/FangfrischSetup.java`
- Create: `src/test/java/clamavgui/FangfrischSetupTest.java`
- Modify: `src/main/java/clamavgui/ClamCommands.java`
- Modify: `src/main/java/clamavgui/MainFrame.java`

**Interfaces:**
- Produces:
  - `ClamAvLocator.findFangfrisch()` returns the `fangfrisch` executable when it is on `PATH` or in the same search directories as `clamscan`
  - `AppPaths.unofficialDir()` → `dataDir()/unofficial`
  - `AppPaths.fangfrischConfig()` → `dataDir()/fangfrisch.conf`
  - `FangfrischSetup.ensureConfig()` writes the config only when missing
  - `ClamCommands.fangfrischUpdate(Path fangfrisch, Path config)` returns `fangfrisch`, `--config`, absolute config path, `refresh`
  - When the unofficial directory contains `.ndb`, `.hdb`, `.ldb`, `.yar`, or `.yara` files, scans add `--database=` for that directory

Config written by the app:

```ini
[DEFAULT]
db_url = sqlite:///<dataDir>/fangfrisch.sqlite
local_directory = <unofficialDir>
max_size = 10MB

[sanesecurity]
enabled = yes

[urlhaus]
enabled = no
```

`urlhaus` stays disabled until the user adds an `auth_key`. The window shows the button `Actualizar firmas extra` only when Fangfrisch is installed. The README states that Sanesecurity signatures may be used but not copied or resold without permission, and that extra signatures can increase false positives.

- [ ] **Step 1: Write the failing test**

```java
@Test
void writesConfigOnceAndKeepsUrlhausDisabled(@TempDir Path temp) throws Exception {
    Path config = FangfrischSetup.ensureConfig(temp);
    String first = Files.readString(config);
    Files.writeString(config, first + "\n# keep\n");
    FangfrischSetup.ensureConfig(temp);
    String second = Files.readString(config);
    assertTrue(first.contains("[sanesecurity]"));
    assertTrue(first.contains("enabled = yes"));
    assertTrue(first.contains("[urlhaus]"));
    assertTrue(first.contains("enabled = no"));
    assertTrue(second.contains("# keep"));
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -Dtest=FangfrischSetupTest test`

Expected: FAIL because `FangfrischSetup` does not exist.

- [ ] **Step 3: Run the updater from the window**

`Actualizar firmas extra` runs the Fangfrisch command through `ProcessSession`, shows the output in the log, and refreshes signature status. A missing Fangfrisch install hides the button. Do not install Fangfrisch.

- [ ] **Step 4: Run tests**

Run: `mvn -q test`

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add src/main/java/clamavgui/ClamAvLocator.java src/main/java/clamavgui/AppPaths.java src/main/java/clamavgui/FangfrischSetup.java src/main/java/clamavgui/ClamCommands.java src/main/java/clamavgui/MainFrame.java src/test/java/clamavgui/FangfrischSetupTest.java README.md
git commit -m "feat: update optional unofficial signatures with Fangfrisch"
```

Skip this step unless the user asked to commit.

---

### Task 16: CIRCL hash context for detections

**Files:**
- Create: `src/main/java/clamavgui/FileHash.java`
- Create: `src/main/java/clamavgui/HashLookup.java`
- Create: `src/test/java/clamavgui/FileHashTest.java`
- Create: `src/test/java/clamavgui/HashLookupTest.java`
- Modify: `src/main/java/clamavgui/MainFrame.java`

**Interfaces:**
- Produces:
  - `FileHash.sha256(Path file)` returns lowercase hex
  - `HashLookup.lookup(String sha256)` calls `GET https://hashlookup.circl.lu/lookup/sha256/<SHA256>` with header `Accept: application/json`
  - HTTP 200 returns `KnownFile(fileName, source, trust)`
  - HTTP 404 returns empty
  - Any other failure returns empty and does not fail the scan
  - The threat table gains a column `Contexto`. A hit shows `Conocido: <FileName>`. A miss shows `Sin coincidencia`.

Look up only files already reported as threats, and only after the scan finishes. Do not hash the whole scan target. The About dialog includes `Contexto de hashes: CIRCL hashlookup, https://www.circl.lu/services/hashlookup/`.

- [ ] **Step 1: Write the failing tests**

```java
@Test
void sha256IsStableForKnownBytes(@TempDir Path temp) throws Exception {
    Path file = Files.writeString(temp.resolve("sample.txt"), "abc");
    assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", FileHash.sha256(file));
}
```

`HashLookupTest` uses a local `HttpServer` on an ephemeral port. Inject the base URL into `HashLookup`. One handler returns 200 with `{"FileName":"known.bin","source":"test","hashlookup:trust":80}`. Another returns 404. Assert the hit and the miss. Do not call the real CIRCL service from the unit test.

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn -q -Dtest=FileHashTest,HashLookupTest test`

Expected: FAIL because the classes do not exist.

- [ ] **Step 3: Fill the context column off the Swing thread**

After threats are listed, a worker hashes each existing file and queries CIRCL. If the file was moved to quarantine, hash the stored file. Update the table on the Swing thread.

- [ ] **Step 4: Run tests**

Run: `mvn -q test`

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add src/main/java/clamavgui/FileHash.java src/main/java/clamavgui/HashLookup.java src/main/java/clamavgui/MainFrame.java src/test/java/clamavgui/FileHashTest.java src/test/java/clamavgui/HashLookupTest.java
git commit -m "feat: show CIRCL known-file context for detections"
```

Skip this step unless the user asked to commit.

---

### Task 17: Folder watch

**Files:**
- Create: `src/main/java/clamavgui/FolderWatch.java`
- Create: `src/test/java/clamavgui/FolderWatchTest.java`
- Modify: `src/main/java/clamavgui/MainFrame.java`

**Interfaces:**
- Produces: `FolderWatch` uses `java.nio.file.WatchService` on one directory, not recursive. A created or modified regular file is reported to a callback. The window has `Vigilar carpeta` and `Dejar de vigilar`. A detected file starts a scan of that file only when no other scan is running. If a scan is running, the path waits in a queue.
- The status text for this mode is `Vigilando <ruta>`. The README says this scan happens after the file is written.

- [ ] **Step 1: Write the failing test**

```java
@Test
void reportsANewFile(@TempDir Path temp) throws Exception {
    List<Path> seen = new CopyOnWriteArrayList<>();
    try (FolderWatch watch = FolderWatch.start(temp, seen::add)) {
        Path created = Files.writeString(temp.resolve("drop.txt"), "data");
        long deadline = System.currentTimeMillis() + 5000;
        while (seen.isEmpty() && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        assertTrue(seen.stream().anyMatch(path -> path.getFileName().equals(created.getFileName())));
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -Dtest=FolderWatchTest test`

Expected: FAIL because `FolderWatch` does not exist.

- [ ] **Step 3: Implement the watcher and the window buttons**

Ignore directories and the application's own log writes. Stop the watch thread when the window closes.

- [ ] **Step 4: Run tests**

Run: `mvn -q test`

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add src/main/java/clamavgui/FolderWatch.java src/main/java/clamavgui/MainFrame.java src/test/java/clamavgui/FolderWatchTest.java README.md
git commit -m "feat: watch one folder and scan new files"
```

Skip this step unless the user asked to commit.

---

### Task 18: Linux on-access status

**Files:**
- Modify: `src/main/java/clamavgui/ClamAvLocator.java`
- Create: `src/main/java/clamavgui/OnAccessStatus.java`
- Create: `src/test/java/clamavgui/OnAccessStatusTest.java`
- Modify: `src/main/java/clamavgui/MainFrame.java`
- Modify: `README.md`

**Interfaces:**
- Produces:
  - On Linux, `ClamAvLocator` also finds `clamd` and `clamonacc`
  - `OnAccessStatus.describe(boolean linux, boolean clamdFound, boolean clamonaccFound, boolean clamdRunning)` returns one of:
    - `Protección al abrir archivos: solo Linux`
    - `Protección al abrir archivos: falta clamd o clamonacc`
    - `Protección al abrir archivos: clamd no está en ejecución`
    - `Protección al abrir archivos: componentes encontrados`
  - The window shows that sentence. It does not start `clamd` or `clamonacc`.
  - README includes the Linux setup facts: `clamonacc` needs root, `OnAccessIncludePath`, and must not watch `/`.

`clamdRunning` is true when a local TCP connection to `127.0.0.1:3310` succeeds, or when a Unix socket path from `CLAMD_SOCKET` accepts a connection. If neither check can run, return false.

- [ ] **Step 1: Write the failing test**

```java
@Test
void describesNonLinuxAndMissingDaemon() {
    assertEquals("Protección al abrir archivos: solo Linux",
            OnAccessStatus.describe(false, true, true, true));
    assertEquals("Protección al abrir archivos: clamd no está en ejecución",
            OnAccessStatus.describe(true, true, true, false));
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -Dtest=OnAccessStatusTest test`

Expected: FAIL because `OnAccessStatus` does not exist.

- [ ] **Step 3: Show the status in the window**

Refresh it with the rest of the environment status. Do not request administrator rights.

- [ ] **Step 4: Run tests**

Run: `mvn -q test`

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add src/main/java/clamavgui/ClamAvLocator.java src/main/java/clamavgui/OnAccessStatus.java src/main/java/clamavgui/MainFrame.java src/test/java/clamavgui/OnAccessStatusTest.java README.md
git commit -m "feat: show Linux on-access component status"
```

Skip this step unless the user asked to commit.

---

### Task 19: Optional Linux checks

**Files:**
- Modify: `src/main/java/clamavgui/ClamAvLocator.java`
- Create: `src/main/java/clamavgui/HostChecks.java`
- Create: `src/test/java/clamavgui/HostChecksTest.java`
- Modify: `src/main/java/clamavgui/MainFrame.java`

**Interfaces:**
- Produces:
  - `HostChecks.command(String tool, Path executable)` returns:
    - rkhunter: `rkhunter --check --sk --nocolors`
    - lynis: `lynis audit system --quick`
  - Buttons `Buscar rootkits` and `Auditar sistema` appear only on Linux and only when the matching executable exists
  - Output goes to the same log pane. These checks do not use the threat table.

- [ ] **Step 1: Write the failing test**

```java
@Test
void buildsReadOnlyCheckCommands() {
    Path rkhunter = Path.of("/usr/bin/rkhunter");
    Path lynis = Path.of("/usr/bin/lynis");
    assertEquals(List.of("/usr/bin/rkhunter", "--check", "--sk", "--nocolors"),
            HostChecks.command("rkhunter", rkhunter));
    assertEquals(List.of("/usr/bin/lynis", "audit", "system", "--quick"),
            HostChecks.command("lynis", lynis));
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -Dtest=HostChecksTest test`

Expected: FAIL because `HostChecks` does not exist.

- [ ] **Step 3: Add the buttons**

Run the command through `ProcessSession`. Do not install the tools. On macOS and Windows the buttons stay hidden.

- [ ] **Step 4: Run tests**

Run: `mvn -q test`

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add src/main/java/clamavgui/ClamAvLocator.java src/main/java/clamavgui/HostChecks.java src/main/java/clamavgui/MainFrame.java src/test/java/clamavgui/HostChecksTest.java
git commit -m "feat: run optional Linux rootkit and audit checks"
```

Skip this step unless the user asked to commit.

---

### Task 20: GPL-3.0 license and suite README

**Files:**
- Modify: `LICENSE`
- Modify: `README.md`
- Modify: `pom.xml`
- Modify: `src/main/java/clamavgui/MainFrame.java`

**Interfaces:**
- Produces: `LICENSE` contains the GNU GPL version 3 text. README says the interface is GPL-3.0 and names ClamAV, Fangfrisch, YARA, CIRCL hashlookup, rkhunter, and Lynis with their roles. Version becomes `3.4.0`. About dialog starts with `ClamAV GUI 3.4`.

- [ ] **Step 1: Replace the license**

Download the GPL-3.0 text from `https://www.gnu.org/licenses/gpl-3.0.txt` and save it as `LICENSE`. Keep a copyright line `Copyright (c) 2024-2026 David Carreres Gómez` above the license text.

- [ ] **Step 2: Update README and version**

Document YARA rules folder, Fangfrisch, hash context, folder watch, Linux on-access status, and optional Linux checks. State that the suite does not replace the protection built into the operating system, and that it does not download external engines.

- [ ] **Step 3: Run tests**

Run: `mvn -q test`

Expected: PASS

- [ ] **Step 4: Commit**

```bash
git add LICENSE README.md pom.xml src/main/java/clamavgui/MainFrame.java
git commit -m "docs: license the suite under GPL-3.0"
```

Skip this step unless the user asked to commit.

---

## Out of scope

- Bundling or downloading ClamAV, Fangfrisch, YARA, rkhunter, or Lynis.
- Starting `clamd` or `clamonacc` from the application.
- Watching the whole filesystem.
- Blocking file access on Windows or macOS.
- Suricata, Snort, firewall control, and process behavior monitoring.
- Registering launchd, Windows Task Scheduler, or cron.
- Changing the repository visibility. Publishing stays a separate user decision after the code is committed and pushed.

## Self-review

- Threat list: Task 2 and Task 5.
- Quarantine: Task 3 and Task 5.
- Infected-only log: Task 1.
- Exclusions: Task 6.
- Signature date and version: Task 4.
- Drag and drop: Task 7.
- History: Task 8.
- Remember last path and options: Task 8.
- Finish notification: Task 8.
- Several targets: Task 7.
- Open data, signatures are inside the data directory, quarantine folder: Task 8.
- `jpackage`: Task 10.
- Scheduled scan: Task 11.
- `clamd`: Task 12.
- Installer that downloads ClamAV: rejected in Task 13; the app links to the official download instead.
- YARA rules: Task 14.
- Fangfrisch: Task 15.
- CIRCL hash context: Task 16.
- Folder watch: Task 17.
- Linux on-access status: Task 18.
- rkhunter and Lynis: Task 19.
- GPL-3.0: Task 20.
