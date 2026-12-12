package com.netscope.app;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.net.wifi.WifiManager;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds devices on the local network with ping, TCP probes, mDNS, UPnP and NetBIOS.
 * Nothing leaves the local network.
 */
final class LanScanner {
    interface Listener {
        void progress(int done, int total);
        void changed(List<Device> devices);
        void finished();
    }

    private static final int[] PORTS = {80, 443, 22, 23, 53, 445, 139, 548, 554, 631, 9100, 3389, 5000, 7000, 8009, 8080, 32400, 62078};
    private static final String[] SERVICES = {"_googlecast._tcp", "_airplay._tcp", "_raop._tcp", "_ipp._tcp",
        "_printer._tcp", "_smb._tcp", "_http._tcp", "_spotify-connect._tcp", "_androidtvremote2._tcp",
        "_companion-link._tcp", "_workstation._tcp", "_device-info._tcp", "_hap._tcp", "_amzn-wplay._tcp"};

    private final Context context;
    private final Listener listener;
    private final Map<String, Device> found = new HashMap<>();
    private volatile boolean cancelled;

    LanScanner(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    void cancel() {
        cancelled = true;
    }

    private synchronized Device device(String ip) {
        Device d = found.get(ip);
        if (d == null) found.put(ip, d = new Device(ip));
        return d;
    }

    private synchronized void publish() {
        List<Device> list = new ArrayList<>(found.values());
        Collections.sort(list, (a, b) -> Integer.compare(a.order(), b.order()));
        if (!cancelled) listener.changed(list);
    }

    /** Blocking. Scans at most the /24 around this phone. */
    void run(NetInfo net) {
        String base = net.ip.substring(0, net.ip.lastIndexOf('.') + 1);
        WifiManager wifi = (WifiManager) context.getSystemService(Context.WIFI_SERVICE);
        WifiManager.MulticastLock lock = wifi.createMulticastLock("netscope");
        lock.acquire();

        Device me = device(net.ip);
        me.self = true;
        me.name = android.os.Build.MODEL;
        if (net.gateway != null && net.gateway.startsWith(base)) device(net.gateway).router = true;
        publish();
        arp(base);

        NsdManager nsd = (NsdManager) context.getSystemService(Context.NSD_SERVICE);
        Mdns mdns = new Mdns(nsd, base);
        mdns.start();
        Thread upnp = new Thread(() -> ssdp(base));
        upnp.start();

        ExecutorService pool = Executors.newFixedThreadPool(32);
        CompletionService<Void> done = new ExecutorCompletionService<>(pool);
        for (int i = 1; i <= 254; i++) {
            final String ip = base + i;
            done.submit(() -> {
                probe(ip);
                return null;
            });
        }
        try {
            for (int i = 1; i <= 254 && !cancelled; i++) {
                done.take();
                if (!cancelled) listener.progress(i, 254);
            }
            upnp.join(4000);
        } catch (InterruptedException e) {
            cancelled = true;
        }
        pool.shutdownNow();
        mdns.stop();
        lock.release();
        arp(base);
        synchronized (this) {
            for (Device d : found.values()) if (d.maker == null) d.maker = Oui.maker(context, d.mac);
        }
        publish();
        if (!cancelled) listener.finished();
    }

    private void probe(String ip) {
        if (cancelled) return;
        Ping ping = Ping.once(ip, 64);
        boolean alive = ping.reached;
        Set<Integer> open = new TreeSet<>();
        for (int port : PORTS) {
            if (cancelled) return;
            try (Socket s = new Socket()) {
                long start = System.nanoTime();
                s.connect(new InetSocketAddress(ip, port), alive ? 300 : 160);
                if (ping.ms < 0) ping.ms = (System.nanoTime() - start) / 1e6f;
                open.add(port);
                alive = true;
            } catch (ConnectException e) {
                // A refusal still proves something is there.
                if (String.valueOf(e.getMessage()).contains("ECONNREFUSED")) alive = true;
            } catch (IOException ignored) {
                // Timed out or unreachable.
            }
        }
        boolean known;
        synchronized (this) {
            known = found.containsKey(ip);
        }
        if (!alive && !known) return;
        Device d = device(ip);
        netbios(d);
        String host = null;
        try {
            String h = InetAddress.getByName(ip).getCanonicalHostName();
            if (!h.equals(ip)) host = h.replaceAll("\\.(lan|local|home|localdomain)$", "");
        } catch (Exception ignored) {
            // No reverse DNS entry.
        }
        String page = open.contains(80) ? get(ip, 80, "/", 6000) : open.contains(8080) ? get(ip, 8080, "/", 6000) : null;
        synchronized (this) {
            d.ports.addAll(open);
            d.host = host;
            d.ttl = ping.ttl;
            d.pingMs = ping.ms;
            if (page != null) {
                Matcher server = Pattern.compile("(?im)^server:\\s*([^\r\n]{1,60})").matcher(page);
                if (server.find()) d.server = server.group(1).trim();
                Matcher title = Pattern.compile("(?is)<title>\\s*([^<]{1,60}?)\\s*</title>").matcher(page);
                if (title.find() && !title.group(1).matches("(?i).*(error|not found|forbidden|moved|redirect).*")) d.title = title.group(1);
            }
        }
        publish();
    }

    /** Older Android versions still allow reading the neighbour table. Newer ones refuse. */
    private void arp(String base) {
        try (BufferedReader in = new BufferedReader(new FileReader("/proc/net/arp"))) {
            String line;
            while ((line = in.readLine()) != null) {
                String[] f = line.split("\\s+");
                if (f.length > 3 && f[0].startsWith(base) && f[3].length() == 17 && !f[3].startsWith("00:00:00")) {
                    device(f[0]).mac = f[3].toUpperCase(Locale.ROOT);
                }
            }
        } catch (IOException ignored) {
            // Blocked on Android 10 and later.
        }
    }

    /** NetBIOS node status request, answered by Windows PCs and many NAS boxes. */
    private void netbios(Device d) {
        byte[] q = new byte[50];
        q[1] = 1;
        q[5] = 1;
        q[12] = 32;
        q[13] = 'C';
        q[14] = 'K';
        Arrays.fill(q, 15, 45, (byte) 'A');
        q[47] = 0x21;
        q[49] = 1;
        try (DatagramSocket s = new DatagramSocket()) {
            s.setSoTimeout(250);
            s.send(new DatagramPacket(q, q.length, InetAddress.getByName(d.ip), 137));
            byte[] r = new byte[1024];
            DatagramPacket in = new DatagramPacket(r, r.length);
            s.receive(in);
            if (in.getLength() < 75) return;
            String name = new String(r, 57, 15, StandardCharsets.US_ASCII).trim();
            // The hardware address follows the name table.
            int at = 57 + 18 * (r[56] & 255);
            String mac = at + 6 <= in.getLength() ? String.format(Locale.ROOT, "%02X:%02X:%02X:%02X:%02X:%02X",
                r[at] & 255, r[at + 1] & 255, r[at + 2] & 255, r[at + 3] & 255, r[at + 4] & 255, r[at + 5] & 255) : null;
            synchronized (this) {
                if (!name.isEmpty()) d.name = name;
                if (mac != null && !mac.equals("00:00:00:00:00:00")) d.mac = mac;
            }
        } catch (Exception ignored) {
            // Most devices do not speak NetBIOS.
        }
    }

    private void ssdp(String base) {
        String m = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: ssdp:all\r\n\r\n";
        Map<String, String> locations = new HashMap<>();
        try (DatagramSocket s = new DatagramSocket()) {
            s.setSoTimeout(600);
            byte[] q = m.getBytes(StandardCharsets.US_ASCII);
            s.send(new DatagramPacket(q, q.length, InetAddress.getByName("239.255.255.250"), 1900));
            long end = System.currentTimeMillis() + 3000;
            while (System.currentTimeMillis() < end && !cancelled) {
                byte[] r = new byte[2048];
                DatagramPacket in = new DatagramPacket(r, r.length);
                try {
                    s.receive(in);
                } catch (SocketTimeoutException e) {
                    continue;
                }
                String ip = in.getAddress().getHostAddress();
                if (!ip.startsWith(base)) continue;
                device(ip);
                Matcher l = Pattern.compile("(?im)^location:\\s*(\\S+)").matcher(new String(r, 0, in.getLength(), StandardCharsets.UTF_8));
                if (l.find()) locations.put(ip, l.group(1));
            }
        } catch (IOException ignored) {
            // UPnP is optional.
        }
        for (Map.Entry<String, String> e : locations.entrySet()) {
            if (cancelled) return;
            describe(e.getKey(), e.getValue());
        }
        publish();
    }

    /** Plain HTTP GET to a local device, capped in size. Returns headers and body. */
    private static String get(String ip, int port, String path, int limit) {
        byte[] data = fetch(ip, port, path, limit);
        return data == null ? null : new String(data, StandardCharsets.UTF_8);
    }

    private static byte[] fetch(String ip, int port, String path, int limit) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(ip, port), 800);
            s.setSoTimeout(800);
            s.getOutputStream().write(("GET " + path + " HTTP/1.0\r\nHost: " + ip + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            long end = System.currentTimeMillis() + 2000;
            try {
                while (out.size() < limit && System.currentTimeMillis() < end && (n = s.getInputStream().read(buf)) > 0) out.write(buf, 0, n);
            } catch (SocketTimeoutException ignored) {
                // Use what arrived.
            }
            return out.size() == 0 ? null : out.toByteArray();
        } catch (IOException e) {
            return null;
        }
    }

