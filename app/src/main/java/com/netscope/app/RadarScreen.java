package com.netscope.app;

import android.annotation.SuppressLint;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.*;
import android.location.LocationManager;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.*;

@SuppressLint("MissingPermission") // Every path checks allowed() first.
final class RadarScreen extends Screen {
    private static final class Seen {
        String name, maker, type, services;
        int tx = 127;
        long at;
        int rssi;
        boolean paired;

        float metres() {
            // Rough log-distance estimate. Walls and bodies change it a lot.
            return (float) Math.max(.3, Math.min(30, Math.pow(10, (-59 - rssi) / 24.0)));
        }
    }

    private final BluetoothAdapter adapter;
    private final RadarView radar;
    private final TextView action;
    private final LinearLayout list;
    private final Map<String, Seen> seen = new HashMap<>();
    private boolean scanning, registered;
    private final Runnable stop = this::stopScan;
    private final Runnable redraw = new Runnable() {
        @Override
        public void run() {
            render();
            if (scanning) postDelayed(this, 1500);
        }
    };

    private final ScanCallback ble = new ScanCallback() {
        @Override
        public void onScanResult(int type, ScanResult r) {
            ScanRecord record = r.getScanRecord();
            String name = record == null ? null : record.getDeviceName();
            String maker = null;
            if (record != null && record.getManufacturerSpecificData().size() > 0) {
                maker = maker(record.getManufacturerSpecificData().keyAt(0));
            }
            found(r.getDevice(), r.getRssi(), name, maker);
            Seen s = seen.get(r.getDevice().getAddress());
            if (s != null && record != null) {
                if (record.getTxPowerLevel() > -128 && record.getTxPowerLevel() < 127) s.tx = record.getTxPowerLevel();
                if (record.getServiceUuids() != null) {
                    Set<String> names = new TreeSet<>();
                    for (android.os.ParcelUuid u : record.getServiceUuids()) {
                        String n = service((int) (u.getUuid().getMostSignificantBits() >>> 32));
                        if (n != null) names.add(n);
                    }
                    if (!names.isEmpty()) s.services = String.join(", ", names);
                }
            }
        }
    };

