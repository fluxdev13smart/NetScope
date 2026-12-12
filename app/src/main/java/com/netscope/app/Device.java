package com.netscope.app;

import android.graphics.Bitmap;

import java.util.*;

/** Everything learned about one device on the network. */
final class Device {
    final String ip;
    String name, host, maker, model, mac, server, title;
    final Set<String> services = new TreeSet<>();
    final Set<Integer> ports = new TreeSet<>();
    Bitmap icon;
    boolean self, router, isNew;
    int ttl;
    float pingMs = -1;
    long firstSeen;

    Device(String ip) {
        this.ip = ip;
    }

    int order() {
        int v = 0;
        for (String s : ip.split("\\.")) v = v << 8 | Integer.parseInt(s);
        return v;
    }

    private String everything() {
        return (name + " " + host + " " + model + " " + maker + " " + server + " " + title + " " + services).toLowerCase(Locale.ROOT);
    }

    private static boolean has(String all, String... words) {
        for (String w : words) if (all.contains(w)) return true;
        return false;
    }

    String kind() {
        if (router) return "Router";
        String all = everything();
        if (self) return "Phone";
        if (has(all, "playstation", "ps4", "ps5", "xbox", "nintendo")) return "Game console";
        if (ports.contains(9100) || has(all, "printer", "_ipp", "laserjet", "officejet", "epson")) return "Printer";
        if (has(all, "ipad", "tablet", "galaxy-tab")) return "Tablet";
        if (has(all, "watch")) return "Watch";
        if (has(all, "homepod", "audioaccessory", "sonos", "speaker", "echo", "nest-audio", "google home")) return "Speaker";
        if (has(all, "appletv", "apple tv", "googlecast", "androidtv", "bravia", "smarttv", "[tv]", "webos", "tizen", "roku", "chromecast", "mediarenderer", "fire tv", "_amzn-wplay")) return "TV or streamer";
        if (ports.contains(554) || has(all, "camera", "ipcam", "hikvision", "dahua")) return "Camera";
        if (ports.contains(62078) || has(all, "iphone", "android", "galaxy", "pixel", "redmi", "oneplus", "huawei-p")) return "Phone";
        if (has(all, "macbook", "laptop")) return "Laptop";
        if (has(all, "synology", "qnap", "diskstation", "_afpovertcp")) return "Server or NAS";
        if (ports.contains(445) || ports.contains(139) || has(all, "desktop-", "imac", "macmini", "_smb", "_workstation")) return "Computer";
        if (has(all, "_hap", "tuya", "esp_", "esp-", "shelly", "tasmota", "philips hue", "plug", "bulb")) return "Smart home";
        if (ports.contains(22)) return "Computer";
        return "Device";
    }

    /** Best guess at who made it, from what the device says about itself. */
    String make() {
        if (maker != null) return maker;
        String all = everything();
        String[][] hints = {{"iphone", "Apple"}, {"ipad", "Apple"}, {"macbook", "Apple"}, {"imac", "Apple"}, {"appletv", "Apple"},
            {"apple tv", "Apple"}, {"audioaccessory", "Apple"}, {"homepod", "Apple"}, {"_airplay", "Apple compatible"},
            {"galaxy", "Samsung"}, {"samsung", "Samsung"}, {"tizen", "Samsung"}, {"redmi", "Xiaomi"}, {"xiaomi", "Xiaomi"},
            {"huawei", "Huawei"}, {"honor", "Honor"}, {"oneplus", "OnePlus"}, {"pixel", "Google"}, {"chromecast", "Google"},
            {"google", "Google"}, {"bravia", "Sony"}, {"playstation", "Sony"}, {"xbox", "Microsoft"}, {"nintendo", "Nintendo"},
            {"webos", "LG"}, {"echo", "Amazon"}, {"fire tv", "Amazon"}, {"_amzn", "Amazon"}, {"sonos", "Sonos"},
            {"hikvision", "Hikvision"}, {"synology", "Synology"}, {"desktop-", "Windows PC"}};
        for (String[] h : hints) if (all.contains(h[0])) return h[1];
        return null;
    }

    String system() {
        String all = everything();
        if (ttl > 64 && ttl <= 128) return "Windows (guess)";
        if (ttl > 128) return "Network equipment (guess)";
        if (has(all, "iphone", "ipad")) return "iOS (guess)";
        if (has(all, "macbook", "imac", "macmini")) return "macOS (guess)";
        if (has(all, "android", "galaxy", "pixel")) return "Android (guess)";
        return ttl > 0 ? "Linux, Android or Apple (guess)" : null;
    }

    String label() {
        if (name != null) return name;
        if (host != null) return host;
        String m = make();
        return m != null ? m + " " + kind().toLowerCase(Locale.ROOT) : kind();
    }

    /** A stable key for nicknames and "new device" tracking. */
    String key() {
        return mac != null ? mac : name != null ? name : host != null ? host : ip;
    }

    static String portName(int port) {
        switch (port) {
            case 21: return "FTP";
            case 22: return "SSH";
            case 23: return "Telnet";
            case 25: return "Mail";
            case 53: return "DNS";
            case 80: return "Web";
            case 110: return "POP3";
            case 139: return "NetBIOS";
            case 143: return "IMAP";
            case 443: return "Secure web";
            case 445: return "File sharing";
            case 548: return "Apple file sharing";
            case 554: return "Video stream";
            case 631: return "Printing";
            case 1883: return "MQTT";
            case 3306: return "MySQL";
            case 3389: return "Remote desktop";
            case 5000: return "AirPlay or UPnP";
            case 5900: return "Screen sharing";
            case 7000: return "AirPlay";
            case 8009: return "Google Cast";
            case 8080: return "Web (alternate)";
            case 8443: return "Secure web (alternate)";
            case 9100: return "Raw printing";
            case 32400: return "Plex";
            case 62078: return "iPhone sync";
            default: return "Port " + port;
        }
    }
}
