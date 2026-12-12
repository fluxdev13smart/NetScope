package com.netscope.app;

import android.content.Context;
import android.graphics.*;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Rolling line chart for up to two series. */
final class GraphView extends View {
    private static final int KEEP = 60;
    private final List<Float> first = new ArrayList<>(), second = new ArrayList<>();
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final String unit;
    private final float floor, minTop;
    private int colorA = Ui.ACCENT, colorB = Ui.UP;

    GraphView(Context c, String unit, float floor, float minTop) {
        super(c);
        this.unit = unit;
        this.floor = floor;
        this.minTop = minTop;
    }

    void colors(int a, int b) {
        colorA = a;
        colorB = b;
    }

    void add(float a) {
        push(first, a);
    }

    void addSecond(float b) {
        push(second, b);
    }

    private void push(List<Float> list, float v) {
        list.add(v);
        if (list.size() > KEEP) list.remove(0);
        setContentDescription(Math.round(v) + " " + unit);
        invalidate();
    }

    void clear() {
        first.clear();
        second.clear();
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Ui.dp(getContext(), 120));
    }

    @Override
    protected void onDraw(Canvas c) {
        float top = minTop;
        for (float v : first) top = Math.max(top, v);
        for (float v : second) top = Math.max(top, v);
        float h = getHeight() - Ui.dp(getContext(), 4);
        float label = Ui.dp(getContext(), 14);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Ui.HAIR);
        for (int i = 0; i < 3; i++) {
            float y = label + (h - label) * i / 2;
            c.drawRect(0, y, getWidth(), y + 1, p);
        }
        p.setColor(Ui.MUTED);
        p.setTextSize(Ui.dp(getContext(), 11));
        c.drawText(Math.round(top) + " " + unit, 0, Ui.dp(getContext(), 11), p);
        series(c, first, colorA, top, label, h);
        series(c, second, colorB, top, label, h);
    }

    private void series(Canvas c, List<Float> data, int color, float top, float from, float h) {
        if (data.isEmpty()) return;
        float step = (float) getWidth() / (KEEP - 1);
        float x0 = getWidth() - step * (data.size() - 1), x = x0, y = h;
        path.rewind();
        for (int i = 0; i < data.size(); i++) {
            x = x0 + step * i;
            y = h - (h - from) * Math.max(0, Math.min(1, (data.get(i) - floor) / (top - floor)));
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Ui.dp(getContext(), 2));
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(color);
        c.drawPath(path, p);
        path.lineTo(x, h);
        path.lineTo(x0, h);
        path.close();
        p.setStyle(Paint.Style.FILL);
        p.setAlpha(28);
        c.drawPath(path, p);
        p.setAlpha(255);
        c.drawCircle(x, y, Ui.dp(getContext(), 3), p);
    }
}
