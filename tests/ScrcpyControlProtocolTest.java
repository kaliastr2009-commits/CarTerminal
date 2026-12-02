import com.carterminal.common.ScrcpyControlProtocol;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

class ScrcpyControlProtocolTest {
    public static void main(String[] args) throws Exception {
        ByteBuffer touch = ByteBuffer.wrap(ScrcpyControlProtocol.touch(0, 7L, 320, 200, 1024, 600, 65535, 0, 0))
                .order(ByteOrder.BIG_ENDIAN);
        if (touch.remaining() != 32 || touch.get() != 2 || touch.get() != 0 || touch.getLong() != 7L
                || touch.getInt() != 320 || touch.getInt() != 200
                || (touch.getShort() & 65535) != 1024 || (touch.getShort() & 65535) != 600
                || (touch.getShort() & 65535) != 65535 || touch.getInt() != 0 || touch.getInt() != 0) {
            throw new AssertionError("Scrcpy touch message layout mismatch");
        }
        ByteBuffer key = ByteBuffer.wrap(ScrcpyControlProtocol.keycode(1, 4, 0, 0)).order(ByteOrder.BIG_ENDIAN);
        if (key.remaining() != 14 || key.get() != 0 || key.get() != 1 || key.getInt() != 4
                || key.getInt() != 0 || key.getInt() != 0) throw new AssertionError("Scrcpy key message layout mismatch");
        ByteBuffer text = ByteBuffer.wrap(ScrcpyControlProtocol.text("Привет")).order(ByteOrder.BIG_ENDIAN);
        byte[] expected = "Привет".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (text.get() != 1 || text.getInt() != expected.length) throw new AssertionError("Scrcpy text header mismatch");
        byte[] actual = new byte[text.remaining()]; text.get(actual);
        if (!java.util.Arrays.equals(expected, actual)) throw new AssertionError("Scrcpy text payload mismatch");
        try { ScrcpyControlProtocol.text(new String(new char[513])); throw new AssertionError("oversized text accepted"); }
        catch (IOException expectedError) { }
        try { ScrcpyControlProtocol.touch(2, 0, 1024, 0, 1024, 600, 0, 0, 0); throw new AssertionError("out of bounds touch accepted"); }
        catch (IOException invalid) { }
        ByteBuffer clipboard = ByteBuffer.wrap(ScrcpyControlProtocol.setClipboard(42L, "да", true)).order(ByteOrder.BIG_ENDIAN);
        byte[] clipboardText = "да".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (clipboard.get() != 9 || clipboard.getLong() != 42L || clipboard.get() != 1
                || clipboard.getInt() != clipboardText.length) throw new AssertionError("Scrcpy clipboard header mismatch");
        byte[] clipboardPayload = new byte[clipboard.remaining()]; clipboard.get(clipboardPayload);
        if (!java.util.Arrays.equals(clipboardText, clipboardPayload)) throw new AssertionError("Scrcpy clipboard payload mismatch");
        ByteBuffer powerOff = ByteBuffer.wrap(ScrcpyControlProtocol.setDisplayPower(false));
        if (powerOff.remaining() != 2 || powerOff.get() != 10 || powerOff.get() != 0)
            throw new AssertionError("Scrcpy display power message mismatch");
        ByteBuffer powerOn = ByteBuffer.wrap(ScrcpyControlProtocol.setDisplayPower(true));
        if (powerOn.get() != 10 || powerOn.get() != 1) throw new AssertionError("Scrcpy display power-on message mismatch");
        System.out.println("Scrcpy control message encoding: PASS");
    }
}
