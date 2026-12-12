package com.netscope.app;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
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
    private final java.util.ArrayDeque<Screen> stack = new java.util.ArrayDeque<>();

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);

        pages = new FrameLayout(this);
        root.addView(pages, new FrameLayout.LayoutParams(-1, -1));

        tabs = new TabBar(this, pages,
            new String[]{"Overview", "Devices", "Wi-Fi", "Bluetooth", "Speed"},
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

    /** Slides a detail page in over the current tab. */
    void open(Screen page) {
        Screen top = stack.isEmpty() ? screens[current] : stack.peek();
        top.hidden();
        top.setVisibility(View.GONE);
        stack.push(page);
        page.setOnScrollChangeListener((v, x, y, ox, oy) -> tabs.invalidate());
        pages.addView(page);
        page.setTranslationX(Ui.dp(this, 48));
        page.setAlpha(0);
        page.animate().translationX(0).alpha(1).setDuration(260).start();
        page.shown();
    }

    void back() {
        if (stack.isEmpty()) return;
        Screen page = stack.pop();
        page.hidden();
        pages.removeView(page);
        Screen top = stack.isEmpty() ? screens[current] : stack.peek();
        top.setVisibility(View.VISIBLE);
        top.shown();
    }

    void show(int index) {
        while (!stack.isEmpty()) back();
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
        if (current >= 0) (stack.isEmpty() ? screens[current] : stack.peek()).shown();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (current >= 0) (stack.isEmpty() ? screens[current] : stack.peek()).hidden();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        for (Screen s : screens) if (s instanceof DevicesScreen) ((DevicesScreen) s).release();
        for (Screen s : screens) if (s instanceof SpeedScreen) ((SpeedScreen) s).release();
    }

    @Override
    public void onBackPressed() {
        if (!stack.isEmpty()) back();
        else if (current != 0) show(0);
        else super.onBackPressed();
    }

}
