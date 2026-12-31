# Sidebar, Firewall Ports, and Languages Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Reorganizar ClamAV GUI en una barra lateral, controlar las reglas de entrada del cortafuegos de este equipo y dejar la aplicación en español, inglés, alemán y serbio latino.

**Architecture:** Los textos visibles salen de `Messages` y de un archivo de recursos por idioma. `MainFrame` solo cambia de sección. Cada sistema tiene un `FirewallBackend` que construye argumentos separados y analiza una salida de ejemplo en las pruebas. La escritura pide confirmación y elevación; las pruebas no modifican el cortafuegos real.

**Tech Stack:** Java 21, Maven, Swing, FlatLaf 3.8, JUnit 5.11.4, `netsh`, `pfctl`, `ufw`, `firewall-cmd`.

## Global Constraints

- Java 21 o posterior. No bajar `maven.compiler.release`.
- No invocar `cmd.exe`, `bash` ni concatenar rutas o nombres de regla en una sola cadena de shell.
- Los argumentos de `netsh`, `pfctl`, `ufw`, `firewall-cmd`, `osascript` y `pkexec` van separados en `ProcessBuilder`.
- El nombre que escribe el usuario se valida y se pasa como argumento. No se interpola en un script.
- Solo reglas de entrada. No apagar el cortafuegos. No tocar reglas de salida.
- No añadir ni borrar una regla real del cortafuegos durante el desarrollo, salvo petición expresa.
- Leer `pfctl` en este Mac devolvió `Permission denied` sin administrador. Esa respuesta es «lectura sin permiso», no una lista vacía.
- En macOS, un ancla solo filtra tráfico si el conjunto de reglas activo la referencia. Activar el ancla de la aplicación debe conservar cada regla ya cargada. Si no se pueden leer esas reglas, no se cambia `pf`.
- Idiomas: `es`, `en`, `de`, `sr-Latn`. Sin idioma guardado, el idioma del sistema se usa si es uno de esos cuatro; un sistema en serbio abre en serbio latino; cualquier otro empieza en español.
- El README y el instalador siguen en español.
- No hacer commit salvo que el usuario lo pida.
- Comando de prueba: `mvn -q test`.
- PATH de compilación: `/opt/homebrew/opt/openjdk@21/bin:/opt/homebrew/bin`.
- Trabajar en el árbol actual de la rama `suite`. No crear un worktree desde `HEAD`: el trabajo anterior sigue sin commit.

---

### Task 1: Language selection and message loading

**Files:**
- Modify: `src/main/java/clamavgui/AppPaths.java`
- Create: `src/main/java/clamavgui/AppLanguage.java`
- Create: `src/main/java/clamavgui/LanguageStore.java`
- Create: `src/main/java/clamavgui/Messages.java`
- Create: `src/main/resources/clamavgui/messages_es.properties`
- Create: `src/main/resources/clamavgui/messages_en.properties`
- Create: `src/main/resources/clamavgui/messages_de.properties`
- Create: `src/main/resources/clamavgui/messages_sr_Latn.properties`
- Create: `src/test/java/clamavgui/LanguageStoreTest.java`
- Create: `src/test/java/clamavgui/MessagesTest.java`

**Interfaces:**
- Produces:
  - `AppPaths.languageFile()` → `dataDir()/language.properties`
  - `enum AppLanguage { ES, EN, DE, SR_LATN }` with `tag()`, `nativeName()`, and `Locale locale()`
  - `LanguageStore.resolve(Locale system, String savedTag)` 
  - `LanguageStore.load()` / `save(AppLanguage)`
  - `Messages.install(AppLanguage)` and `Messages.get(String key)`

- [ ] **Step 1: Write the failing tests**

```java
@Test
void savedLanguageWinsOverSystemLocale(@TempDir Path temp) throws Exception {
    Path file = temp.resolve("language.properties");
    LanguageStore store = new LanguageStore(file);
    store.save(AppLanguage.DE);
    assertEquals(AppLanguage.DE, store.loadOrResolve(Locale.forLanguageTag("es")));
}

@Test
void systemGermanFrenchAndSerbianResolveAsSpecified() {
    assertEquals(AppLanguage.DE, LanguageStore.resolve(Locale.GERMAN, null));
    assertEquals(AppLanguage.ES, LanguageStore.resolve(Locale.FRENCH, null));
    assertEquals(AppLanguage.SR_LATN, LanguageStore.resolve(Locale.forLanguageTag("sr"), null));
    assertEquals(AppLanguage.SR_LATN, LanguageStore.resolve(Locale.forLanguageTag("sr-RS"), null));
}

@Test
void everyLanguageFileHasTheSameNonEmptyKeys() throws Exception {
    Messages.install(AppLanguage.ES);
    assertEquals("Idioma", Messages.get("settings.language"));
    Messages.assertCompleteCatalogs();
}
```

