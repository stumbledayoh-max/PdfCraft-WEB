package com.fkxstudios.boardcraft.pojlib;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;

/** Cardboard mode entry point. */
public final class CardboardActivity extends BoardCraftActivity {
    private CardboardView cardboardView;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.immersive(this);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BACKGROUND);
        cardboardView = new CardboardView(this, BoardCraftSession.controllers(this));
        root.addView(cardboardView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        Button exit = Ui.button(this, "Exit Cardboard", new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.RIGHT);
        int margin = Ui.dp(this, 12);
        params.setMargins(margin, margin, margin, margin);
        exit.setLayoutParams(params);
        exit.setTextColor(Color.WHITE);
        root.addView(exit);
        setContentView(root);
    }

    @Override protected void onResume() {
        super.onResume();
        Ui.immersive(this);
        if (cardboardView != null) cardboardView.start();
    }

    @Override protected void onPause() {
        if (cardboardView != null) cardboardView.stop();
        super.onPause();
    }
}
