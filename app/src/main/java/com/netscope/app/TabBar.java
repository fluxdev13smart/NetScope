package com.netscope.app;

import android.content.Context;
import android.graphics.*;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;

/** Floating bar that blurs the page behind it (Android 12+) with a sliding selection pill. */
final class TabBar extends FrameLayout {
    interface Listener {
        void onTab(int index);
    }

    private final View behind;
    private final View pill;
    private final LinearLayout items;
    private final Path clip = new Path();
    private final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Object blurNode;
    private int selected = -1;

    TabBar(Context c, View behind, String[] names, int[] icons, Listener listener) {
        super(c);
        this.behind = behind;
        setWillNotDraw(false);
        setElevation(Ui.dp(c, 8));
        setBackground(new Ui.Glass(c, 28));
        setClipToOutline(true);

        pill = new View(c);
        Ui.Glass chosen = new Ui.Glass(c, 22);
        chosen.solid(Ui.RAISED);
        pill.setBackground(chosen);
        addView(pill, new LayoutParams(0, -1));

        items = Ui.row(c);
        addView(items, new LayoutParams(-1, -1));
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            LinearLayout item = Ui.column(c);
            item.setGravity(Gravity.CENTER);
            item.addView(Ui.icon(c, icons[i], Ui.MUTED), new LinearLayout.LayoutParams(Ui.dp(c, 24), Ui.dp(c, 24)));
            TextView label = Ui.strong(c, names[i], 11, Ui.MUTED);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.topMargin = Ui.dp(c, 4);
            item.addView(label, lp);
            item.setContentDescription(names[i]);
            Ui.pressable(item);
            item.setOnClickListener(v -> listener.onTab(index));
            items.addView(item, new LinearLayout.LayoutParams(0, -1, 1));
        }
    }

    void select(int index) {
        boolean first = selected < 0;
        selected = index;
        for (int i = 0; i < items.getChildCount(); i++) {
            LinearLayout item = (LinearLayout) items.getChildAt(i);
            int color = i == index ? Ui.ACCENT : Ui.MUTED;
            ((ImageView) item.getChildAt(0)).setColorFilter(color);
            ((TextView) item.getChildAt(1)).setTextColor(color);
        }
        post(() -> movePill(!first));
        invalidate();
    }

    private void movePill(boolean animate) {
        if (selected < 0 || getWidth() == 0) return;
        int slot = getWidth() / items.getChildCount();
        int inset = Ui.dp(getContext(), 6);
        LayoutParams p = (LayoutParams) pill.getLayoutParams();
        if (p.width != slot - inset * 2) {
            p.width = slot - inset * 2;
            p.setMargins(0, inset, 0, inset);
            pill.setLayoutParams(p);
        }
        float x = slot * selected + inset;
        if (animate) {
            pill.animate().translationX(x).setDuration(420).setInterpolator(new DecelerateInterpolator(2)).start();
        } else {
            pill.setTranslationX(x);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        clip.reset();
        float r = Ui.dp(getContext(), 28);
        clip.addRoundRect(new RectF(0, 0, w, h), r, r, Path.Direction.CW);
        post(() -> movePill(false));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.save();
        canvas.clipPath(clip);
        if (Build.VERSION.SDK_INT >= 31 && canvas.isHardwareAccelerated()) {
            if (blurNode == null) blurNode = new RenderNode("tabBlur");
            RenderNode node = (RenderNode) blurNode;
            node.setPosition(0, 0, getWidth(), getHeight());
            float radius = Ui.dp(getContext(), 18);
            node.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP));
            RecordingCanvas rc = node.beginRecording();
            rc.drawColor(Ui.BG);
            rc.translate(behind.getLeft() - getLeft(), behind.getTop() - getTop());
            behind.draw(rc);
            node.endRecording();
            canvas.drawRenderNode(node);
            tint.setColor(0xCC171A21);
        } else {
            tint.setColor(0xF5171A21);
        }
        canvas.drawPaint(tint);
        canvas.restore();
    }
}
