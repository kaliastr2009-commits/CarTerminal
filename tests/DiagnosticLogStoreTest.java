import com.carterminal.common.DiagnosticLogStore;
import java.io.File;
import java.nio.file.Files;

class DiagnosticLogStoreTest {
    public static void main(String[] args) throws Exception {
        File directory = Files.createTempDirectory("carterminal-log-test").toFile();
        try {
            DiagnosticLogStore store = new DiagnosticLogStore(directory);
            String fingerprint = "aa:bb:cc:dd:ee:ff:00:11:22:33:44:55:66:77:88:99";
            store.add("pairing failed ip=192.168.10.24 fingerprint=" + fingerprint + " PIN=7391 password=hunter2");
            String first = store.read();
            require(!first.contains("192.168.10.24"), "IP address leaked");
            require(!first.contains(fingerprint), "ADB fingerprint leaked");
            require(!first.contains("7391"), "PIN leaked");
            require(!first.contains("hunter2"), "password leaked");
            require(first.contains("[IP]") && first.contains("[REDACTED]"), "redaction markers missing");

            String event = "diagnostic " + "x".repeat(800);
            for (int i = 0; i < 500; i++) store.add(event + i);
            File current = new File(directory, "car-events.log");
            File previous = new File(directory, "car-events.old");
            require(current.length() <= DiagnosticLogStore.MAX_FILE_BYTES, "current log exceeded its cap");
            require(previous.length() <= DiagnosticLogStore.MAX_FILE_BYTES, "rotated log exceeded its cap");
            require(current.length() + previous.length() <= DiagnosticLogStore.MAX_TOTAL_BYTES, "total log exceeded its cap");
            require(store.read().contains("diagnostic"), "recent entries are missing");
        } finally {
            for (File file : directory.listFiles()) file.delete();
            directory.delete();
        }
        System.out.println("Diagnostic log rotation, size cap, and redaction: PASS");
    }

    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
