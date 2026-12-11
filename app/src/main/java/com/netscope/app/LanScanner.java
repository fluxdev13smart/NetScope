package com.netscope.app;

import android.content.Context;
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
    static final class Device {
        final String ip;
        String name, maker, model;
        final Set<String> services = new TreeSet<>();
        final Set<Integer> ports = new TreeSet<>();
        boolean self, router;

        Device(String ip) {
            this.ip = ip;
        }

        int order() {
            return ByteOrder.value(ip);
        }

        private boolean says(String... words) {
            String all = (name + " " + model + " " + maker + " " + services).toLowerCase(Locale.ROOT);
            for (String w : words) if (all.contains(w)) return true;
            return false;
        }

        String kind() {
            if (router) return "Router";
            if (self) return "This phone";
            if (ports.contains(9100) || ports.contains(631) || says("printer", "_ipp", "laserjet")) return "Printer";
            if (says("googlecast", "androidtv", "bravia", "smarttv", "[tv]", "roku", "chromecast", "mediarenderer")) return "TV or streamer";
            if (says("sonos", "speaker", "_raop", "homepod", "spotify")) return "Speaker";
            if (ports.contains(554) || says("camera", "ipcam")) return "Camera";
            if (ports.contains(62078) || says("iphone", "ipad", "android-", "galaxy", "pixel")) return "Phone or tablet";
            if (ports.contains(445) || ports.contains(139) || ports.contains(22) || says("macbook", "desktop", "laptop", "_smb", "_workstation")) return "Computer";
            return "Device";
        }

        int icon() {
            switch (kind()) {
                case "Router": return R.drawable.ic_router;
                case "This phone":
                case "Phone or tablet": return R.drawable.ic_phone;
                case "Printer": return R.drawable.ic_printer;
                case "TV or streamer": return R.drawable.ic_tv;
                case "Speaker": return R.drawable.ic_speaker;
                case "Camera": return R.drawable.ic_camera;
                case "Computer": return R.drawable.ic_laptop;
                default: return R.drawable.ic_chip;
            }
        }
    }

    private static final class ByteOrder {
        static int value(String ip) {
            int v = 0;
            for (String s : ip.split("\\.")) v = v << 8 | Integer.parseInt(s);
            return v;
        }
    }

    interface Listener {
        void progress(int done, int total);
        void changed(List<Device> devices);
        void finished();
    }

    private static final int[] PORTS = {80, 443, 22, 53, 445, 139, 554, 631, 9100, 8009, 8080, 62078};
    private static final String[] SERVICES = {"_googlecast._tcp", "_airplay._tcp", "_raop._tcp", "_ipp._tcp",
        "_printer._tcp", "_smb._tcp", "_http._tcp", "_spotify-connect._tcp", "_androidtvremote2._tcp",
        "_companion-link._tcp", "_workstation._tcp"};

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
        publish();
        if (!cancelled) listener.finished();
    }

    private void probe(String ip) {
        if (cancelled) return;
        boolean alive = ping(ip);
        Set<Integer> open = new TreeSet<>();
        for (int port : PORTS) {
            if (cancelled) return;
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress(ip, port), alive ? 300 : 180);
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
        String netbios = netbios(ip);
        String host = null;
        try {
            String h = InetAddress.getByName(ip).getCanonicalHostName();
            if (!h.equals(ip)) host = h.replaceAll("\\.(lan|local|home|localdomain)$", "");
        } catch (Exception ignored) {
            // No reverse DNS entry.
        }
        synchronized (this) {
            d.ports.addAll(open);
            if (d.name == null) d.name = netbios != null ? netbios : host;
        }
        publish();
    }

    private boolean ping(String ip) {
        Process p = null;
        try {
            p = new ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "1", ip).redirectErrorStream(true).start();
            return p.waitFor(1500, TimeUnit.MILLISECONDS) && p.exitValue() == 0;
        } catch (Exception e) {
            return false;
        } finally {
            if (p != null) p.destroy();
        }
    }

    /** NetBIOS node status request, answered by Windows PCs and many NAS boxes. */
    private String netbios(String ip) {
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
            s.send(new DatagramPacket(q, q.length, InetAddress.getByName(ip), 137));
            byte[] r = new byte[1024];
            DatagramPacket in = new DatagramPacket(r, r.length);
            s.receive(in);
            if (in.getLength() < 75) return null;
            String name = new String(r, 57, 15, StandardCharsets.US_ASCII).trim();
            return name.isEmpty() ? null : name;
        } catch (Exception e) {
            return null;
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

    /** Reads a UPnP description, only from the device that announced it. */
    private void describe(String ip, String location) {
        try {
            URL u = new URL(location);
            if (!u.getProtocol().equals("http") || !u.getHost().equals(ip)) return;
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress(ip, u.getPort() < 0 ? 80 : u.getPort()), 800);
                s.setSoTimeout(800);
                String path = u.getFile().isEmpty() ? "/" : u.getFile();
                s.getOutputStream().write(("GET " + path + " HTTP/1.0\r\nHost: " + ip + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while (out.size() < 65536 && (n = s.getInputStream().read(buf)) > 0) out.write(buf, 0, n);
                String xml = out.toString("UTF-8");
                Device d = device(ip);
                synchronized (this) {
                    String name = tag(xml, "friendlyName");
                    if (name != null) d.name = name;
                    d.maker = tag(xml, "manufacturer");
                    d.model = tag(xml, "modelName");
                    if (xml.contains("MediaRenderer")) d.services.add("MediaRenderer");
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
                            String type = s.getServiceType().replaceAll("^\\.|\\._tcp\\.?$", "");
                            d.services.add(type);
                            byte[] friendly = s.getAttributes().get("fn");
                            if (friendly != null) d.name = new String(friendly, StandardCharsets.UTF_8);
                            else if (d.name == null && !type.equals("_raop")) d.name = s.getServiceName();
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
