package com.fkxstudios.boardcraft.pojlib;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small programmatic UI helpers keep the APK independent of a UI framework. */
final class Ui {
    static final int BACKGROUND = Color.rgb(17, 21, 28);
    static final int PANEL = Color.rgb(29, 38, 51);
    static final int TEXT = Color.rgb(242, 245, 247);
    static final int MUTED = Color.rgb(158, 172, 187);
    static final int ACCENT = Color.rgb(114, 214, 179);

    private Ui() {}

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static LinearLayout column(Context context, int padding) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        int p = dp(context, padding);
        layout.setPadding(p, p, p, p);
        layout.setBackgroundColor(BACKGROUND);
        return layout;
    }

    static LinearLayout panel(Context context) {
        LinearLayout layout = column(context, 16);
        layout.setBackgroundColor(PANEL);
        return layout;
    }

    static TextView text(Context context, String value, float size, int color) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setPadding(0, dp(context, 4), 0, dp(context, 4));
        return view;
    }

    static Button button(Context context, String label, View.OnClickListener listener) {
        Button button = new Button(context);
        button.setText(label);
        button.setAllCaps(false);
        button.setOnClickListener(listener);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, dp(context, 6), 0, 0);
        button.setLayoutParams(params);
        return button;
    }

    static void immersive(Activity activity) {
        activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        activity.getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
}
