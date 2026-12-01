package com.carterminal.common;
import java.math.BigInteger;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
public final class PairingCrypto {
    private PairingCrypto() {}
    public static byte[] deriveKey(BigInteger secret) throws Exception {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        sha.update("CarTerminal-pair-v2".getBytes(StandardCharsets.UTF_8));
        return sha.digest(secret.toByteArray());
    }
    public static byte[] authenticate(byte[] key, String role, String fingerprint) throws Exception {
        if (!role.equals("phone") && !role.equals("terminal")) throw new IllegalArgumentException("Role");
        if (!fingerprint.matches("[a-fA-F0-9]{64}")) throw new IllegalArgumentException("Fingerprint");
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal((role + ":" + fingerprint).getBytes(StandardCharsets.UTF_8));
    }
    public static byte[] tcpSecret(byte[] key) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal("CarTerminal-tcp-secret-v1".getBytes(StandardCharsets.UTF_8));
    }
    public static boolean verify(byte[] key, String role, String fingerprint, byte[] received) throws Exception {
        return MessageDigest.isEqual(authenticate(key, role, fingerprint), received);
    }
}
