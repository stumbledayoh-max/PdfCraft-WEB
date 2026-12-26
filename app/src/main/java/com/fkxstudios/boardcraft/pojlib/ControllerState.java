package com.fkxstudios.boardcraft.pojlib;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/** Normalized state shared by the Android gamepad and Joy-Con report paths. */
public final class ControllerState {
    public enum Kind { JOYCON_LEFT, JOYCON_RIGHT, PLAYSTATION, XBOX, GENERIC }

    public enum Action {
        A, B, X, Y, LEFT_BUMPER, RIGHT_BUMPER, LEFT_TRIGGER, RIGHT_TRIGGER,
        START, SELECT, CAPTURE, LEFT_STICK, RIGHT_STICK,
        DPAD_UP, DPAD_DOWN, DPAD_LEFT, DPAD_RIGHT, HOME
    }

    public final int deviceId;
    public final String name;
    public final Kind kind;
    private final Set<Action> pressed = Collections.synchronizedSet(EnumSet.noneOf(Action.class));

    public volatile float leftX;
    public volatile float leftY;
    public volatile float rightX;
    public volatile float rightY;
    public volatile float leftTrigger;
    public volatile float rightTrigger;
    public volatile float hatX;
    public volatile float hatY;
    private volatile boolean hatActive;
    public volatile float[] acceleration = new float[3];
    public volatile float[] gyroscope = new float[3];
    public volatile long lastReportNanos;

    ControllerState(int deviceId, String name, Kind kind) {
        this.deviceId = deviceId;
        this.name = name == null ? "Unknown controller" : name;
        this.kind = kind;
    }

    public boolean isDown(Action action) {
        if (pressed.contains(action)) return true;
        if (!hatActive) return false;
        switch (action) {
            case DPAD_LEFT: return hatX < -0.5f;
            case DPAD_RIGHT: return hatX > 0.5f;
            case DPAD_UP: return hatY < -0.5f;
            case DPAD_DOWN: return hatY > 0.5f;
            default: return false;
        }
    }

    void setDown(Action action, boolean down) {
        if (down) pressed.add(action);
        else pressed.remove(action);
    }

    /** Set a hat-axis value; a zero value with active=true means centered. */
    public void setHat(float x, float y, boolean active) {
        hatX = Math.max(-1f, Math.min(1f, x));
        hatY = Math.max(-1f, Math.min(1f, y));
        hatActive = active;
    }

    public Set<Action> pressedActions() {
        synchronized (pressed) {
            EnumSet<Action> result = pressed.isEmpty()
                    ? EnumSet.noneOf(Action.class) : EnumSet.copyOf(pressed);
            if (hatActive) {
                if (hatX < -0.5f) result.add(Action.DPAD_LEFT);
                if (hatX > 0.5f) result.add(Action.DPAD_RIGHT);
                if (hatY < -0.5f) result.add(Action.DPAD_UP);
                if (hatY > 0.5f) result.add(Action.DPAD_DOWN);
            }
            return result;
        }
    }

    public void clearButtons() {
        pressed.clear();
        hatActive = false;
        hatX = 0f;
        hatY = 0f;
    }
}