    /** Reads a UPnP description, only from the device that announced it. */
    private void describe(String ip, String location) {
        try {
            URL u = new URL(location);
            if (!u.getProtocol().equals("http") || !u.getHost().equals(ip)) return;
            int port = u.getPort() < 0 ? 80 : u.getPort();
            String xml = get(ip, port, u.getFile().isEmpty() ? "/" : u.getFile(), 65536);
            if (xml == null) return;
            Device d = device(ip);
            synchronized (this) {
                String name = tag(xml, "friendlyName");
                if (name != null) d.name = name;
                d.maker = tag(xml, "manufacturer");
                String model = tag(xml, "modelName"), number = tag(xml, "modelNumber");
                if (model != null) d.model = number != null && !model.contains(number) ? model + " " + number : model;
                if (xml.contains("MediaRenderer")) d.services.add("MediaRenderer");
            }
            // Many TVs and routers publish their own picture.
            Matcher icon = Pattern.compile("(?s)<icon>.*?<url>\\s*([^<]+?)\\s*</url>").matcher(xml);
            String best = null;
            while (icon.find()) {
                best = icon.group(1);
                if (best.toLowerCase(Locale.ROOT).endsWith(".png")) break;
            }
            if (best == null) return;
            URL at = new URL(u, best);
            if (!at.getHost().equals(ip)) return;
            byte[] raw = fetch(ip, at.getPort() < 0 ? 80 : at.getPort(), at.getFile(), 262144);
            if (raw == null) return;
            for (int i = 0; i + 4 <= raw.length; i++) {
                if (raw[i] == 13 && raw[i + 1] == 10 && raw[i + 2] == 13 && raw[i + 3] == 10) {
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(raw, i + 4, raw.length - i - 4, o);
                    if (o.outWidth > 0 && o.outWidth <= 512 && o.outHeight <= 512) {
                        d.icon = BitmapFactory.decodeByteArray(raw, i + 4, raw.length - i - 4);
                    }
                    break;
                }
            }
        } catch (IOException ignored) {
            // Device did not answer.
        }
    }

