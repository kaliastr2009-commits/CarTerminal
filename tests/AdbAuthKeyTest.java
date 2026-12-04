import com.carterminal.common.AdbAuthKey;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.SecureRandom;

class AdbAuthKeyTest {
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("adb-auth-test");
        try {
            Path file = dir.resolve("adbkey");
            AdbAuthKey key = AdbAuthKey.loadOrCreate(file);
            byte[] token = new byte[20];
            new SecureRandom().nextBytes(token);
            byte[] signature = key.signToken(token);
            if (signature.length != 256 || !key.verifyToken(token, signature)) throw new AssertionError("ADB token signature invalid");
            token[0] ^= 1;
            if (key.verifyToken(token, signature)) throw new AssertionError("ADB accepted wrong token");
            String publicLine = new String(key.publicKeyPacket("carterminal@teyes"), "UTF-8");
            if (!publicLine.endsWith(" carterminal@teyes\0")) throw new AssertionError("ADB public key comment missing");
            byte[] raw = Base64.getDecoder().decode(publicLine.substring(0, publicLine.indexOf(' ')));
            ByteBuffer fields = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
            if (raw.length != 524 || fields.getInt() != 64) throw new AssertionError("ADB RSA public-key layout invalid");
            key = AdbAuthKey.loadOrCreate(file);
            if (!key.verifyToken(new byte[20], key.signToken(new byte[20]))) throw new AssertionError("ADB key persistence failed");
            try {
                key.publicKeyPacket("invalid comment\n");
                throw new AssertionError("unsafe ADB key comment accepted");
            } catch (java.io.IOException expected) { }
        } finally {
            Files.deleteIfExists(dir.resolve("adbkey"));
            Files.deleteIfExists(dir);
        }
        System.out.println("ADB RSA auth key, signature, encoding, and persistence: PASS");
    }
}
