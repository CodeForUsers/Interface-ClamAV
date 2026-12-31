package clamavgui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

final class PrivilegeRunner {
    static final class CancelledException extends IOException {
        CancelledException(String message) {
            super(message == null || message.isBlank() ? "administrator permission cancelled" : message);
        }
    }

    record CommandResult(int exitCode, String output) {
        CommandResult {
            output = output == null ? "" : output;
        }
    }

    private static final String MAC_SCRIPT = """
            on run argv
                if (count of argv) is 0 then error "missing command"
                set cmd to quoted form of (item 1 of argv)
                repeat with i from 2 to (count of argv)
                    set cmd to cmd & " " & quoted form of (item i of argv)
                end repeat
                do shell script cmd with administrator privileges
            end run
            """;

    private static final String WINDOWS_SCRIPT = """
            $ErrorActionPreference = 'Stop'

            function ConvertTo-ProcessArgument([string]$Argument) {
                if ($null -eq $Argument -or $Argument.Length -eq 0) {
                    return '""'
                }
                if ($Argument -notmatch '[ \\t\\n\\v"]') {
                    return $Argument
                }
                $escaped = [regex]::Replace($Argument, '(\\\\*)"', '$1$1\\"')
                $escaped = [regex]::Replace($escaped, '(\\\\+)$', '$1$1')
                return '"' + $escaped + '"'
            }

            function Test-Cancelled([string]$Text) {
                if ([string]::IsNullOrEmpty($Text)) {
                    return $false
                }
                $value = $Text.ToLowerInvariant()
                return $value.Contains('canceled by the user') -or
                    $value.Contains('cancelled by the user') -or
                    $value.Contains('operation was canceled') -or
                    $value.Contains('operation was cancelled') -or
                    $value.Contains('(-128)')
            }

            if ($args.Count -ge 4 -and $args[0] -eq '--elevated') {
                $outFile = $args[1]
                $codeFile = $args[2]
                $target = $args[3]
                $targetArgs = @()
                if ($args.Count -gt 4) {
                    $targetArgs = @($args[4..($args.Count - 1)])
                }
                $captured = & $target @targetArgs 2>&1 | ForEach-Object { $_.ToString() } | Out-String
                $utf8 = New-Object System.Text.UTF8Encoding $false
                [System.IO.File]::WriteAllText($outFile, [string]$captured, $utf8)
                $code = 0
                if ($null -ne $LASTEXITCODE) {
                    $code = $LASTEXITCODE
                }
                [System.IO.File]::WriteAllText($codeFile, [string]$code, $utf8)
                exit $code
            }

            if ($args.Count -lt 1) {
                [Console]::Error.WriteLine('missing command')
                exit 1
            }

            $outFile = [System.IO.Path]::GetTempFileName()
            $codeFile = [System.IO.Path]::GetTempFileName()
            try {
                $inner = @(
                    '-NoProfile',
                    '-ExecutionPolicy', 'Bypass',
                    '-File', $PSCommandPath,
                    '--elevated', $outFile, $codeFile
                ) + @($args)
                $quoted = ($inner | ForEach-Object { ConvertTo-ProcessArgument $_ }) -join ' '
                $powershell = Join-Path $env:SystemRoot 'System32\\WindowsPowerShell\\v1.0\\powershell.exe'
                try {
                    $process = Start-Process -FilePath $powershell -ArgumentList $quoted -Verb RunAs -Wait -PassThru -ErrorAction Stop
                } catch {
                    $message = $_.Exception.Message
                    [Console]::Error.WriteLine($message)
                    $native = 0
                    if ($_.Exception.PSObject.Properties.Name -contains 'NativeErrorCode') {
                        $native = $_.Exception.NativeErrorCode
                    }
                    if ((Test-Cancelled $message) -or $native -eq 1223) {
                        exit 1223
                    }
                    exit 1
                }
                if ($null -eq $process) {
                    [Console]::Error.WriteLine('elevation did not start')
                    exit 1
                }
                $utf8 = New-Object System.Text.UTF8Encoding $false
                if (Test-Path -LiteralPath $outFile) {
                    [Console]::Out.Write([System.IO.File]::ReadAllText($outFile, $utf8))
                }
                $exitCode = $process.ExitCode
                if (Test-Path -LiteralPath $codeFile) {
                    $parsed = 0
                    $raw = [System.IO.File]::ReadAllText($codeFile, $utf8).Trim()
                    if ([int]::TryParse($raw, [ref]$parsed)) {
                        $exitCode = $parsed
                    }
                }
                exit $exitCode
            } finally {
                Remove-Item -Force -ErrorAction SilentlyContinue -LiteralPath $outFile, $codeFile
            }
            """;

    private PrivilegeRunner() {
    }

    static List<String> elevated(List<String> command) {
        return elevated(command, currentOs());
    }

    static List<String> elevated(List<String> command, String os) {
        Objects.requireNonNull(command, "command");
        if (command.isEmpty()) {
            throw new IllegalArgumentException("command");
        }
        String kind = os == null ? "" : os.toLowerCase(Locale.ROOT);
        if (kind.contains("win")) {
            return windows(command);
        }
        if (kind.contains("mac") || kind.contains("darwin")) {
            return mac(command);
        }
        return linux(command);
    }

    static CommandResult run(List<String> command) throws IOException {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        try {
            int exitCode = process.waitFor();
            return new CommandResult(exitCode, output);
        } catch (InterruptedException ex) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while running elevated command", ex);
        }
    }

    static CommandResult runElevated(List<String> command) throws IOException {
        CommandResult result = run(elevated(command));
        if (cancelled(result)) {
            throw new CancelledException(result.output());
        }
        return result;
    }

    static boolean cancelled(CommandResult result) {
        if (result == null) {
            return false;
        }
        if (result.exitCode() == 1223 || result.exitCode() == 126) {
            return true;
        }
        String text = result.output().toLowerCase(Locale.ROOT);
        return text.contains("user canceled")
                || text.contains("user cancelled")
                || text.contains("(-128)")
                || text.contains("request dismissed")
                || text.contains("canceled by the user")
                || text.contains("cancelled by the user")
                || text.contains("operation was canceled")
                || text.contains("operation was cancelled");
    }

    private static List<String> mac(List<String> command) {
        List<String> elevated = new ArrayList<>();
        elevated.add("/usr/bin/osascript");
        elevated.add("-e");
        elevated.add(MAC_SCRIPT);
        elevated.add("--");
        elevated.addAll(command);
        return List.copyOf(elevated);
    }

    private static List<String> linux(List<String> command) {
        List<String> elevated = new ArrayList<>();
        elevated.add("pkexec");
        elevated.addAll(command);
        return List.copyOf(elevated);
    }

    private static List<String> windows(List<String> command) {
        Path script = writeWindowsScript();
        List<String> elevated = new ArrayList<>();
        elevated.add("powershell.exe");
        elevated.add("-NoProfile");
        elevated.add("-ExecutionPolicy");
        elevated.add("Bypass");
        elevated.add("-File");
        elevated.add(script.toString());
        elevated.addAll(command);
        return List.copyOf(elevated);
    }

    private static Path writeWindowsScript() {
        try {
            Path script = Path.of(System.getProperty("java.io.tmpdir"), "clamav-gui-windows-elevate.ps1");
            Files.writeString(script, WINDOWS_SCRIPT, StandardCharsets.UTF_8);
            return script;
        } catch (IOException ex) {
            throw new IllegalStateException("cannot write Windows elevation script", ex);
        }
    }

    private static String currentOs() {
        return System.getProperty("os.name", "");
    }
}