- [ ] **Step 2: Run the tests and confirm they fail**

Run: `mvn -q -Dtest=LanguageStoreTest,MessagesTest test`
Expected: FAIL because the classes do not exist.

- [ ] **Step 3: Implement the loader and the four resource files**

`AppLanguage` tags: `es`, `en`, `de`, `sr-Latn`. Native names: `Español`, `English`, `Deutsch`, `Srpski`.

`LanguageStore.resolve`:
- If `savedTag` matches one of the four tags, return that language.
- Otherwise use `system.getLanguage()`: `es`, `en`, `de`, `sr` map to those languages.
- Any other language returns `ES`.

`Messages` loads `/clamavgui/messages_<tag>.properties` with UTF-8. A missing key throws `IllegalStateException`.

Each properties file starts with this key, translated:

```properties
settings.language=Idioma
```

English: `Language`. German: `Sprache`. Serbian Latin: `Jezik`.

- [ ] **Step 4: Run the tests and confirm they pass**

Run: `mvn -q -Dtest=LanguageStoreTest,MessagesTest test`
Expected: PASS

- [ ] **Step 5: Commit**

Skip unless the user asked to commit.

---

### Task 2: Move current application text into Spanish resources

**Files:**
- Modify: `src/main/resources/clamavgui/messages_es.properties`
- Modify: `src/main/java/clamavgui/MainFrame.java`
- Modify: `src/main/java/clamavgui/App.java`
- Modify: `src/main/java/clamavgui/OnAccessStatus.java`
- Modify: `src/main/java/clamavgui/ScanSummary.java`
- Modify: any other class that currently returns a Spanish user-visible sentence
- Test: `src/test/java/clamavgui/MessagesTest.java`
- Test: existing tests that assert Spanish UI or status sentences

**Interfaces:**
- Consumes: `Messages.install`, `Messages.get`, `LanguageStore`
- Produces: every user-visible sentence currently hard-coded in Java is loaded from `messages_es.properties`

- [ ] **Step 1: Add a failing completeness check**

Add a test that installs Spanish and asserts these current sentences still resolve:

```java
assertEquals("Escanear", Messages.get("scan.start"));
assertEquals("Falta la ruta tras --scan", Messages.get("cli.missingScanPath"));
assertEquals("Sin amenazas", Messages.get("scan.clean"));
assertEquals("No se analizó ningún archivo", Messages.get("scan.noFiles"));
```

- [ ] **Step 2: Run it and confirm it fails**

Run: `mvn -q -Dtest=MessagesTest test`
Expected: FAIL with missing keys.

- [ ] **Step 3: Move the strings**

At startup, `App.main` loads the saved language and calls `Messages.install` before creating the window or printing `--scan` messages.

Replace user-visible literals in `MainFrame`, `App`, `OnAccessStatus`, and `ScanSummary` with `Messages.get`. Keep file names, paths, ClamAV output, and firewall output unchanged.

Keys use dotted names. The Spanish value must stay exactly the sentence the UI shows today, including:
- `Falta la ruta tras --scan`
- `ClamAV no está instalado`
- `Sin amenazas`
- `Se encontraron amenazas`
- `No se analizó ningún archivo`
- confirmation texts for quarantine and delete

Update tests that construct these sentences so they still pass with Spanish installed. `App.main` and tests that need messages must install a language first.

- [ ] **Step 4: Run the full suite**

Run: `mvn -q test`
Expected: PASS

- [ ] **Step 5: Commit**

Skip unless the user asked to commit.

---

### Task 3: English, German, and Serbian catalogs

**Files:**
- Modify: `src/main/resources/clamavgui/messages_en.properties`
- Modify: `src/main/resources/clamavgui/messages_de.properties`
- Modify: `src/main/resources/clamavgui/messages_sr_Latn.properties`
- Test: `src/test/java/clamavgui/MessagesTest.java`

**Interfaces:**
- Consumes: the Spanish key set from Task 2
- Produces: the same keys in the other three catalogs, none empty

- [ ] **Step 1: Extend the catalog test**

