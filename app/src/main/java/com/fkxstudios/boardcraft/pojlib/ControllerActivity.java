package com.fkxstudios.boardcraft.pojlib;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

/** Live controller and motion-sensor diagnostic screen. */
public final class ControllerActivity extends BoardCraftActivity implements ControllerManager.Listener {
    private LinearLayout content;
    private ControllerManager controllers;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.immersive(this);
        controllers = BoardCraftSession.controllers(this);
        ScrollView scroll = new ScrollView(this);
        content = Ui.column(this, 20);
        scroll.addView(content, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        controllers.addListener(this);
        refresh();
    }

    @Override protected void onResume() {
        super.onResume();
        controllers.start();
        refresh();
    }

    @Override protected void onDestroy() {
        controllers.removeListener(this);
        super.onDestroy();
    }

    @Override public void onControllersChanged() {
        runOnUiThread(new Runnable() {
            @Override public void run() { refresh(); }
        });
    }

    private void refresh() {
        content.removeAllViews();
        content.addView(Ui.text(this, "Controller input", 26f, Ui.TEXT));
        content.addView(Ui.text(this, "Joy-Con, PlayStation and Xbox buttons, sticks, triggers and D-pad are normalized here.", 16f, Ui.MUTED));
        List<ControllerState> states = controllers.getStates();
        if (states.isEmpty()) {
            content.addView(Ui.text(this, "No gamepad detected. Pair a controller in Android Bluetooth settings, then return here.", 18f, Ui.TEXT));
        }
        for (ControllerState state : states) {
            LinearLayout panel = Ui.panel(this);
            panel.addView(Ui.text(this, state.name + "  [" + state.kind + "]", 20f, Ui.ACCENT));
            panel.addView(Ui.text(this, String.format(Locale.US,
                    "L %.2f, %.2f   R %.2f, %.2f   LT %.2f  RT %.2f",
                    state.leftX, state.leftY, state.rightX, state.rightY, state.leftTrigger, state.rightTrigger),
                    16f, Ui.TEXT));
            panel.addView(Ui.text(this, "Buttons: " + state.pressedActions(), 16f, Ui.TEXT));
            if (state.kind == ControllerState.Kind.JOYCON_LEFT || state.kind == ControllerState.Kind.JOYCON_RIGHT) {
                panel.addView(Ui.text(this, String.format(Locale.US,
                        "Accel %.2f %.2f %.2f m/s²\nGyro %.2f %.2f %.2f rad/s",
                        state.acceleration[0], state.acceleration[1], state.acceleration[2],
                        state.gyroscope[0], state.gyroscope[1], state.gyroscope[2]), 16f, Ui.TEXT));
            }
            content.addView(panel);
        }
        content.addView(Ui.button(this, "Refresh", new View.OnClickListener() {
            @Override public void onClick(View v) { controllers.refresh(); }
        }));
    }
}
