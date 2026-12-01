package com.carterminal.common;
import android.content.Context;
import android.content.SharedPreferences;
public final class PairingStore {
    private final SharedPreferences prefs;
    public PairingStore(Context context) {
        prefs = context.getSharedPreferences("carterminal_pairing", Context.MODE_PRIVATE);
    }
    public boolean isPaired() {
        return getFingerprint().matches("[a-fA-F0-9]{64}");
    }
    public void save(String fingerprint) {
        if (fingerprint == null || !fingerprint.matches("[a-fA-F0-9]{64}")) {
            throw new IllegalArgumentException("Invalid certificate fingerprint");
        }
        prefs.edit().putString("fingerprint", fingerprint).apply();
    }
    public String getFingerprint() {
        return prefs.getString("fingerprint", "");
    }
    public void reset() {
        prefs.edit().clear().apply();
    }
}
