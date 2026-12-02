package com.carterminal.client;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.net.wifi.WifiManager;
import com.carterminal.common.AdbTransport;
import com.carterminal.common.AdbWirelessTransport;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Re-discovers Android 11+ ADB TLS endpoints when MIUI changes its dynamic port or IP. */
final class AdbMdnsResolver {
    private static final String TLS_CONNECT_TYPE = "_adb-tls-connect._tcp.";
    private AdbMdnsResolver() {}

    static AdbTransport connect(Context context, String knownHost, int knownPort,
                                Path keyFile, String certPem, int timeoutMs) throws Exception {
        Exception lastFailure = null;
        if (knownHost != null && knownPort > 0) {
            try {
                return AdbWirelessTransport.connect(knownHost, knownPort, keyFile, certPem, timeoutMs);
            } catch (Exception e) {
                lastFailure = e;
            }
        }

        List<Endpoint> endpoints;
        try {
            endpoints = discover(context, 5000);
        } catch (Exception discoveryError) {
            if (lastFailure != null) discoveryError.addSuppressed(lastFailure);
            throw discoveryError;
        }

        Set<String> attempted = new HashSet<>();
        if (knownHost != null && knownPort > 0) attempted.add(knownHost + ":" + knownPort);
        for (Endpoint endpoint : endpoints) {
            String address = endpoint.host.getHostAddress();
            String key = address + ":" + endpoint.port;
            if (!attempted.add(key)) continue;
            try {
                AdbTransport transport = AdbWirelessTransport.connect(address, endpoint.port, keyFile, certPem, timeoutMs);
                context.getSharedPreferences("wireless_adb", Context.MODE_PRIVATE).edit()
                        .putString("host", address).putInt("port", endpoint.port).putBoolean("paired", true).apply();
                return transport;
            } catch (Exception e) {
                lastFailure = e;
            }
        }
        IOException failure = new IOException(endpoints.isEmpty()
                ? "Не найден Redmi в Wi‑Fi-сети. Проверьте, что включена «Беспроводная отладка» и устройства в одной сети."
                : "Не удалось подключиться к найденным ADB-устройствам. Проверьте сопряжение на Redmi.");
        if (lastFailure != null) failure.initCause(lastFailure);
        throw failure;
    }

    private static List<Endpoint> discover(Context context, long timeoutMs) throws Exception {
        NsdManager nsd = (NsdManager) context.getSystemService(Context.NSD_SERVICE);
        if (nsd == null) throw new IOException("Служба обнаружения устройств Android недоступна");
        WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        WifiManager.MulticastLock lock = wifi == null ? null : wifi.createMulticastLock("CarTerminal-ADB-mDNS");
        if (lock != null) lock.acquire();
        List<Endpoint> endpoints = new ArrayList<>();
        Set<String> resolving = new HashSet<>();
        CountDownLatch discoveryFinished = new CountDownLatch(1);
        CountDownLatch resolutionsFinished = new CountDownLatch(1);
        final boolean[] discoveryStopped = {false};
        final int[] pending = {0};
        NsdManager.DiscoveryListener listener = new NsdManager.DiscoveryListener() {
            @Override public void onStartDiscoveryFailed(String serviceType, int errorCode) {
                discoveryFinished.countDown();
            }
            @Override public void onStopDiscoveryFailed(String serviceType, int errorCode) {
                discoveryFinished.countDown();
            }
            @Override public void onDiscoveryStarted(String serviceType) { }
            @Override public void onDiscoveryStopped(String serviceType) { discoveryFinished.countDown(); }
            @Override public void onServiceLost(NsdServiceInfo serviceInfo) { }
            @Override public void onServiceFound(NsdServiceInfo serviceInfo) {
                if (!TLS_CONNECT_TYPE.equals(serviceInfo.getServiceType())) return;
                String name = serviceInfo.getServiceName();
                synchronized (resolving) {
                    if (!resolving.add(name)) return;
                    pending[0]++;
                }
                nsd.resolveService(serviceInfo, new NsdManager.ResolveListener() {
                    @Override public void onResolveFailed(NsdServiceInfo ignored, int errorCode) {
                        finish();
                    }
                    @Override public void onServiceResolved(NsdServiceInfo resolved) {
                        InetAddress host = resolved.getHost();
                        int port = resolved.getPort();
                        if (host != null && port > 0 && port <= 65535) {
                            synchronized (endpoints) { endpoints.add(new Endpoint(host, port)); }
                        }
                        finish();
                    }
                    private void finish() {
                        synchronized (resolving) {
                            pending[0]--;
                            if (pending[0] == 0 && discoveryStopped[0]) resolutionsFinished.countDown();
                        }
                    }
                });
            }
        };

        try {
            nsd.discoverServices(TLS_CONNECT_TYPE, NsdManager.PROTOCOL_DNS_SD, listener);
            Thread.sleep(timeoutMs);
            try { nsd.stopServiceDiscovery(listener); } catch (IllegalArgumentException ignored) { }
            discoveryFinished.await(1500, TimeUnit.MILLISECONDS);
            synchronized (resolving) {
                discoveryStopped[0] = true;
                if (pending[0] == 0) resolutionsFinished.countDown();
            }
            resolutionsFinished.await(1500, TimeUnit.MILLISECONDS);
            synchronized (endpoints) { return new ArrayList<>(endpoints); }
        } finally {
            if (lock != null && lock.isHeld()) lock.release();
        }
    }

    private static final class Endpoint {
        final InetAddress host;
        final int port;
        Endpoint(InetAddress host, int port) { this.host = host; this.port = port; }
    }
}