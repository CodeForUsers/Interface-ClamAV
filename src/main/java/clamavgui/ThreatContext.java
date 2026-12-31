package clamavgui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

final class ThreatContext {
    private final HashLookup circl;
    private final AbuseChLookup abuse;

    ThreatContext(HashLookup circl, AbuseChLookup abuse) {
        this.circl = circl;
        this.abuse = abuse;
    }

    static ThreatContext live() {
        AbuseChKeyStore store = new AbuseChKeyStore(AppPaths.abuseChKeyFile());
        return new ThreatContext(
                new HashLookup(),
                new AbuseChLookup(
                        "https://mb-api.abuse.ch/api/v1/",
                        "https://urlhaus-api.abuse.ch/v1/payload/",
                        store::load));
    }

    boolean keyRejected() {
        return abuse.keyRejected();
    }

    static Path readableFile(Path original, Path stored) {
        if (stored != null && Files.isRegularFile(stored)) {
            return stored;
        }
        return original;
    }

    String describe(Path file) {
        try {
            String sha256 = FileHash.sha256(file);
            List<String> parts = new ArrayList<>();
            AbuseChLookup.Findings findings = abuse.lookup(sha256);
            if (findings.bazaar() != null) {
                parts.add(findings.bazaar().isBlank()
                        ? Messages.get("context.bazaarKnown")
                        : Messages.format("context.bazaar", findings.bazaar()));
            }
            if (findings.urlhaus() != null) {
                parts.add(findings.urlhaus().isBlank()
                        ? Messages.get("context.urlhausKnown")
                        : Messages.format("context.urlhaus", findings.urlhaus()));
            }
            circl.lookup(sha256).ifPresent(known -> parts.add(Messages.format("context.known", known.fileName())));
            if (parts.isEmpty()) {
                return Messages.get("context.noMatch");
            }
            return String.join(" · ", parts);
        } catch (Exception e) {
            return Messages.get("context.noMatch");
        }
    }
}
