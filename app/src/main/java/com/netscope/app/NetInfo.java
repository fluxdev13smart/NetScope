package com.netscope.app;

import android.content.Context;
import android.net.*;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;

import java.net.Inet4Address;
import java.net.InetAddress;

/** A snapshot of the current Wi-Fi connection, read entirely on the phone. */
final class NetInfo {
    boolean connected;
    String ssid, bssid, ip, ipv6, gateway, dns, mask, standard, security;
    int rxMbps, txMbps;
    int rssi = -127, linkMbps, frequency, prefix = 24;

    @SuppressWarnings("deprecation")
    static NetInfo read(Context c) {
        NetInfo n = new NetInfo();
        ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        for (Network net : cm.getAllNetworks()) {
            NetworkCapabilities caps = cm.getNetworkCapabilities(net);
            if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue;
            LinkProperties lp = cm.getLinkProperties(net);
            if (lp == null) continue;
            n.connected = true;
            for (LinkAddress a : lp.getLinkAddresses()) {
                if (a.getAddress() instanceof Inet4Address) {
                    n.ip = a.getAddress().getHostAddress();
                    n.prefix = a.getPrefixLength();
                    n.mask = mask(n.prefix);
                } else if (!a.getAddress().isLinkLocalAddress()) {
                    n.ipv6 = a.getAddress().getHostAddress();
                }
            }
            for (RouteInfo r : lp.getRoutes()) {
                if (r.isDefaultRoute() && r.getGateway() instanceof Inet4Address) {
                    n.gateway = r.getGateway().getHostAddress();
                }
            }
            StringBuilder dns = new StringBuilder();
            for (InetAddress a : lp.getDnsServers()) {
                if (dns.length() > 0) dns.append('\n');
                dns.append(a.getHostAddress());
            }
            if (dns.length() > 0) n.dns = dns.toString();
        }
        if (!n.connected) return n;
        WifiManager w = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        WifiInfo i = w == null ? null : w.getConnectionInfo();
        if (i != null) {
            n.rssi = i.getRssi();
            n.linkMbps = i.getLinkSpeed();
            n.frequency = i.getFrequency();
            String s = i.getSSID();
            if (s != null && !s.contains("unknown ssid") && !s.equals("0x")) n.ssid = s.replaceAll("^\"|\"$", "");
            String b = i.getBSSID();
            // Android returns a placeholder without location access.
            if (b != null && !b.equals("02:00:00:00:00:00")) n.bssid = b.toUpperCase(java.util.Locale.ROOT);
            if (Build.VERSION.SDK_INT >= 29) {
                n.rxMbps = i.getRxLinkSpeedMbps();
                n.txMbps = i.getTxLinkSpeedMbps();
            }
            if (Build.VERSION.SDK_INT >= 31) {
                int k = i.getCurrentSecurityType();
                n.security = k == 0 ? "Open" : k == 1 ? "WEP (weak)" : k == 2 ? "WPA/WPA2" : k == 4 ? "WPA3"
                    : k == 6 ? "Enhanced open" : k == 3 || k == 5 || k == 9 ? "Enterprise" : null;
            }
            if (Build.VERSION.SDK_INT >= 30) {
                int t = i.getWifiStandard();
                n.standard = t == 4 ? "Wi-Fi 4" : t == 5 ? "Wi-Fi 5" : t == 6 ? "Wi-Fi 6"
                    : t == 8 ? "Wi-Fi 7" : t == 1 ? "Legacy" : null;
            }
        }
        return n;
    }

    private static String mask(int prefix) {
        int m = prefix == 0 ? 0 : -1 << (32 - prefix);
        return (m >>> 24) + "." + (m >> 16 & 255) + "." + (m >> 8 & 255) + "." + (m & 255);
    }

    static int channel(int f) {
        if (f == 2484) return 14;
        if (f >= 2412 && f <= 2472) return (f - 2407) / 5;
        if (f >= 5000 && f < 5925) return (f - 5000) / 5;
        if (f >= 5955) return (f - 5950) / 5;
        return 0;
    }

    static String band(int f) {
        return f < 3000 ? "2.4 GHz" : f < 5925 ? "5 GHz" : "6 GHz";
    }

    /** 0 to 1, where -50 dBm or better is full and -90 dBm is empty. */
    static float strength(int rssi) {
        return Math.max(0, Math.min(1, (rssi + 90) / 40f));
    }

    static String quality(int rssi) {
        return rssi >= -55 ? "Excellent" : rssi >= -67 ? "Good" : rssi >= -75 ? "Fair" : "Weak";
    }

    static int color(int rssi) {
        return rssi >= -67 ? Ui.ACCENT : rssi >= -75 ? Ui.WARN : Ui.BAD;
    }
}