    private static String tag(String xml, String name) {
        Matcher m = Pattern.compile("<" + name + ">([^<]{1,80})</" + name + ">").matcher(xml);
        return m.find() ? m.group(1).trim() : null;
    }

    /** Android resolves one mDNS service at a time, so queue them. */
    private final class Mdns {
        private final NsdManager nsd;
        private final String base;
        private final ArrayDeque<NsdServiceInfo> queue = new ArrayDeque<>();
        private final List<NsdManager.DiscoveryListener> listeners = new ArrayList<>();
        private boolean resolving, stopped;

        Mdns(NsdManager nsd, String base) {
            this.nsd = nsd;
            this.base = base;
        }

        void start() {
            for (String type : SERVICES) {
                NsdManager.DiscoveryListener l = new NsdManager.DiscoveryListener() {
                    public void onStartDiscoveryFailed(String t, int c) { }
                    public void onStopDiscoveryFailed(String t, int c) { }
                    public void onDiscoveryStarted(String t) { }
                    public void onDiscoveryStopped(String t) { }
                    public void onServiceLost(NsdServiceInfo s) { }

                    public void onServiceFound(NsdServiceInfo s) {
                        synchronized (Mdns.this) {
                            queue.add(s);
                            next();
                        }
                    }
                };
                try {
                    nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, l);
                    listeners.add(l);
                } catch (RuntimeException ignored) {
                    // Too many requests or unsupported type.
                }
            }
        }

