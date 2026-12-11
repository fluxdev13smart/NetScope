package com.netscope.app;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

public class MainActivity extends Activity {
    private final Screen[] screens = new Screen[5];
    private FrameLayout pages;
    private TabBar tabs;
    private int current = -1;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);

        FrameLayout root = new FrameLayout(this);
        root.addView(new Backdrop(this), new FrameLayout.LayoutParams(-1, -1));

        pages = new FrameLayout(this);
        root.addView(pages, new FrameLayout.LayoutParams(-1, -1));

        tabs = new TabBar(this, pages,
            new String[]{"Home", "Devices", "Wi-Fi", "Radar", "Speed"},
            new int[]{R.drawable.ic_home, R.drawable.ic_devices, R.drawable.ic_wifi,
                R.drawable.ic_bluetooth, R.drawable.ic_gauge},
            this::show);
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-1, Ui.dp(this, 68), Gravity.BOTTOM);
        tp.setMargins(Ui.dp(this, 12), 0, Ui.dp(this, 12), Ui.dp(this, 12));
        root.addView(tabs, tp);

        // Android 15 draws edge to edge, so keep content clear of the system bars.
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            pages.setPadding(0, insets.getSystemWindowInsetTop(), 0, 0);
            tp.bottomMargin = Ui.dp(this, 12) + insets.getSystemWindowInsetBottom();
            tabs.setLayoutParams(tp);
            return insets;
        });
        setContentView(root);

        show(state == null ? 0 : state.getInt("tab", 0));
    }

    void show(int index) {
        if (index == current) return;
        if (current >= 0) {
            screens[current].hidden();
            screens[current].setVisibility(View.GONE);
        }
        current = index;
        Screen s = screens[index];
        if (s == null) {
            s = index == 0 ? new HomeScreen(this) : index == 1 ? new DevicesScreen(this)
                : index == 2 ? new WifiScreen(this) : index == 3 ? new RadarScreen(this)
                : new SpeedScreen(this);
            s.setOnScrollChangeListener((v, x, y, ox, oy) -> tabs.invalidate());
            screens[index] = s;
            pages.addView(s);
        }
        s.setVisibility(View.VISIBLE);
        s.animateIn();
        s.shown();
        tabs.select(index);
    }

    boolean has(String permission) {
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    void askLocation() {
        requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
    }

    String[] bluetoothPermissions() {
        return Build.VERSION.SDK_INT >= 31
            ? new String[]{Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT}
            : new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        for (Screen s : screens) if (s != null) s.permissionsChanged();
    }

    void keepAwake(boolean on) {
        if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", current);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (current >= 0) screens[current].shown();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (current >= 0) screens[current].hidden();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        for (Screen s : screens) if (s instanceof DevicesScreen) ((DevicesScreen) s).release();
        for (Screen s : screens) if (s instanceof SpeedScreen) ((SpeedScreen) s).release();
    }

    @Override
    public void onBackPressed() {
        if (current != 0) show(0);
        else super.onBackPressed();
    }

    /** Soft light behind the glass so the surfaces have something to catch. */
    private static final class Backdrop extends View {
        private final Paint a = new Paint(), b = new Paint();

        Backdrop(Activity c) {
            super(c);
            setBackgroundColor(Ui.BG);
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            a.setShader(new RadialGradient(w * .85f, h * .08f, w * .95f, 0x3A2F6F66, 0, Shader.TileMode.CLAMP));
            b.setShader(new RadialGradient(w * .05f, h * .62f, w * .9f, 0x30334A72, 0, Shader.TileMode.CLAMP));
        }

        @Override
        protected void onDraw(Canvas c) {
            c.drawRect(0, 0, getWidth(), getHeight(), a);
            c.drawRect(0, 0, getWidth(), getHeight(), b);
        }
    }
}
