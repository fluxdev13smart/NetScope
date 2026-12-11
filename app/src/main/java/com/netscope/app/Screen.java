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

    void shown() { }

    void hidden() { }

    void permissionsChanged() { }

    void animateIn() {
        for (int i = 0; i < body.getChildCount(); i++) Ui.enter(body.getChildAt(i), i);
    }
}
