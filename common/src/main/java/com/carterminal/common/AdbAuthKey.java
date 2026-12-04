package com.carterminal.common;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;

/** ADB-compatible 2048-bit RSA host key. Keep the private key in app-private storage. */
public final class AdbAuthKey {
    private static final int WORDS = 64;
    private static final int MODULUS_BYTES = WORDS * 4;
    private static final BigInteger TWO_32 = BigInteger.ONE.shiftLeft(32);
    private static final BigInteger TWO_2048 = BigInteger.ONE.shiftLeft(2048);
    private final RSAPrivateKey privateKey;
    private final RSAPublicKey publicKey;

    private AdbAuthKey(RSAPrivateKey privateKey, RSAPublicKey publicKey) {
        this.privateKey = privateKey;
        this.publicKey = publicKey;
    }

    public static AdbAuthKey loadOrCreate(Path privateKeyFile) throws Exception {
        if (privateKeyFile == null) throw new IllegalArgumentException("key path");
        Files.createDirectories(privateKeyFile.toAbsolutePath().getParent());
        if (Files.exists(privateKeyFile)) {
            try {
                byte[] encoded = Base64.getDecoder().decode(Files.readAllBytes(privateKeyFile));
                KeyFactory factory = KeyFactory.getInstance("RSA");
                RSAPrivateKey privateKey = (RSAPrivateKey) factory.generatePrivate(new PKCS8EncodedKeySpec(encoded));
                RSAPublicKey publicKey = (RSAPublicKey) factory.generatePublic(new RSAPublicKeySpec(privateKey.getModulus(), BigInteger.valueOf(65537)));
                if (privateKey.getModulus().bitLength() == 2048 && publicKey.getModulus().bitLength() == 2048) {
                    return new AdbAuthKey(privateKey, publicKey);
                }
            } catch (Exception invalid) {
                // Replace a malformed or obsolete key atomically below; the phone will request authorization again.
            }
        }
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        RSAPrivateKey privateKey = (RSAPrivateKey) pair.getPrivate();
        RSAPublicKey publicKey = (RSAPublicKey) pair.getPublic();
        Path temp = Files.createTempFile(privateKeyFile.toAbsolutePath().getParent(), "adbkey-", ".tmp");
        try {
            Files.write(temp, Base64.getEncoder().encode(privateKey.getEncoded()));
            try {
                Files.move(temp, privateKeyFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, privateKeyFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
        return new AdbAuthKey(privateKey, publicKey);
    }

    /** Private host key, held only in app-private storage. */
    public RSAPrivateKey privateKey() { return privateKey; }

    /** Public key matching the persisted ADB host key. */
    public RSAPublicKey publicKey() { return publicKey; }

    public byte[] signToken(byte[] token) throws Exception {
        if (token == null || token.length != 20) throw new IllegalArgumentException("ADB auth token must be 20 bytes");
        Signature signature = Signature.getInstance("SHA1withRSA");
        signature.initSign(privateKey);
        signature.update(token);
        return signature.sign();
    }

    public boolean verifyToken(byte[] token, byte[] signed) throws Exception {
        if (token == null || token.length != 20 || signed == null) return false;
        Signature signature = Signature.getInstance("SHA1withRSA");
        signature.initVerify(publicKey);
        signature.update(token);
        return signature.verify(signed);
    }

    public byte[] publicKeyPacket(String comment) throws IOException {
        if (comment == null || !comment.matches("[A-Za-z0-9._@-]{1,64}")) throw new IOException("invalid ADB key comment");
        byte[] binary = encodePublicKey(publicKey);
        String line = Base64.getEncoder().encodeToString(binary) + " " + comment + "\0";
        return line.getBytes(StandardCharsets.UTF_8);
    }

    static byte[] encodePublicKey(RSAPublicKey key) throws IOException {
        BigInteger modulus = key.getModulus();
        if (modulus.bitLength() != 2048 || !key.getPublicExponent().equals(BigInteger.valueOf(65537))) {
            throw new IOException("ADB requires 2048-bit RSA with exponent 65537");
        }
        byte[] n = toLittleEndian(modulus, MODULUS_BYTES);
        BigInteger n0 = new BigInteger(1, new byte[]{n[3], n[2], n[1], n[0]});
        int n0inv = TWO_32.subtract(n0.modInverse(TWO_32)).intValue();
        byte[] rr = toLittleEndian(TWO_2048.multiply(TWO_2048).mod(modulus), MODULUS_BYTES);
        ByteBuffer out = ByteBuffer.allocate(4 + 4 + MODULUS_BYTES + MODULUS_BYTES + 4).order(ByteOrder.LITTLE_ENDIAN);
        out.putInt(WORDS).putInt(n0inv).put(n).put(rr).putInt(key.getPublicExponent().intValue());
        return out.array();
    }

    private static byte[] toLittleEndian(BigInteger value, int size) throws IOException {
        byte[] bigEndian = value.toByteArray();
        int start = bigEndian.length > size && bigEndian[0] == 0 ? 1 : 0;
        int length = bigEndian.length - start;
        if (length > size) throw new IOException("RSA integer overflow");
        byte[] little = new byte[size];
        for (int i = 0; i < length; i++) little[i] = bigEndian[bigEndian.length - 1 - i];
        return little;
    }
}
