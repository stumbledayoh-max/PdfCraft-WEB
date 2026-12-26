package com.fkxstudios.boardcraft.pojlib;

import android.app.Activity;
import android.view.KeyEvent;
import android.view.MotionEvent;

/** Shared gamepad dispatch for every BoardCraft screen. */
public class BoardCraftActivity extends Activity {
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (BoardCraftSession.controllers(this).dispatchKey(event)) return true;
        return super.dispatchKeyEvent(event);
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (BoardCraftSession.controllers(this).dispatchMotion(event)) return true;
        return super.dispatchGenericMotionEvent(event);
    }
}
