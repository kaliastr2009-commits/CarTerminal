import com.carterminal.common.AdbAuthKey;
import com.carterminal.common.AdbProtocol;
import com.carterminal.common.AdbTransport;
import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;

class AdbTransportTest {
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("adb-transport-test");
        try (ServerSocket listener = new ServerSocket(0)) {
            listener.setSoTimeout(10000);
            byte[][] result = new byte[1][];
            Thread daemon = new Thread(() -> {
                try (Socket socket = listener.accept()) {
                    socket.setSoTimeout(10000);
                    DataInputStream in = new DataInputStream(socket.getInputStream());
                    DataOutputStream out = new DataOutputStream(socket.getOutputStream());
                    AdbProtocol.Packet cnxn = AdbProtocol.read(in);
                    require(cnxn.command == AdbProtocol.CNXN, "host CNXN missing");
                    byte[] token = new byte[20]; new SecureRandom().nextBytes(token);
                    AdbProtocol.write(out, new AdbProtocol.Packet(AdbProtocol.AUTH, 1, 0, token));
                    AdbProtocol.Packet signature = AdbProtocol.read(in);
                    require(signature.command == AdbProtocol.AUTH && signature.arg0 == 2 && signature.data.length == 256, "signature auth missing");
                    AdbProtocol.write(out, new AdbProtocol.Packet(AdbProtocol.AUTH, 1, 0, token));
                    AdbProtocol.Packet publicKey = AdbProtocol.read(in);
                    require(publicKey.command == AdbProtocol.AUTH && publicKey.arg0 == 3 && publicKey.data[publicKey.data.length - 1] == 0, "public key auth missing");
                    AdbProtocol.write(out, new AdbProtocol.Packet(AdbProtocol.CNXN, 0x01000000, 4096, "device::\0".getBytes(StandardCharsets.UTF_8)));
                    AdbProtocol.Packet open = AdbProtocol.read(in);
                    require(open.command == AdbProtocol.OPEN && new String(open.data, StandardCharsets.UTF_8).equals("shell:echo\0"), "shell OPEN missing");
                    AdbProtocol.write(out, new AdbProtocol.Packet(AdbProtocol.OKAY, 77, open.arg0, new byte[0]));
                    AdbProtocol.Packet request = AdbProtocol.read(in);
                    require(request.command == AdbProtocol.WRTE && new String(request.data, StandardCharsets.UTF_8).equals("input"), "host WRTE missing");
                    AdbProtocol.write(out, new AdbProtocol.Packet(AdbProtocol.OKAY, 77, open.arg0, new byte[0]));
                    AdbProtocol.write(out, new AdbProtocol.Packet(AdbProtocol.WRTE, 77, open.arg0, "ok".getBytes(StandardCharsets.UTF_8)));
                    AdbProtocol.Packet ack = AdbProtocol.read(in);
                    require(ack.command == AdbProtocol.OKAY && ack.arg0 == open.arg0 && ack.arg1 == 77, "WRTE not acknowledged");
                    AdbProtocol.write(out, new AdbProtocol.Packet(AdbProtocol.CLSE, 77, open.arg0, new byte[0]));
                } catch (Exception e) { result[0] = new byte[]{1}; }
            });
            daemon.start();
            try (AdbTransport adb = AdbTransport.connect("127.0.0.1", listener.getLocalPort(), dir.resolve("adbkey"), 10000)) {
                try(AdbTransport.AdbStream stream=adb.open("shell:echo")) {
                    stream.write("input".getBytes(StandardCharsets.UTF_8));
                    byte[] output=new byte[16];int n=stream.read(output);
                    require(new String(output,0,n,StandardCharsets.UTF_8).equals("ok"), "shell response mismatch");
                }
            }
            daemon.join(10000);
            require(!daemon.isAlive() && result[0] == null, "mock adbd failed");
        } finally {
            Files.deleteIfExists(dir.resolve("adbkey")); Files.deleteIfExists(dir);
        }
        System.out.println("ADB auth, shell open, stream ACK, and close: PASS");
    }
    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
