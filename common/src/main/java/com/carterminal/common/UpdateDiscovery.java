package com.carterminal.common;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.net.wifi.WifiManager;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Advertises and resolves the paired phone independently of the Wi-Fi gateway address. */
public final class UpdateDiscovery {
    private static final String TYPE = "_carterminal._tcp.";
    private static final String PREFS = "update_discovery";
    private static final long CACHE_MS = 12000L;

    private UpdateDiscovery() {}

    public static String findPhone(Context context, String fingerprint) {
        if (fingerprint == null || !fingerprint.matches("[a-fA-F0-9]{64}")) return null;
        Context app = context.getApplicationContext();
        String expectedName = serviceName(fingerprint);
        SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long now = System.currentTimeMillis();
        if (expectedName.equals(prefs.getString("name", null))
                && now - prefs.getLong("resolved_at", 0) < CACHE_MS) {
            return prefs.getString("host", null);
        }
        String host = discover(app, expectedName, 1800L);
        SharedPreferences.Editor edit = prefs.edit().putString("name", expectedName).putLong("resolved_at", now);
        if (host == null) edit.remove("host"); else edit.putString("host", host);
        edit.apply();
        return host;
    }

    private static String serviceName(String fingerprint) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(fingerprint.getBytes(StandardCharsets.US_ASCII));
            StringBuilder id = new StringBuilder(16);
            for (int i = 0; i < 8; i++) id.append(String.format(java.util.Locale.US, "%02x", digest[i] & 255));
            return "CarTerminal-" + id;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String discover(Context context, String expectedName, long timeoutMs) {
        NsdManager nsd = (NsdManager) context.getSystemService(Context.NSD_SERVICE);
        if (nsd == null) return null;
        WifiManager wifi = (WifiManager) context.getSystemService(Context.WIFI_SERVICE);
        WifiManager.MulticastLock lock = wifi == null ? null : wifi.createMulticastLock("CarTerminal-Update-mDNS");
        if (lock != null) lock.acquire();
        CountDownLatch resolved = new CountDownLatch(1);
        String[] result = {null};
        NsdManager.DiscoveryListener listener = new NsdManager.DiscoveryListener() {
            @Override public void onDiscoveryStarted(String type) {}
            @Override public void onDiscoveryStopped(String type) {}
            @Override public void onStartDiscoveryFailed(String type, int code) { resolved.countDown(); }
            @Override public void onStopDiscoveryFailed(String type, int code) { resolved.countDown(); }
            @Override public void onServiceLost(NsdServiceInfo info) {}
            @Override public void onServiceFound(NsdServiceInfo info) {
                String name = info.getServiceName();
                if (!TYPE.equals(info.getServiceType()) || name == null
                        || !(expectedName.equals(name) || name.startsWith(expectedName + " "))) return;
                nsd.resolveService(info, new NsdManager.ResolveListener() {
                    @Override public void onResolveFailed(NsdServiceInfo service, int code) { resolved.countDown(); }
                    @Override public void onServiceResolved(NsdServiceInfo service) {
                        InetAddress address = service.getHost();
                        if (address != null) result[0] = address.getHostAddress();
                        resolved.countDown();
                    }
                });
            }
        };
        try {
            nsd.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, listener);
            resolved.await(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (Exception ignored) {
            if (Thread.currentThread().isInterrupted()) Thread.currentThread().interrupt();
        } finally {
            try { nsd.stopServiceDiscovery(listener); } catch (IllegalArgumentException ignored) {}
            if (lock != null && lock.isHeld()) lock.release();
        }
        return result[0];
    }

    /** Keep the phone's authenticated update endpoint discoverable on normal Wi-Fi networks. */
    public static final class Publisher implements AutoCloseable {
        private final Context context;
        private final NsdManager nsd;
        private NsdManager.RegistrationListener registration;
        private String activeName;

        public Publisher(Context context) {
            this.context = context.getApplicationContext();
            this.nsd = (NsdManager) this.context.getSystemService(Context.NSD_SERVICE);
        }

        public synchronized void start(String fingerprint) {
            if (nsd == null || fingerprint == null || !fingerprint.matches("[a-fA-F0-9]{64}")) return;
            String name = serviceName(fingerprint);
            if (name.equals(activeName)) return;
            stopLocked();
            NsdServiceInfo service = new NsdServiceInfo();
            service.setServiceName(name);
            service.setServiceType(TYPE);
            service.setPort(UpdateVersionProtocol.PORT);
            NsdManager.RegistrationListener next = new NsdManager.RegistrationListener() {
                @Override public void onRegistrationFailed(NsdServiceInfo info, int code) { clear(this); }
                @Override public void onServiceRegistered(NsdServiceInfo info) {}
                @Override public void onServiceUnregistered(NsdServiceInfo info) {}
                @Override public void onUnregistrationFailed(NsdServiceInfo info, int code) {}
                private void clear(NsdManager.RegistrationListener self) {
                    synchronized (Publisher.this) {
                        if (registration == self) { registration = null; activeName = null; }
                    }
                }
            };
            registration = next;
            activeName = name;
            try { nsd.registerService(service, NsdManager.PROTOCOL_DNS_SD, next); }
            catch (RuntimeException error) { registration = null; activeName = null; }
        }

        private synchronized void stopLocked() {
            NsdManager.RegistrationListener previous = registration;
            registration = null;
            activeName = null;
            if (previous != null) {
                try { nsd.unregisterService(previous); } catch (IllegalArgumentException ignored) {}
            }
        }

        @Override public synchronized void close() { stopLocked(); }
    }
}