```java
@Test
void catalogsStayAlignedAndTranslated() throws Exception {
    Messages.assertCompleteCatalogs();
    Messages.install(AppLanguage.EN);
    assertEquals("Scan", Messages.get("scan.start"));
    Messages.install(AppLanguage.DE);
    assertEquals("Prüfen", Messages.get("scan.start"));
    Messages.install(AppLanguage.SR_LATN);
    assertEquals("Skeniraj", Messages.get("scan.start"));
}
```

If a later task adds keys, this test fails until all four files contain them.

- [ ] **Step 2: Run it and confirm it fails**

Run: `mvn -q -Dtest=MessagesTest test`
Expected: FAIL because the other catalogs do not yet contain the Task 2 keys.

- [ ] **Step 3: Translate every Spanish key**

Write natural UI translations. Do not leave Spanish text in the English, German, or Serbian files. Serbian uses Latin script only.

- [ ] **Step 4: Run the catalog test and the full suite**

Run: `mvn -q test`
Expected: PASS

- [ ] **Step 5: Commit**

Skip unless the user asked to commit.

---

### Task 4: Sidebar sections

**Files:**
- Modify: `src/main/java/clamavgui/MainFrame.java`
- Modify: the four `messages_*.properties` files
- Create: `src/test/java/clamavgui/SectionCatalogTest.java`

**Interfaces:**
- Produces: `enum AppSection { SCAN, QUARANTINE, PORTS, PROTECTION, SETTINGS }`
- The window opens on `SCAN`
- Ports may show a placeholder sentence until Task 10

- [ ] **Step 1: Write the failing section test**

```java
@Test
void sidebarSectionsHaveStableIds() {
    assertEquals(List.of("scan", "quarantine", "ports", "protection", "settings"),
            AppSection.ids());
}
```

- [ ] **Step 2: Run it and confirm it fails**

Run: `mvn -q -Dtest=SectionCatalogTest test`
Expected: FAIL because `AppSection` does not exist.

- [ ] **Step 3: Rebuild the window layout**

Keep the current colors and fonts.

Structure:
- Header stays visible: app name and engine status.
- Left sidebar lists the five sections. The active section is marked.
- The work area shows only the selected section.
- Remove the old footer button row.

Section contents:
- Scan: destination, file limit, exclusions, action, Scan, Stop, threat table, log.
- Quarantine: the existing quarantine list, Restore, and Delete.
- Ports: placeholder text from `ports.pending` until Task 10.
- Protection: watch folder, stop watching, schedule, Linux on-access status, rootkit and audit buttons when those tools exist.
- Settings: language selector, signature update, extra signatures, YARA rules, open data, history, About.

The language selector lists `Español`, `English`, `Deutsch`, `Srpski`. Changing it saves the language, reinstalls `Messages`, and refreshes visible labels without restarting.

Add the new keys to all four catalogs.

- [ ] **Step 4: Run the full suite**

Run: `mvn -q test`
Expected: PASS

- [ ] **Step 5: Commit**

Skip unless the user asked to commit.

---

### Task 5: Port rule form validation

**Files:**
- Create: `src/main/java/clamavgui/FirewallRule.java`
- Create: `src/main/java/clamavgui/PortRuleForm.java`
- Create: `src/test/java/clamavgui/PortRuleFormTest.java`
- Modify: the four message catalogs

**Interfaces:**
- Produces:
  - `record FirewallRule(String name, int portFrom, int portTo, String protocol, String action, boolean removable)`
  - `protocol` is `TCP` or `UDP`
  - `action` is `ALLOW` or `BLOCK`
  - `PortRuleForm.parse(name, portFrom, portTo, protocol, action)` returns one rule, or two rules when protocol is `BOTH`
  - Invalid input throws `IllegalArgumentException`

- [ ] **Step 1: Write the failing tests**

```java
@Test
void rejectsEmptyNameAndBadPorts() {
    assertThrows(IllegalArgumentException.class, () -> PortRuleForm.parse(" ", "80", "80", "TCP", "ALLOW"));
    assertThrows(IllegalArgumentException.class, () -> PortRuleForm.parse("Web", "0", "0", "TCP", "ALLOW"));
    assertThrows(IllegalArgumentException.class, () -> PortRuleForm.parse("Web", "65536", "65536", "TCP", "ALLOW"));
    assertThrows(IllegalArgumentException.class, () -> PortRuleForm.parse("Web", "90", "80", "TCP", "ALLOW"));
}

@Test
void bothProtocolCreatesTcpAndUdp() {
    List<FirewallRule> rules = PortRuleForm.parse("Web", "80", "80", "BOTH", "ALLOW");
    assertEquals(2, rules.size());
    assertEquals("TCP", rules.get(0).protocol());
    assertEquals("UDP", rules.get(1).protocol());
}
```

