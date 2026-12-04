import com.carterminal.common.TouchGesture;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

class TouchGestureTest {
    public static void main(String[] args) throws Exception {
        List<TouchGesture.Stroke> paths = Arrays.asList(
                new TouchGesture.Stroke(0, 500, new float[]{0.2f, 0.5f, 0.4f, 0.5f, 0.5f, 0.5f}),
                new TouchGesture.Stroke(100, 300, new float[]{0.8f, 0.5f, 0.6f, 0.5f}));
        List<TouchGesture.Stroke> decoded = TouchGesture.decode(TouchGesture.encode(500, paths));
        if (decoded.size() != 2 || decoded.get(0).points.length != 6 || decoded.get(1).startMs != 100) {
            throw new AssertionError("multi-touch roundtrip failed");
        }
        expectInvalid(new byte[]{1, 2, 3});
        try {
            TouchGesture.encode(100, List.of(new TouchGesture.Stroke(0, 100, new float[]{-0.1f, 0.5f})));
            throw new AssertionError("out-of-range coordinate accepted");
        } catch (IOException expected) {
            // expected
        }
        System.out.println("Touch gesture bounds and multi-pointer roundtrip: PASS");
    }

    private static void expectInvalid(byte[] bytes) throws Exception {
        try {
            TouchGesture.decode(bytes);
            throw new AssertionError("invalid gesture accepted");
        } catch (IOException expected) {
            // expected
        }
    }
}
