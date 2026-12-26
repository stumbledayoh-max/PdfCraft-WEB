package com.fkxstudios.boardcraft.pojlib;

import android.view.KeyEvent;

/** Host-side checks for Android's standardized gamepad mapping. */
public final class ControllerMappingTest {
    public static void main(String[] args) {
        testStandardButtons();
        testDeviceClassification();
        System.out.println("ControllerMappingTest: all tests passed");
    }

    private static void testStandardButtons() {
        check(ControllerManager.actionForKey(KeyEvent.KEYCODE_BUTTON_A) == ControllerState.Action.A, "A");
        check(ControllerManager.actionForKey(KeyEvent.KEYCODE_BUTTON_B) == ControllerState.Action.B, "B");
        check(ControllerManager.actionForKey(KeyEvent.KEYCODE_BUTTON_X) == ControllerState.Action.X, "X");
        check(ControllerManager.actionForKey(KeyEvent.KEYCODE_BUTTON_Y) == ControllerState.Action.Y, "Y");
        check(ControllerManager.actionForKey(KeyEvent.KEYCODE_BUTTON_L1) == ControllerState.Action.LEFT_BUMPER, "L1");
        check(ControllerManager.actionForKey(KeyEvent.KEYCODE_BUTTON_R1) == ControllerState.Action.RIGHT_BUMPER, "R1");
        check(ControllerManager.actionForKey(KeyEvent.KEYCODE_BUTTON_L2) == ControllerState.Action.LEFT_TRIGGER, "L2");
        check(ControllerManager.actionForKey(KeyEvent.KEYCODE_BUTTON_R2) == ControllerState.Action.RIGHT_TRIGGER, "R2");
        check(ControllerManager.actionForKey(KeyEvent.KEYCODE_BUTTON_START) == ControllerState.Action.START, "Start");
        check(ControllerManager.actionForKey(KeyEvent.KEYCODE_BUTTON_SELECT) == ControllerState.Action.SELECT, "Select");
        check(ControllerManager.actionForKey(KeyEvent.KEYCODE_BUTTON_MODE) == ControllerState.Action.HOME, "Mode/Home");
        check(ControllerManager.actionForKey(KeyEvent.KEYCODE_HOME) == ControllerState.Action.HOME, "Home");
        check(ControllerManager.actionForKey(KeyEvent.KEYCODE_BUTTON_THUMBL) == ControllerState.Action.LEFT_STICK, "L3");
        check(ControllerManager.actionForKey(KeyEvent.KEYCODE_BUTTON_THUMBR) == ControllerState.Action.RIGHT_STICK, "R3");
        check(ControllerManager.actionForKey(KeyEvent.KEYCODE_DPAD_UP) == ControllerState.Action.DPAD_UP, "D-pad up");
        check(ControllerManager.actionForKey(KeyEvent.KEYCODE_DPAD_DOWN) == ControllerState.Action.DPAD_DOWN, "D-pad down");
        check(ControllerManager.actionForKey(KeyEvent.KEYCODE_DPAD_LEFT) == ControllerState.Action.DPAD_LEFT, "D-pad left");
        check(ControllerManager.actionForKey(KeyEvent.KEYCODE_DPAD_RIGHT) == ControllerState.Action.DPAD_RIGHT, "D-pad right");
        check(ControllerManager.actionForKey(KeyEvent.KEYCODE_ENTER) == ControllerState.Action.A, "Enter/A");
        check(ControllerManager.actionForKey(KeyEvent.KEYCODE_BACK) == ControllerState.Action.B, "Back/B");
        check(ControllerManager.actionForKey(KeyEvent.KEYCODE_UNKNOWN) == null, "unknown key");
    }

    private static void testDeviceClassification() {
        check(ControllerManager.classifyName("Wireless Controller") == ControllerState.Kind.PLAYSTATION,
                "PlayStation generic name");
        check(ControllerManager.classifyName("DualShock 4") == ControllerState.Kind.PLAYSTATION,
                "DualShock name");
        check(ControllerManager.classifyName("DualSense Wireless Controller") == ControllerState.Kind.PLAYSTATION,
                "DualSense name");
        check(ControllerManager.classifyName("Xbox Wireless Controller") == ControllerState.Kind.XBOX,
                "Xbox must precede generic wireless-controller classification");
        check(ControllerManager.classifyName("Joy-Con (L)") == ControllerState.Kind.JOYCON_LEFT,
                "left Joy-Con");
        check(ControllerManager.classifyName("Joy-Con (R)") == ControllerState.Kind.JOYCON_RIGHT,
                "right Joy-Con");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