- [ ] **Step 2: Run the tests and confirm they fail**

Run: `mvn -q -Dtest=PortRuleFormTest test`
Expected: FAIL because the classes do not exist.

- [ ] **Step 3: Implement validation**

Accept ports 1 through 65535. A single port is stored with `portFrom == portTo`. `BOTH` is a form value only; stored rules are `TCP` or `UDP`.

- [ ] **Step 4: Run the tests**

Run: `mvn -q -Dtest=PortRuleFormTest test`
Expected: PASS

- [ ] **Step 5: Commit**

Skip unless the user asked to commit.

---

### Task 6: Firewall backend contract and fake backend

**Files:**
- Create: `src/main/java/clamavgui/FirewallBackend.java`
- Create: `src/main/java/clamavgui/FirewallStatus.java`
- Create: `src/main/java/clamavgui/MemoryFirewall.java`
- Create: `src/test/java/clamavgui/MemoryFirewallTest.java`

**Interfaces:**
- Produces:

```java
interface FirewallBackend {
    FirewallStatus status();
    List<FirewallRule> listInbound() throws IOException;
    void add(FirewallRule rule) throws IOException;
    void remove(FirewallRule rule) throws IOException;
}
```

- `FirewallStatus` is `READY`, `DISABLED`, `MISSING`, or `NEEDS_ADMIN`
- `MemoryFirewall` starts `READY`, stores rules in memory, and can be told to fail the next write

- [ ] **Step 1: Write the failing test**

```java
@Test
void addAndRemoveUpdateTheListAndAFailedWriteKeepsTheOldList() throws Exception {
    MemoryFirewall firewall = new MemoryFirewall();
    FirewallRule rule = new FirewallRule("Web", 80, 80, "TCP", "ALLOW", true);
    firewall.add(rule);
    assertEquals(1, firewall.listInbound().size());
    firewall.failNextWrite();
    assertThrows(IOException.class, () -> firewall.remove(rule));
    assertEquals(1, firewall.listInbound().size());
    firewall.remove(rule);
    assertTrue(firewall.listInbound().isEmpty());
}
```

- [ ] **Step 2: Run it and confirm it fails**

Run: `mvn -q -Dtest=MemoryFirewallTest test`
Expected: FAIL

- [ ] **Step 3: Implement the contract and the memory backend**

- [ ] **Step 4: Run the test**

Run: `mvn -q -Dtest=MemoryFirewallTest test`
Expected: PASS

- [ ] **Step 5: Commit**

Skip unless the user asked to commit.

---

### Task 7: Windows firewall backend

**Files:**
- Create: `src/main/java/clamavgui/WindowsFirewall.java`
- Create: `src/test/java/clamavgui/WindowsFirewallTest.java`

**Interfaces:**
- Consumes: `FirewallBackend`, `FirewallRule`
- Produces:
  - Read command: `netsh advfirewall firewall show rule name=all dir=in`
  - Add command uses separate arguments: `netsh`, `advfirewall`, `firewall`, `add`, `rule`, `name=<name>`, `dir=in`, `action=allow|block`, `protocol=TCP|UDP`, `localport=<from>` or `localport=<from>-<to>`
  - Delete command: `netsh advfirewall firewall delete rule name=<name>`
  - Parser reads English labels and the Spanish labels `Nombre de regla`, `Dirección`, `Protocolo`, `Puerto local`, `Acción`

Fixture, one allow and one block:

```text
Rule Name:                            ClamAV GUI Web
----------------------------------------------------------------------
Enabled:                              Yes
Direction:                            In
Protocol:                             TCP
LocalPort:                            8080
Action:                               Allow

Rule Name:                            ClamAV GUI Block
----------------------------------------------------------------------
Enabled:                              Yes
Direction:                            In
Protocol:                             UDP
LocalPort:                            5353
Action:                               Block
```

- [ ] **Step 1: Write the failing parser and command tests**

Assert the fixture yields those two rules. Assert the add command contains `dir=in` and `localport=8000-8010` for a range, and that the rule name is its own argument.

- [ ] **Step 2: Run the test and confirm it fails**

Run: `mvn -q -Dtest=WindowsFirewallTest test`
Expected: FAIL

- [ ] **Step 3: Implement parser and command builders**

