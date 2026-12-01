package com.carterminal.common;
import java.security.SecureRandom;
import java.util.Locale;
import android.os.SystemClock;
public final class PairingCode {
    private final SecureRandom random = new SecureRandom();
    private String code;
    private long expires;
    private int attempts;
    public synchronized String generate() {
        code = String.format(Locale.US, "%04d", random.nextInt(10000));
        expires = SystemClock.elapsedRealtime() + 120000;
        attempts = 0;
        return code;
    }
    public synchronized boolean verify(String entered) {
        if (code == null || attempts >= 3 || SystemClock.elapsedRealtime() >= expires) return false;
        attempts++;
        if (!code.equals(entered)) {
            if (attempts >= 3) code = null;
            return false;
        }
        code = null;
        return true;
    }
    public synchronized void cancel() { code = null; }
}
