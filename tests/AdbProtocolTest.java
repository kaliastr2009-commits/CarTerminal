import com.carterminal.common.AdbProtocol;
import java.io.*;
import java.util.Arrays;

class AdbProtocolTest {
    public static void main(String[] args) throws Exception {
        byte[] payload = "host::features=shell_v2".getBytes("UTF-8");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        AdbProtocol.write(new DataOutputStream(bytes), new AdbProtocol.Packet(AdbProtocol.CNXN, 0x01000000, 4096, payload));
        AdbProtocol.Packet packet = AdbProtocol.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        if (packet.command != AdbProtocol.CNXN || packet.arg0 != 0x01000000 || packet.arg1 != 4096 || !Arrays.equals(payload, packet.data)) {
            throw new AssertionError("ADB CNXN packet roundtrip failed");
        }
        byte[] bad = bytes.toByteArray();
        bad[20] ^= 1;
        try {
            AdbProtocol.read(new DataInputStream(new ByteArrayInputStream(bad)));
            throw new AssertionError("ADB magic corruption accepted");
        } catch (IOException expected) { }
        bad = bytes.toByteArray();
        bad[24] ^= 1;
        try {
            AdbProtocol.read(new DataInputStream(new ByteArrayInputStream(bad)));
            throw new AssertionError("ADB checksum corruption accepted");
        } catch (IOException expected) { }
        System.out.println("ADB transport framing, magic, and checksum: PASS");
    }
}
