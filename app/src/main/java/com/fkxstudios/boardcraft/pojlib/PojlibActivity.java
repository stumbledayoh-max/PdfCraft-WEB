package com.fkxstudios.boardcraft.pojlib;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/**
 * Shows the bundled pojlib Android runtime without starting a missing Unity
 * player. A QCXR base APK can supply the Unity player libraries for a full
 * Minecraft launch; this screen never crashes by loading an absent libunity.
 */
public final class PojlibActivity extends BoardCraftActivity {
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.immersive(this);
        // This is a real pojlib entry point: it initializes the library's
        // per-application storage using the same Constants API as QCXR.
        pojlib.util.Constants.initConstants(this);

        ScrollView scroll = new ScrollView(this);
        LinearLayout content = Ui.column(this, 22);
        scroll.addView(content, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        content.addView(Ui.text(this, "pojlib runtime", 28f, Ui.TEXT));
        content.addView(Ui.text(this,
                "The pojlib Android library classes, assets and arm64 native libraries are bundled in BoardCraft. "
                        + "The QCXR input bridge is present, but it is not connected to a Unity player in this build.", 17f, Ui.TEXT));
        content.addView(Ui.text(this,
                "A complete Minecraft launch also needs the QCXR Unity player libraries. They are not present in the open-source wrapper repository, so BoardCraft does not pretend to launch them.",
                16f, Ui.MUTED));
        content.addView(Ui.button(this, "Back to BoardCraft", new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        }));
    }
}