        private void apply(Device d, NsdServiceInfo s) {
            String type = s.getServiceType().replaceAll("^\\.|\\._tcp\\.?$", "");
            d.services.add(type);
            String instance = s.getServiceName();
            // Some services put the hardware address in their name.
            Matcher raop = Pattern.compile("^([0-9A-Fa-f]{12})@(.+)$").matcher(instance);
            Matcher station = Pattern.compile("^(.+?) \\[((?:[0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2})]$").matcher(instance);
            if (raop.matches()) {
                d.mac = raop.group(1).toUpperCase(Locale.ROOT).replaceAll("(..)(?!$)", "$1:");
                instance = raop.group(2);
            } else if (station.matches()) {
                d.mac = station.group(2).toUpperCase(Locale.ROOT);
                instance = station.group(1);
            }
            String friendly = text(s, "fn");
            if (friendly != null) d.name = friendly;
            else if (d.name == null) d.name = instance;
            String model = text(s, "model");
            if (model == null) model = text(s, "md");
            if (model == null) model = text(s, "am");
            if (model == null) model = text(s, "ty");
            if (model != null && d.model == null) d.model = model;
        }

        private String text(NsdServiceInfo s, String key) {
            byte[] v = s.getAttributes().get(key);
            if (v == null || v.length == 0) return null;
            String t = new String(v, StandardCharsets.UTF_8).trim();
            // Short numeric values are flags, not model names.
            return t.length() < 2 || t.matches("[0-9,.]+") ? null : t;
        }

        @SuppressWarnings("deprecation")
        private synchronized void next() {
            if (resolving || stopped || queue.isEmpty()) return;
            resolving = true;
            nsd.resolveService(queue.poll(), new NsdManager.ResolveListener() {
                public void onResolveFailed(NsdServiceInfo s, int code) {
                    release();
                }

                public void onServiceResolved(NsdServiceInfo s) {
                    InetAddress host = s.getHost();
                    if (host instanceof Inet4Address && host.getHostAddress().startsWith(base)) {
                        Device d = device(host.getHostAddress());
                        synchronized (LanScanner.this) {
                            apply(d, s);
                        }
                        publish();
                    }
                    release();
                }
            });
        }

        private synchronized void release() {
            resolving = false;
            next();
        }

        synchronized void stop() {
            stopped = true;
            for (NsdManager.DiscoveryListener l : listeners) {
                try {
                    nsd.stopServiceDiscovery(l);
                } catch (RuntimeException ignored) {
                    // Discovery never started.
                }
            }
        }
    }
}
