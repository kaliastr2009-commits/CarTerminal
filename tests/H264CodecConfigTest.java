import com.carterminal.common.H264CodecConfig;
import java.io.IOException;

public final class H264CodecConfigTest {
    public static void main(String[] args) throws Exception {
        byte[] annexB = {0,0,0,1,0x67,0x11,0x22,0,0,1,0x68,0x33};
        byte[][] csd = H264CodecConfig.splitSpsPps(annexB);
        if (csd.length != 2 || csd[0].length != 7 || csd[1].length != 6
                || (csd[0][4] & 0x1f) != 7 || (csd[1][4] & 0x1f) != 8)
            throw new AssertionError("AVC SPS/PPS extraction");
        try {
            H264CodecConfig.splitSpsPps(new byte[]{0,0,0,1,0x67,0x01});
            throw new AssertionError("missing PPS accepted");
        } catch (IOException expected) { }
        System.out.println("H.264 SPS/PPS extraction: PASS");
    }
}