Ignore outbound rules if a fixture includes `Direction: Out`. Ignore rules whose `LocalPort` is `Any` or `RPC`, because the section lists port rules.

Do not execute `netsh` in the unit test. The live command runner is injected.

- [ ] **Step 4: Run the test**

Run: `mvn -q -Dtest=WindowsFirewallTest test`
Expected: PASS

- [ ] **Step 5: Commit**

Skip unless the user asked to commit.

---

### Task 8: macOS packet filter backend

**Files:**
- Create: `src/main/java/clamavgui/MacPacketFilter.java`
- Create: `src/test/java/clamavgui/MacPacketFilterTest.java`
- Modify: `src/main/java/clamavgui/AppPaths.java`

**Interfaces:**
- Consumes: `FirewallBackend`
- Produces:
  - Anchor name: `com.codeforusers.clamavgui`
  - `AppPaths.pfAnchorFile()` → `dataDir()/clamav-gui-pf.conf`
  - Read commands: `pfctl -s info` and `pfctl -a com.codeforusers.clamavgui -sr`, plus `pfctl -sr` for rules outside the anchor
  - Permission denied maps to `NEEDS_ADMIN`
  - `Status: Disabled` maps to `DISABLED`
  - Rules inside the app anchor are removable. Other inbound port rules are listed with `removable=false`

Fixture:

```text
pass in proto tcp from any to any port 8080
block in proto udp from any to any port 5353
pass in proto tcp from any to any port 9000:9002
```

- [ ] **Step 1: Write the failing tests**

Assert the fixture parses to allow TCP 8080, block UDP 5353, and allow TCP 9000-9002. Assert a rule that is not marked as belonging to the app anchor cannot be removed. Assert the write plan refuses to activate the anchor when the current rules dump is missing.

- [ ] **Step 2: Run the test and confirm it fails**

Run: `mvn -q -Dtest=MacPacketFilterTest test`
Expected: FAIL

- [ ] **Step 3: Implement parser, anchor file format, and activation plan**

App anchor lines use the same pf syntax as the fixture and include a comment with the rule name:

```text
# name=ClamAV GUI Web
pass in proto tcp from any to any port 8080
```

Activation plan, used only after confirmation and elevation:
1. Read the current main rules.
2. If any read fails, abort and change nothing.
3. Write the app anchor file.
4. Load a temporary main rules file that contains every previously read rule plus `anchor "com.codeforusers.clamavgui"`.
5. Load the anchor with `pfctl -a com.codeforusers.clamavgui -f <anchor file>`.

Do not edit `/etc/pf.conf`. Do not run the activation during unit tests. Do not enable pf if it is disabled.

- [ ] **Step 4: Run the test**

Run: `mvn -q -Dtest=MacPacketFilterTest test`
Expected: PASS

- [ ] **Step 5: Commit**

Skip unless the user asked to commit.

---

### Task 9: Linux firewall backend

**Files:**
- Create: `src/main/java/clamavgui/LinuxFirewall.java`
- Create: `src/test/java/clamavgui/LinuxFirewallTest.java`

**Interfaces:**
- Consumes: `FirewallBackend`
- Produces:
  - Prefer `ufw` when `ufw status` starts with `Status: active`
  - Otherwise use `firewalld` when `firewall-cmd --state` prints `running`
  - Otherwise status `MISSING`
  - ufw list command: `ufw status numbered`
  - ufw add allow: `ufw allow 8080/tcp` or `ufw allow 8000:8010/tcp`
  - ufw add block: `ufw deny 8080/tcp`
  - ufw delete: `ufw --force delete <number>` after re-reading the numbered list
  - firewalld list: `firewall-cmd --list-ports` and `firewall-cmd --list-rich-rules`
  - firewalld allow: `firewall-cmd --permanent --add-port=8080/tcp` then `firewall-cmd --reload`
  - firewalld block: a permanent rich rule `rule port port="8080" protocol="tcp" drop`, then reload
  - Skip ufw rows marked `(v6)` so each rule appears once

ufw fixture:

```text
Status: active

     To                         Action      From
     --                         ------      ----
[ 1] 22/tcp                     ALLOW IN    Anywhere
[ 2] 8080/tcp                   ALLOW IN    Anywhere
[ 3] 5353/udp                   DENY IN     Anywhere
[ 4] 22/tcp (v6)                ALLOW IN    Anywhere (v6)
```

firewalld fixtures:

```text
8080/tcp
```

```text
rule port port="5353" protocol="udp" drop
```

- [ ] **Step 1: Write the failing tests**

