import com.carterminal.common.ScrcpyDeviceMessage;
import java.io.*;
import java.nio.charset.StandardCharsets;

public final class ScrcpyDeviceMessageTest {
    public static void main(String[] args) throws Exception {
        byte[] text = "Маршрут".getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(wire);
        out.writeByte(0); out.writeInt(text.length); out.write(text);
        out.writeByte(1); out.writeLong(42L);
        out.writeByte(2); out.writeShort(7); out.writeShort(3); out.write(new byte[]{1,2,3});
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(wire.toByteArray()));
        ScrcpyDeviceMessage clipboard = ScrcpyDeviceMessage.read(in);
        if (!"Маршрут".equals(clipboard.text)) throw new AssertionError("clipboard UTF-8");
        ScrcpyDeviceMessage ack = ScrcpyDeviceMessage.read(in);
        if (ack.sequence != 42L) throw new AssertionError("clipboard ACK");
        ScrcpyDeviceMessage hid = ScrcpyDeviceMessage.read(in);
        if (hid.type != ScrcpyDeviceMessage.TYPE_UHID_OUTPUT) throw new AssertionError("UHID skip");
        try {
            ScrcpyDeviceMessage.read(new DataInputStream(new ByteArrayInputStream(new byte[]{0,0,4,0,0})));
            throw new AssertionError("oversized clipboard accepted");
        } catch (IOException expected) { }
        System.out.println("Scrcpy device message bounds and decode: PASS");
    }
}
