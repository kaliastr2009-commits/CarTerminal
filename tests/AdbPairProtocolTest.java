import com.carterminal.common.Spake2;

/** Checks both peers derive the same secret and a wrong PIN does not. */
class AdbPairProtocolTest {
    public static void main(String[] args) {
        String result = Spake2.selfTest();
        if (!result.contains("2B=") || !result.contains(" OK\n")
                || !result.contains("alice/bob key match: true")
                || !result.contains("wrong pwd mismatch: true")) {
            throw new AssertionError("Android wireless-debugging SPAKE2 self-test failed");
        }
        System.out.println("Android wireless ADB SPAKE2 protocol: PASS");
    }
}
