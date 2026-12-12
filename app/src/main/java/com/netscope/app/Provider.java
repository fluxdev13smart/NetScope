package com.netscope.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONObject;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Internet provider details and logo. Fetched on request, then kept on the phone. */
final class Provider {
    static SharedPreferences saved(Context c) {
        return c.getSharedPreferences("provider", Context.MODE_PRIVATE);
    }

    static Bitmap logo(Context c) {
        File f = new File(c.getFilesDir(), "provider-logo");
        return f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null;
    }

    /** Blocking. Returns false if the lookup failed. */
    static boolean refresh(Context c) {
        try {
            byte[] raw = download("https://ipwho.is/", 65536);
            if (raw == null) return false;
            JSONObject o = new JSONObject(new String(raw, StandardCharsets.UTF_8));
            if (!o.optBoolean("success", true)) return false;
            JSONObject link = o.optJSONObject("connection");
            if (link == null) return false;
            String isp = link.optString("isp"), domain = link.optString("domain");
            String all = (isp + " " + link.optString("org")).toLowerCase(Locale.ROOT);
            // The two main UAE providers, listed by their legal names.
            if (all.contains("integrated telecom") || all.matches("(?s).*\\bdu\\b.*")) {
                isp = "du";
                domain = "du.ae";
            } else if (all.contains("etisalat") || all.contains("emirates telecom")) {
                isp = "e& (Etisalat)";
                domain = "etisalat.ae";
            }
            JSONObject zone = o.optJSONObject("timezone");
            saved(c).edit()
                .putString("name", isp)
                .putString("org", link.optString("org"))
                .putString("asn", link.has("asn") ? "AS" + link.optString("asn") : "")
                .putString("domain", domain)
                .putString("ip", o.optString("ip"))
                .putString("place", o.optString("city") + ", " + o.optString("country"))
                .putString("zone", zone == null ? "" : zone.optString("id"))
                .apply();
            File f = new File(c.getFilesDir(), "provider-logo");
            byte[] image = findLogo(domain);
            if (image == null) f.delete();
            else try (FileOutputStream out = new FileOutputStream(f)) {
                out.write(image);
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Asks the provider's own website for the icon it publishes. */
    private static byte[] findLogo(String domain) {
        if (!domain.matches("[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")) return null;
        String[] hosts = {"https://www." + domain, "https://" + domain};
        for (String host : hosts) {
            byte[] page = download(host + "/", 600000);
            if (page != null) {
                Matcher tag = Pattern.compile("(?i)<link[^>]+rel=[\"'][^\"']*(?:apple-touch-icon|icon)[^\"']*[\"'][^>]*>")
                    .matcher(new String(page, StandardCharsets.UTF_8));
                byte[] best = null;
                int width = 0, tries = 0;
                while (tag.find() && tries++ < 6) {
                    Matcher href = Pattern.compile("(?i)href=[\"']([^\"']+)").matcher(tag.group());
                    if (!href.find()) continue;
                    try {
                        byte[] image = download(new URL(new URL(host + "/"), href.group(1)).toString(), 600000);
                        int w = width(image);
                        if (w > width) {
                            width = w;
                            best = image;
                        }
                    } catch (IOException ignored) {
                        // Try the next one.
                    }
                }
                if (best != null) return best;
            }
            for (String path : new String[]{"/apple-touch-icon.png", "/favicon.ico"}) {
                byte[] image = download(host + path, 600000);
                if (width(image) > 0) return image;
            }
        }
        return null;
    }

    private static int width(byte[] image) {
        if (image == null) return 0;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(image, 0, image.length, o);
        return o.outWidth > 0 && o.outWidth <= 1024 ? o.outWidth : 0;
    }

    private static byte[] download(String url, int limit) {
        if (!url.startsWith("https://")) return null;
        try {
            HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
            con.setConnectTimeout(5000);
            con.setReadTimeout(5000);
            con.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) NetScope");
            if (con.getResponseCode() != 200) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = con.getInputStream()) {
                byte[] buf = new byte[8192];
                int n;
                while (out.size() < limit && (n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            return out.toByteArray();
        } catch (IOException e) {
            return null;
        }
    }
}
