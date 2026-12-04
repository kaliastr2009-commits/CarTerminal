import com.carterminal.common.ScrcpyAudioProtocol;
import java.io.*;

class ScrcpyAudioProtocolTest {
    public static void main(String[] args) throws Exception {
        for (int codec : new int[]{ScrcpyAudioProtocol.OPUS, ScrcpyAudioProtocol.AAC,
                ScrcpyAudioProtocol.FLAC, ScrcpyAudioProtocol.RAW, ScrcpyAudioProtocol.DISABLED}) {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(new byte[]{
                    (byte)(codec >>> 24), (byte)(codec >>> 16), (byte)(codec >>> 8), (byte)codec}));
            if (ScrcpyAudioProtocol.readCodecId(in) != codec) throw new AssertionError("codec id changed");
        }
        try { ScrcpyAudioProtocol.readCodecId(new DataInputStream(new ByteArrayInputStream(new byte[]{0,0,0,1}))); throw new AssertionError("fatal marker accepted"); }
        catch (IOException expected) { }
        System.out.println("Scrcpy audio codec header: PASS");
    }
}
