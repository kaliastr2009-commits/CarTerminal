package com.carterminal.common;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.Date;
import java.math.BigInteger;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;

/** Per-install TLS certificate bound to the private ADB key; no shared credentials are embedded. */
public final class AdbTlsIdentity {
    private AdbTlsIdentity() {}

    public static String loadOrCreateCertificatePem(Path adbPrivateKeyPath) throws Exception {
        AdbAuthKey identity = AdbAuthKey.loadOrCreate(adbPrivateKeyPath);
        Path certPath = adbPrivateKeyPath.resolveSibling("adbkey-cert.pem");
        if (Files.exists(certPath)) {
            try {
                String saved = new String(Files.readAllBytes(certPath), StandardCharsets.US_ASCII);
                X509Certificate cert = parse(saved);
                cert.checkValidity(new Date());
                cert.verify(identity.publicKey());
                if (cert.getPublicKey().equals(identity.publicKey())) return saved;
            } catch (Exception invalid) {
                // Regenerate a corrupt or stale certificate from the existing key.
            }
        }
        long now = System.currentTimeMillis();
        Date notBefore = new Date(now - 60_000L);
        Date notAfter = new Date(now + 10L * 365 * 24 * 60 * 60 * 1000);
        X500Name subject = new X500Name("CN=CarTerminal ADB host");
        JcaX509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                subject, new BigInteger(159, new SecureRandom()), notBefore, notAfter, subject, identity.publicKey());
        ContentSigner signer = new JcaContentSignerBuilder("SHA256withRSA")
                .setProvider(new BouncyCastleProvider()).build(identity.privateKey());
        X509CertificateHolder holder = builder.build(signer);
        X509Certificate cert = new JcaX509CertificateConverter().setProvider(new BouncyCastleProvider()).getCertificate(holder);
        cert.verify(identity.publicKey());
        String pem = "-----BEGIN CERTIFICATE-----\n"
                + Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(cert.getEncoded())
                + "\n-----END CERTIFICATE-----\n";
        Path temp = Files.createTempFile(certPath.toAbsolutePath().getParent(), "adbcert-", ".tmp");
        try {
            Files.write(temp, pem.getBytes(StandardCharsets.US_ASCII));
            try { Files.move(temp, certPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
                Files.move(temp, certPath, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally { Files.deleteIfExists(temp); }
        return pem;
    }

    public static X509Certificate parse(String pem) throws Exception {
        byte[] der = Base64.getMimeDecoder().decode(pem.replace("-----BEGIN CERTIFICATE-----", "")
                .replace("-----END CERTIFICATE-----", ""));
        return (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new java.io.ByteArrayInputStream(der));
    }
}
