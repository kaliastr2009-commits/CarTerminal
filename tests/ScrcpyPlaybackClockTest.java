import com.carterminal.common.ScrcpyPlaybackClock;

class ScrcpyPlaybackClockTest {
    public static void main(String[] args) {
        ScrcpyPlaybackClock clock = new ScrcpyPlaybackClock();
        long first = clock.toLocalNanoTime(1_000_000L);
        long second = clock.toLocalNanoTime(1_050_000L);
        if (second - first != 50_000_000L) throw new AssertionError("A/V timestamp mapping mismatch");
        if (clock.toLocalNanoTime(1_000_000L) != first) throw new AssertionError("A/V clock anchor drifted");
        System.out.println("Scrcpy shared A/V clock: PASS");
    }
}
