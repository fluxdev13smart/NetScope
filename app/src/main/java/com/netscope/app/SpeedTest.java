package com.netscope.app;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;

/** Latency, download and upload against Cloudflare's public speed test endpoints. */
final class SpeedTest {
    interface Listener {
        void ping(int ms, int jitter);
        void speed(boolean upload, double mbps, float progress);
        void done(double down, double up, int ms, long bytes);
        void failed(String why);
    }

    private static final String HOST = "https://speed.cloudflare.com";
    private static final long SECONDS = 8, WARMUP_MS = 1500;

    private volatile boolean cancelled;
    private volatile String error;
    private long used;

    void cancel() {
        cancelled = true;
    }

    void run(Listener l) {
        try {
            long[] times = new long[6];
            for (int i = -1; i < times.length; i++) {
                if (cancelled) return;
                long start = System.nanoTime();
                HttpURLConnection c = open("/__down?bytes=0");
                check(c);
                drain(c.getInputStream(), null);
                // The first request includes connection setup, so skip it.
                if (i >= 0) times[i] = (System.nanoTime() - start) / 1_000_000;
            }
            Arrays.sort(times);
            int ping = (int) times[times.length / 2];
            long spread = 0;
            for (long t : times) spread += Math.abs(t - ping);
            l.ping(ping, (int) (spread / times.length));
            double down = measure(false, l);
            double up = measure(true, l);
            if (!cancelled) l.done(down, up, ping, used);
        } catch (Exception e) {
            if (!cancelled) l.failed(e.getMessage() != null && e.getMessage().startsWith("Server")
                ? e.getMessage() : "Could not reach the test server");
        }
    }

    private HttpURLConnection open(String path) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(HOST + path).openConnection();
        c.setConnectTimeout(6000);
        c.setReadTimeout(6000);
        c.setUseCaches(false);
        c.setRequestProperty("Accept-Encoding", "identity");
        return c;
    }

    private static void check(HttpURLConnection c) throws IOException {
        int code = c.getResponseCode();
        if (code != 200) throw new IOException("Server refused the test (" + code + "). Try again later.");
    }

    private void drain(InputStream in, AtomicLong count) throws IOException {
        byte[] buf = new byte[32768];
        try (InputStream s = in) {
            int n;
            while (!cancelled && (n = s.read(buf)) >= 0) {
                if (count != null) {
                    count.addAndGet(n);
                    if (System.nanoTime() > deadline) break;
                }
            }
        }
    }

    private volatile long deadline;

    private double measure(boolean upload, Listener l) throws IOException, InterruptedException {
        AtomicLong count = new AtomicLong();
        long start = System.nanoTime();
        deadline = start + SECONDS * 1_000_000_000L;
        error = null;
        Thread[] workers = new Thread[upload ? 3 : 4];
        for (int i = 0; i < workers.length; i++) {
            workers[i] = new Thread(() -> {
                try {
                    if (upload) send(count);
                    else while (!cancelled && System.nanoTime() < deadline) {
                        HttpURLConnection c = open("/__down?bytes=25000000");
                        check(c);
                        drain(c.getInputStream(), count);
                    }
                } catch (IOException e) {
                    error = e.getMessage();
                }
            });
            workers[i].start();
        }
        long markTime = 0, markBytes = 0;
        double mbps = 0;
        while (!cancelled && System.nanoTime() < deadline) {
            Thread.sleep(150);
            long now = System.nanoTime(), bytes = count.get();
            long ms = (now - start) / 1_000_000;
            if (markTime == 0 && ms >= WARMUP_MS) {
                markTime = now;
                markBytes = bytes;
            }
            long from = markTime == 0 ? start : markTime;
            mbps = (bytes - (markTime == 0 ? 0 : markBytes)) * 8e3 / Math.max(1, now - from);
            l.speed(upload, mbps, Math.min(1, ms / (SECONDS * 1000f)));
        }
        for (Thread t : workers) t.join(8000);
        used += count.get();
        if (!cancelled && count.get() == 0) throw new IOException(error != null ? error : "No data");
        return mbps;
    }

    private void send(AtomicLong count) throws IOException {
        byte[] block = new byte[32768];
        int size = 256 * 1024;
        while (!cancelled && System.nanoTime() < deadline) {
            long start = System.nanoTime();
            HttpURLConnection c = open("/__up");
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setFixedLengthStreamingMode(size);
            c.setRequestProperty("Content-Type", "application/octet-stream");
            try (OutputStream out = c.getOutputStream()) {
                for (int sent = 0; sent < size; sent += block.length) {
                    if (cancelled) return;
                    out.write(block, 0, Math.min(block.length, size - sent));
                    // Count as it goes so the gauge moves smoothly.
                    count.addAndGet(Math.min(block.length, size - sent));
                }
            }
            check(c);
            drain(c.getInputStream(), null);
            if (System.nanoTime() - start < 700_000_000L && size < 4 * 1024 * 1024) size *= 2;
        }
    }
}