Assert the ufw fixture yields SSH allow, 8080 allow, and 5353 deny, and skips the IPv6 row. Assert firewalld fixtures yield one allow and one block. Assert a missing ufw and a stopped firewalld produce `MISSING`.

- [ ] **Step 2: Run the test and confirm it fails**

Run: `mvn -q -Dtest=LinuxFirewallTest test`
Expected: FAIL

- [ ] **Step 3: Implement detection, parsers, and command builders**

ufw and firewalld do not store the user's rule name. The displayed name is the port token, for example `8080/tcp`. Deletion uses the freshly read rule number or the exact port token, never a stale index.

Do not call `nft` or `iptables`. Do not run ufw or firewall-cmd in the unit tests.

- [ ] **Step 4: Run the test**

Run: `mvn -q -Dtest=LinuxFirewallTest test`
Expected: PASS

- [ ] **Step 5: Commit**

Skip unless the user asked to commit.

---

### Task 10: Ports section and elevation

**Files:**
- Create: `src/main/java/clamavgui/FirewallCommands.java`
- Create: `src/main/java/clamavgui/PrivilegeRunner.java`
- Create: `src/main/java/clamavgui/PortsPanel.java`
- Modify: `src/main/java/clamavgui/MainFrame.java`
- Modify: the four message catalogs
- Create: `src/test/java/clamavgui/PrivilegeRunnerTest.java`

**Interfaces:**
- Consumes: `FirewallBackend`, `PortRuleForm`, `Messages`
- Produces:
  - `FirewallCommands.forCurrentOs()` selects Windows, macOS, or Linux
  - `PrivilegeRunner.elevated(List<String> command)` returns the argument list that asks the OS for administrator permission
  - Ports panel lists inbound rules and offers Add rule and Remove rule

Elevation argument lists:
- macOS: `/usr/bin/osascript` with a fixed script that reads the target executable and its arguments from `argv`. The rule name is an argument, never part of the script source.
- Linux: `pkexec` followed by the original argument list.
- Windows: `powershell.exe`, `-NoProfile`, `-Command`, and a fixed script that starts the target with `-Verb RunAs -Wait`. The target executable and each argument are separate process arguments after the script, and the script reads them from `$args`. Do not use `cmd.exe`.

- [ ] **Step 1: Write the failing elevation test**

```java
@Test
void macElevationKeepsTheRuleNameOutOfTheScript() {
    List<String> elevated = PrivilegeRunner.elevated(
            List.of("/usr/sbin/netsh", "advfirewall", "name=Web Rule"),
            "mac");
    assertEquals("/usr/bin/osascript", elevated.get(0));
    assertTrue(elevated.contains("name=Web Rule"));
    assertFalse(elevated.get(2).contains("Web Rule"));
}
```

- [ ] **Step 2: Run it and confirm it fails**

Run: `mvn -q -Dtest=PrivilegeRunnerTest test`
Expected: FAIL

- [ ] **Step 3: Build the ports section**

The panel shows the table columns Name, Port, Protocol, Action. Add rule opens the form. Both-protocol confirmation names the TCP rule and the UDP rule. Remove is disabled when `removable` is false.

If status is `DISABLED`, `MISSING`, or `NEEDS_ADMIN`, show the matching translated sentence and do not invent rows. A failed write leaves the previous list on screen and shows the system error text.

Selecting the backend by OS must not run a write command during construction.

Add every new key to all four catalogs.

- [ ] **Step 4: Run the full suite**

Run: `mvn -q test`
Expected: PASS

On this Mac, a read-only check may run `pfctl -s info`. If it prints `Permission denied`, the panel must be able to show the needs-admin sentence. Do not add or delete a real rule.

- [ ] **Step 5: Commit**

Skip unless the user asked to commit.

---

### Task 11: Spanish README for the new sections

**Files:**
- Modify: `README.md`

**Interfaces:**
- Consumes: the finished sidebar, language selector, and ports behavior
- Produces: a Spanish README section that matches the code

- [ ] **Step 1: Update the README**

Document:
- The sidebar sections
- The four languages and that Settings stores the choice
- Inbound firewall rules only
- Administrator permission for add and remove
- macOS uses `pf`, and only rules created by the application can be removed
- Linux uses active `ufw`, otherwise running `firewalld`
- The application does not disable the firewall

Do not claim the README itself is translated.

- [ ] **Step 2: Run the full suite**

Run: `mvn -q test`
Expected: PASS

- [ ] **Step 3: Commit**

Skip unless the user asked to commit.
