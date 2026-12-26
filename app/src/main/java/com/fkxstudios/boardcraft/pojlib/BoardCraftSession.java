package com.fkxstudios.boardcraft.pojlib;

import android.content.Context;

/** Process-wide controllers so the launcher and Cardboard view share one input state. */
public final class BoardCraftSession {
    private static ControllerManager controllers;
    private static JoyConManager joyCon;

    private BoardCraftSession() {}

    public static synchronized ControllerManager controllers(Context context) {
        if (controllers == null) {
            controllers = new ControllerManager(context);
            controllers.start();
        }
        return controllers;
    }

    public static synchronized JoyConManager joyCon(Context context) {
        if (joyCon == null) joyCon = new JoyConManager(context, controllers(context));
        return joyCon;
    }

    public static synchronized void shutdown() {
        if (joyCon != null) joyCon.stop();
        if (controllers != null) controllers.stop();
        joyCon = null;
        controllers = null;
    }
}
