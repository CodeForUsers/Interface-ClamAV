package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class EnginePackagesTest {
    @Test
    void choosesWindowsZipForArchitecture() {
        assertEquals("clamav-1.5.5.win.x64.zip", EnginePackages.fileName("1.5.5", "Windows 11", "amd64", false));
        assertEquals("clamav-1.5.5.win.arm64.zip", EnginePackages.fileName("1.5.5", "Windows 11", "aarch64", false));
        assertEquals("clamav-1.5.5.win.win32.zip", EnginePackages.fileName("1.5.5", "Windows 10", "x86", false));
    }

    @Test
    void choosesMacPackageAndLinuxPackage() {
        assertEquals("clamav-1.5.5.macos.universal.pkg", EnginePackages.fileName("1.5.5", "Mac OS X", "aarch64", false));
        assertEquals("clamav-1.5.5.linux.x86_64.deb", EnginePackages.fileName("1.5.5", "Linux", "amd64", false));
        assertEquals("clamav-1.5.5.linux.aarch64.rpm", EnginePackages.fileName("1.5.5", "Linux", "aarch64", true));
    }

    @Test
    void readsLatestStableVersionFromReleaseJson() {
        String json = """
                {"tag_name":"clamav-1.5.5","assets":[
                  {"name":"clamav-1.5.5.macos.universal.pkg","browser_download_url":"https://example.test/pkg"},
                  {"name":"clamav-1.5.5.macos.universal.pkg.sig","browser_download_url":"https://example.test/sig"}
                ]}
                """;
        EngineRelease release = EngineRelease.parse(json);
        assertEquals("1.5.5", release.version());
        assertEquals("https://example.test/pkg", release.assetUrl("clamav-1.5.5.macos.universal.pkg"));
        assertTrue(release.newerThan("1.5.4"));
        assertTrue(!release.newerThan("1.5.5"));
    }
}
