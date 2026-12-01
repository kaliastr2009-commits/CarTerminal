package com.carterminal.common;
import android.content.Context;
import android.net.wifi.WifiManager;
import android.net.DhcpInfo;
public final class Discovery {
    public static String findPhone(Context context) {
        WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wifi == null) return null;
        DhcpInfo info = wifi.getDhcpInfo();
        if (info == null || info.gateway == 0) return null;
        int ip = info.gateway;
        return (ip & 255) + "." + ((ip >>> 8) & 255) + "." + ((ip >>> 16) & 255) + "." + ((ip >>> 24) & 255);
    }
}
