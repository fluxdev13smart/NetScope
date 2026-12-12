package com.netscope.app;

import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** A scrolling page with a title. Subclasses add their content to {@link #body}. */
abstract class Screen extends ScrollView {
    final MainActivity app;
    final LinearLayout body;
    final TextView subtitle;

    Screen(MainActivity app, String title, String sub) {
        super(app);
        this.app = app;
        setVerticalScrollBarEnabled(false);
        setClipToPadding(false);
        body = Ui.column(app);
        int side = Ui.dp(app, 20);
        body.setPadding(side, Ui.dp(app, 16), side, Ui.dp(app, 116));
        addView(body);
        body.addView(Ui.strong(app, title, 28, Ui.TEXT));
        subtitle = Ui.text(app, sub, 14, Ui.SECOND);
        body.addView(subtitle, Ui.fill(app, 8));
    }

    /** Pages opened on top of a tab start with a back control. */
    void addBack() {
        TextView back = Ui.chip(app, "Back");
        back.setOnClickListener(v -> app.back());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.bottomMargin = Ui.dp(app, 16);
        body.addView(back, 0, p);
    }

    void shown() { }

    void hidden() { }

    void permissionsChanged() { }

    void animateIn() {
        for (int i = 0; i < body.getChildCount(); i++) Ui.enter(body.getChildAt(i), i);
    }
}
