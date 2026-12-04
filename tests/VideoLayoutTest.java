import com.carterminal.common.VideoLayout;

class VideoLayoutTest {
    public static void main(String[] args) {
        check(720, 1280, 1024, 600, false, 338, 600);
        check(720, 1280, 1024, 600, true, 1024, 1820);
        check(1280, 720, 1024, 600, false, 1024, 576);
        check(1280, 720, 1024, 600, true, 1067, 600);
        try {
            VideoLayout.compute(0, 1, 1, 1, false);
            throw new AssertionError("zero source size accepted");
        } catch (IllegalArgumentException expected) {
            // expected
        }
        System.out.println("Video layout fit/crop ratios and invalid sizes: PASS");
    }

    private static void check(int sw, int sh, int tw, int th, boolean crop, int ew, int eh) {
        VideoLayout.Size actual = VideoLayout.compute(sw, sh, tw, th, crop);
        if (actual.width != ew || actual.height != eh) {
            throw new AssertionError("Expected " + ew + "x" + eh + ", got " + actual.width + "x" + actual.height);
        }
        double sourceRatio = (double) sw / sh;
        double actualRatio = (double) actual.width / actual.height;
        if (Math.abs(sourceRatio - actualRatio) > 0.002) {
            throw new AssertionError("Aspect ratio changed");
        }
    }
}