    private final BroadcastReceiver classic = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            if (d != null && allowed()) {
                found(d, i.getShortExtra(BluetoothDevice.EXTRA_RSSI, (short) -90), i.getStringExtra(BluetoothDevice.EXTRA_NAME), null);
            }
        }
    };

    RadarScreen(MainActivity app) {
        super(app, "Bluetooth radar", "Devices around you");
        BluetoothManager m = (BluetoothManager) app.getSystemService(Context.BLUETOOTH_SERVICE);
        adapter = m == null ? null : m.getAdapter();

        LinearLayout card = Ui.card(app);
        radar = new RadarView(app);
        card.addView(radar);
        card.addView(Ui.text(app, "Distance is a rough guess from signal strength. Direction is not measured.", 12, Ui.MUTED), Ui.fill(app, 16));
        body.addView(card, Ui.fill(app, 20));

        action = Ui.button(app, "Start scan", true);
        action.setOnClickListener(v -> toggle());
        body.addView(action, Ui.fill(app, 12));
        list = Ui.column(app);
        body.addView(list, Ui.fill(app, 4));
    }

    private boolean allowed() {
        for (String p : app.bluetoothPermissions()) if (!app.has(p)) return false;
        return true;
    }

    private void toggle() {
        if (scanning) {
            stopScan();
            return;
        }
        if (adapter == null) {
            subtitle.setText("This phone has no Bluetooth");
        } else if (!allowed()) {
            app.requestPermissions(app.bluetoothPermissions(), 2);
        } else if (!adapter.isEnabled()) {
            app.startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
        } else if (android.os.Build.VERSION.SDK_INT >= 28 && android.os.Build.VERSION.SDK_INT < 31
            && !((LocationManager) app.getSystemService(Context.LOCATION_SERVICE)).isLocationEnabled()) {
            app.startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        } else {
            startScan();
        }
    }

    private void startScan() {
        BluetoothLeScanner le = adapter.getBluetoothLeScanner();
        if (le == null) return;
        scanning = true;
        seen.clear();
        for (BluetoothDevice d : adapter.getBondedDevices()) {
            // Paired devices are listed even when out of range.
            Seen s = entry(d);
            s.paired = true;
        }
        le.startScan(null, new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), ble);
        app.registerReceiver(classic, new IntentFilter(BluetoothDevice.ACTION_FOUND));
        registered = true;
        adapter.startDiscovery();
        action.setText("Stop scan");
        subtitle.setText("Scanning…");
        radar.running(true);
        app.keepAwake(true);
        postDelayed(stop, 30000);
        post(redraw);
    }

    private void stopScan() {
        if (!scanning) return;
        scanning = false;
        removeCallbacks(stop);
        removeCallbacks(redraw);
        if (allowed()) {
            BluetoothLeScanner le = adapter.getBluetoothLeScanner();
            if (le != null) le.stopScan(ble);
            adapter.cancelDiscovery();
        }
        if (registered) app.unregisterReceiver(classic);
        registered = false;
        action.setText("Scan again");
        radar.running(false);
        app.keepAwake(false);
        render();
    }

    private Seen entry(BluetoothDevice d) {
        Seen s = seen.get(d.getAddress());
        if (s == null) {
            seen.put(d.getAddress(), s = new Seen());
            s.rssi = -127;
        }
        if (s.name == null) s.name = d.getName();
        if (s.type == null) s.type = type(d.getBluetoothClass());
        return s;
    }

    private void found(BluetoothDevice d, int rssi, String name, String maker) {
        if (!scanning) return;
        Seen s = entry(d);
        // Smooth the jumpy signal readings.
        s.rssi = s.rssi == -127 ? rssi : Math.round(s.rssi * .7f + rssi * .3f);
        if (name != null) s.name = name;
        if (maker != null) s.maker = maker;
        s.at = System.currentTimeMillis();
    }

    /** Standard Bluetooth service numbers. */
    private static String service(int id) {
        switch (id) {
            case 0x180D: return "Heart rate";
            case 0x180F: return "Battery";
            case 0x1812: return "Input device";
            case 0x181A: return "Environment sensor";
            case 0x1826: return "Fitness machine";
            case 0x110B: return "Audio";
            case 0xFE2C: return "Fast Pair";
            case 0xFD5A: return "SmartTag";
            case 0xFEED: return "Tile tracker";
            default: return null;
        }
    }

    private static String type(BluetoothClass c) {
        if (c == null) return null;
        switch (c.getMajorDeviceClass()) {
            case BluetoothClass.Device.Major.PHONE: return "Phone";
            case BluetoothClass.Device.Major.COMPUTER: return "Computer";
            case BluetoothClass.Device.Major.AUDIO_VIDEO: return "Audio or video";
            case BluetoothClass.Device.Major.WEARABLE: return "Wearable";
            case BluetoothClass.Device.Major.PERIPHERAL: return "Keyboard or mouse";
            case BluetoothClass.Device.Major.HEALTH: return "Health device";
            default: return null;
        }
    }

    /** Company identifiers assigned by the Bluetooth SIG. */
    private static String maker(int id) {
        switch (id) {
            case 0x004C: return "Apple";
            case 0x0075: return "Samsung";
            case 0x0006: return "Microsoft";
            case 0x00E0: return "Google";
            case 0x038F: return "Xiaomi";
            case 0x027D: return "Huawei";
            case 0x012D: return "Sony";
            case 0x009E: return "Bose";
            case 0x0087: return "Garmin";
            case 0x0057: return "Harman (JBL)";
            case 0x0171: return "Amazon";
            default: return null;
        }
    }

    private void render() {
        List<Map.Entry<String, Seen>> all = new ArrayList<>(seen.entrySet());
        Collections.sort(all, (a, b) -> b.getValue().rssi - a.getValue().rssi);
        List<RadarView.Blip> blips = new ArrayList<>();
        list.removeAllViews();
        for (Map.Entry<String, Seen> e : all) {
            Seen s = e.getValue();
            boolean near = s.rssi > -127;
            if (near) blips.add(new RadarView.Blip(e.getKey(), s.metres()));
            LinearLayout box = Ui.card(app);
            int p = Ui.dp(app, 16);
            box.setPadding(p, p, p, p);
            LinearLayout head = Ui.row(app);
            head.addView(Ui.strong(app, s.name != null ? s.name : "Unnamed device", 15, Ui.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
            head.addView(Ui.strong(app, near ? String.format(Locale.US, "~%.1f m", s.metres()) : "Not in range", 14, near ? NetInfo.color(s.rssi) : Ui.MUTED));
            LinearLayout words = Ui.column(app);
            words.addView(head);
            List<String> facts = new ArrayList<>();
            if (s.maker != null) facts.add(s.maker);
            if (s.type != null) facts.add(s.type);
            if (s.paired) facts.add("Paired");
            if (near) facts.add(s.rssi + " dBm");
            words.addView(Ui.text(app, String.join(" · ", facts), 13, Ui.SECOND), Ui.fill(app, 8));
            if (s.services != null) words.addView(Ui.text(app, s.services, 13, Ui.SECOND), Ui.fill(app, 4));
            words.addView(Ui.text(app, e.getKey() + (s.tx != 127 ? " · sends at " + s.tx + " dBm" : ""), 12, Ui.MUTED), Ui.fill(app, 4));
            String look = (s.name + " " + s.type + " " + s.services).toLowerCase(Locale.ROOT);
            String kind = look.matches(".*(watch|band|heart).*") ? "watch" : look.matches(".*(buds|pods|headphone|wh-|audio).*") ? "headphones"
                : look.matches(".*(tag|tile|tracker).*") ? "tag" : look.contains("tv") ? "tv" : s.type != null ? s.type : "device";
            LinearLayout line = Ui.row(app);
            line.addView(Art.view(app, kind), new LinearLayout.LayoutParams(Ui.dp(app, 48), Ui.dp(app, 48)));
            LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(0, -2, 1);
            wp.leftMargin = Ui.dp(app, 12);
            line.addView(words, wp);
            box.addView(line);
            list.addView(box, Ui.fill(app, 8));
        }
        radar.set(blips);
        subtitle.setText(blips.size() + (blips.size() == 1 ? " device" : " devices") + " in range" + (scanning ? ", scanning…" : ""));
    }

    @Override
    void permissionsChanged() {
        if (getVisibility() == VISIBLE && !scanning && adapter != null && allowed() && adapter.isEnabled()) startScan();
    }

    @Override
    void hidden() {
        stopScan();
    }
}
