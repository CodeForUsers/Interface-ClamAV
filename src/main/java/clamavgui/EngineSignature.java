package clamavgui;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.Security;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openpgp.PGPCompressedData;
import org.bouncycastle.openpgp.PGPObjectFactory;
import org.bouncycastle.openpgp.PGPPublicKey;
import org.bouncycastle.openpgp.PGPPublicKeyRingCollection;
import org.bouncycastle.openpgp.PGPSignature;
import org.bouncycastle.openpgp.PGPSignatureList;
import org.bouncycastle.openpgp.PGPUtil;
import org.bouncycastle.openpgp.operator.jcajce.JcaKeyFingerprintCalculator;
import org.bouncycastle.openpgp.operator.jcajce.JcaPGPContentVerifierBuilderProvider;

final class EngineSignature {
    private EngineSignature() {
    }

    static InputStream bundledKey() {
        return EngineSignature.class.getResourceAsStream("/clamavgui/cisco-talos.gpg");
    }

    static boolean verify(Path file, Path signature, InputStream publicKey) {
        if (file == null || signature == null || publicKey == null) {
            return false;
        }
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
        try (InputStream keyIn = publicKey;
             InputStream signatureIn = PGPUtil.getDecoderStream(Files.newInputStream(signature))) {
            PGPSignature pgpSignature = firstSignature(signatureIn);
            if (pgpSignature == null) {
                return false;
            }
            PGPPublicKeyRingCollection rings = new PGPPublicKeyRingCollection(
                    PGPUtil.getDecoderStream(keyIn),
                    new JcaKeyFingerprintCalculator());
            PGPPublicKey key = rings.getPublicKey(pgpSignature.getKeyID());
            if (key == null) {
                return false;
            }
            pgpSignature.init(new JcaPGPContentVerifierBuilderProvider().setProvider(BouncyCastleProvider.PROVIDER_NAME), key);
            try (InputStream data = Files.newInputStream(file)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = data.read(buffer)) >= 0) {
                    pgpSignature.update(buffer, 0, read);
                }
            }
            return pgpSignature.verify();
        } catch (Exception e) {
            return false;
        }
    }

    private static PGPSignature firstSignature(InputStream signatureIn) throws Exception {
        PGPObjectFactory factory = new PGPObjectFactory(signatureIn, new JcaKeyFingerprintCalculator());
        Object object = factory.nextObject();
        if (object instanceof PGPCompressedData compressed) {
            factory = new PGPObjectFactory(compressed.getDataStream(), new JcaKeyFingerprintCalculator());
            object = factory.nextObject();
        }
        if (object instanceof PGPSignatureList list && list.size() > 0) {
            return list.get(0);
        }
        return null;
    }
}
