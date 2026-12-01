import com.carterminal.common.RemoteControl;
import java.io.IOException;

class RemoteControlTest {
    public static void main(String[] args) throws Exception {
        for (int action = RemoteControl.BACK; action <= RemoteControl.MUTE; action++) {
            byte[] data = RemoteControl.encode(action);
            if (!RemoteControl.isCommand(data) || RemoteControl.decode(data) != action) {
                throw new AssertionError("remote action roundtrip failed: " + action);
            }
        }
        String text = "Нижний Новгород";
        byte[] textData = RemoteControl.encodeText(text);
        if (!RemoteControl.isText(textData) || !text.equals(RemoteControl.decodeText(textData))) {
            throw new AssertionError("text roundtrip failed");
        }
        try {
            RemoteControl.encode(99);
            throw new AssertionError("unsupported action accepted");
        } catch (IOException expected) {
            // expected
        }
        System.out.println("Remote action allow-list and roundtrip: PASS");
    }
}
