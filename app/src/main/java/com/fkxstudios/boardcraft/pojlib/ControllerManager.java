package com.fkxstudios.boardcraft.pojlib;

import android.content.Context;
import android.hardware.input.InputManager;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Android gamepad normalization for Joy-Con, DualShock/DualSense and Xbox devices.
 * Android supplies buttons and sticks through InputDevice; BoardCraft keeps one
 * common action model so the Cardboard renderer does not need device-specific code.
 */
public final class ControllerManager {
    public interface Listener { void onControllersChanged(); }

    private final Context context;
    private final Map<Integer, ControllerState> states = new HashMap<Integer, ControllerState>();
    private final Set<Integer> inputDeviceIds = new HashSet<Integer>();
    private final List<Listener> listeners = new ArrayList<Listener>();
    private InputManager inputManager;
    private InputManager.InputDeviceListener deviceListener;
    private boolean started;

    public ControllerManager(Context context) {
        Context application = context.getApplicationContext();
        this.context = application == null ? context : application;
    }

    public synchronized void addListener(Listener listener) {
        if (!listeners.contains(listener)) listeners.add(listener);
    }

    public synchronized void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    public void start() {
        if (started) return;
        started = true;
        inputManager = (InputManager) context.getSystemService(Context.INPUT_SERVICE);
        deviceListener = new InputManager.InputDeviceListener() {
            @Override public void onInputDeviceAdded(int id) { refresh(); }
            @Override public void onInputDeviceRemoved(int id) {
                synchronized (ControllerManager.this) {
                    inputDeviceIds.remove(id);
                    states.remove(id);
                }
                notifyListeners();
            }
            @Override public void onInputDeviceChanged(int id) { refresh(); }
        };
        if (inputManager != null) inputManager.registerInputDeviceListener(deviceListener, null);
        refresh();
    }

    public void stop() {
        if (!started) return;
        started = false;
        if (inputManager != null && deviceListener != null) {
            inputManager.unregisterInputDeviceListener(deviceListener);
        }
        deviceListener = null;
        inputManager = null;
    }

    public final void refresh() {
        List<InputDevice> devices = new ArrayList<InputDevice>();
        Set<Integer> present = new HashSet<Integer>();
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice device = InputDevice.getDevice(id);
            if (device != null && isGamepad(device)) {
                devices.add(device);
                present.add(id);
            }
        }
        synchronized (this) {
            for (InputDevice device : devices) {
                inputDeviceIds.add(device.getId());
                stateFor(device);
            }
            Iterator<Integer> iterator = inputDeviceIds.iterator();
            while (iterator.hasNext()) {
                int id = iterator.next();
                if (!present.contains(id)) {
                    states.remove(id);
                    iterator.remove();
                }
            }
        }
        notifyListeners();
    }

    public static boolean isGamepad(InputDevice device) {
        if (device == null) return false;
        int sources = device.getSources();
        if ((sources & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                || (sources & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK) return true;
        String name = device.getName();
        if (name == null) return false;
        String n = name.toLowerCase(Locale.ROOT);
        return n.contains("joy-con") || n.contains("joycon") || n.contains("dualshock")
                || n.contains("dualsense") || n.contains("playstation") || n.contains("xbox")
                || n.contains("wireless controller") || n.contains("nintendo switch");
    }

    public static ControllerState.Kind classifyName(String name) {
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        boolean joycon = n.contains("joy-con") || n.contains("joycon")
                || n.contains("nintendo switch joy");
        if (joycon) {
            if (n.contains("left") || n.endsWith(" l") || n.endsWith("(l)")) {
                return ControllerState.Kind.JOYCON_LEFT;
            }
            if (n.contains("right") || n.endsWith(" r") || n.endsWith("(r)")) {
                return ControllerState.Kind.JOYCON_RIGHT;
            }
            return ControllerState.Kind.JOYCON_LEFT;
        }
        // Check Xbox before the generic "Wireless Controller" PlayStation name:
        // Xbox devices are commonly named "Xbox Wireless Controller".
        if (n.contains("xbox")) return ControllerState.Kind.XBOX;
        if (n.contains("dualshock") || n.contains("dualsense") || n.contains("playstation")
                || n.contains("wireless controller") || n.contains("sony")) {
            return ControllerState.Kind.PLAYSTATION;
        }
        return ControllerState.Kind.GENERIC;
    }

    /** Must be called while holding this manager's monitor. */
    private ControllerState stateFor(InputDevice device) {
        ControllerState state = states.get(device.getId());
        if (state == null) {
            state = new ControllerState(device.getId(), device.getName(), classifyName(device.getName()));
            states.put(device.getId(), state);
        }
        return state;
    }

    public synchronized ControllerState getState(int deviceId) {
        return states.get(deviceId);
    }

    /** Add a state received through the Joy-Con HID profile rather than InputDevice. */
    public void putExternalState(String key, ControllerState state) {
        if (key == null || state == null) return;
        int id = externalId(key);
        synchronized (this) { states.put(id, state); }
        notifyListeners();
    }

    public void removeExternalState(String key) {
        if (key == null) return;
        synchronized (this) { states.remove(externalId(key)); }
        notifyListeners();
    }

    private static int externalId(String key) {
        return 0x40000000 | (key.hashCode() & 0x3fffffff);
    }

    public synchronized List<ControllerState> getStates() {
        List<ControllerState> result = new ArrayList<ControllerState>(states.values());
        Collections.sort(result, new Comparator<ControllerState>() {
            @Override public int compare(ControllerState a, ControllerState b) {
                return a.name.compareToIgnoreCase(b.name);
            }
        });
        return result;
    }

    public boolean dispatchKey(KeyEvent event) {
        if (event == null || event.getDevice() == null || !isGamepad(event.getDevice())) return false;
        ControllerState.Action action = actionForKey(event.getKeyCode());
        if (action == null) return false;
        ControllerState state;
        synchronized (this) { state = stateFor(event.getDevice()); }
        // ACTION_MULTIPLE is a repeated press, not a release.
        state.setDown(action, event.getAction() != KeyEvent.ACTION_UP);
        notifyListeners();
        return true;
    }

    public boolean dispatchMotion(MotionEvent event) {
        if (event == null || event.getDevice() == null || !isGamepad(event.getDevice())) return false;
        ControllerState state;
        synchronized (this) { state = stateFor(event.getDevice()); }

        if (hasAxis(event, MotionEvent.AXIS_X)) state.leftX = clamp(axis(event, MotionEvent.AXIS_X), -1f, 1f);
        if (hasAxis(event, MotionEvent.AXIS_Y)) state.leftY = clamp(axis(event, MotionEvent.AXIS_Y), -1f, 1f);

        // Most Android gamepads use Z/RZ for the right stick. Some use RX/RY;
        // motion-range minima distinguish those sticks from 0..1 trigger axes.
        int rightXAxis = chooseRightAxis(event, MotionEvent.AXIS_Z, MotionEvent.AXIS_RX);
        int rightYAxis = chooseRightAxis(event, MotionEvent.AXIS_RZ, MotionEvent.AXIS_RY);
        if (rightXAxis >= 0) state.rightX = clamp(axis(event, rightXAxis), -1f, 1f);
        if (rightYAxis >= 0) state.rightY = clamp(axis(event, rightYAxis), -1f, 1f);

        int leftTriggerAxis = chooseTriggerAxis(event, MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_BRAKE);
        int rightTriggerAxis = chooseTriggerAxis(event, MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_GAS);
        if (leftTriggerAxis >= 0) state.leftTrigger = clamp(axis(event, leftTriggerAxis), 0f, 1f);
        if (rightTriggerAxis >= 0) state.rightTrigger = clamp(axis(event, rightTriggerAxis), 0f, 1f);

        boolean hasHatX = hasAxis(event, MotionEvent.AXIS_HAT_X);
        boolean hasHatY = hasAxis(event, MotionEvent.AXIS_HAT_Y);
        if (hasHatX || hasHatY) {
            state.setHat(hasHatX ? axis(event, MotionEvent.AXIS_HAT_X) : 0f,
                    hasHatY ? axis(event, MotionEvent.AXIS_HAT_Y) : 0f, true);
        } else {
            state.setHat(0f, 0f, false);
        }
        notifyListeners();
        return true;
    }

    private static int chooseRightAxis(MotionEvent event, int primary, int alternate) {
        boolean primaryPresent = hasAxis(event, primary);
        boolean alternatePresent = hasAxis(event, alternate);
        if (!primaryPresent) return alternatePresent ? alternate : -1;
        if (!alternatePresent) return primary;
        // A negative minimum is characteristic of a stick; triggers normally
        // start at zero. Prefer the alternate only when the primary looks like a trigger.
        return isTriggerRange(event, primary) && !isTriggerRange(event, alternate) ? alternate : primary;
    }

    private static int chooseTriggerAxis(MotionEvent event, int primary, int alternate) {
        if (hasAxis(event, primary)) return primary;
        return hasAxis(event, alternate) ? alternate : -1;
    }

    private static boolean isTriggerRange(MotionEvent event, int axis) {
        try {
            InputDevice.MotionRange range = event.getDevice().getMotionRange(axis);
            return range != null && range.getMin() >= 0f;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static boolean hasAxis(MotionEvent event, int axis) {
        try {
            return event.getDevice().getMotionRange(axis) != null;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static float axis(MotionEvent event, int axis) {
        try {
            return event.getAxisValue(axis);
        } catch (RuntimeException ignored) {
            return 0f;
        }
    }

    private static float clamp(float value, float min, float max) {
        if (Float.isNaN(value)) return 0f;
        return Math.max(min, Math.min(max, value));
    }

    /**
     * Map Android's standardized gamepad keycodes. Android has already translated
     * the physical PlayStation and Xbox buttons to these keycodes on supported
     * devices; keeping one mapping avoids device-specific face-button guesses.
     */
    public static ControllerState.Action actionForKey(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER: return ControllerState.Action.A;
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_BACK: return ControllerState.Action.B;
            case KeyEvent.KEYCODE_BUTTON_X: return ControllerState.Action.X;
            case KeyEvent.KEYCODE_BUTTON_Y: return ControllerState.Action.Y;
            case KeyEvent.KEYCODE_BUTTON_L1: return ControllerState.Action.LEFT_BUMPER;
            case KeyEvent.KEYCODE_BUTTON_R1: return ControllerState.Action.RIGHT_BUMPER;
            case KeyEvent.KEYCODE_BUTTON_L2: return ControllerState.Action.LEFT_TRIGGER;
            case KeyEvent.KEYCODE_BUTTON_R2: return ControllerState.Action.RIGHT_TRIGGER;
            case KeyEvent.KEYCODE_BUTTON_START: return ControllerState.Action.START;
            case KeyEvent.KEYCODE_BUTTON_SELECT: return ControllerState.Action.SELECT;
            case KeyEvent.KEYCODE_BUTTON_MODE:
            case KeyEvent.KEYCODE_HOME: return ControllerState.Action.HOME;
            case KeyEvent.KEYCODE_BUTTON_THUMBL: return ControllerState.Action.LEFT_STICK;
            case KeyEvent.KEYCODE_BUTTON_THUMBR: return ControllerState.Action.RIGHT_STICK;
            case KeyEvent.KEYCODE_DPAD_UP: return ControllerState.Action.DPAD_UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return ControllerState.Action.DPAD_DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT: return ControllerState.Action.DPAD_LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return ControllerState.Action.DPAD_RIGHT;
            default: return null;
        }
    }

    public void setJoyConMotion(int deviceId, float[] acceleration, float[] gyroscope) {
        ControllerState state;
        synchronized (this) { state = states.get(deviceId); }
        if (state == null) return;
        state.acceleration = copy3(acceleration);
        state.gyroscope = copy3(gyroscope);
        state.lastReportNanos = System.nanoTime();
        notifyListeners();
    }

    private static float[] copy3(float[] source) {
        float[] result = new float[3];
        if (source != null) System.arraycopy(source, 0, result, 0, Math.min(3, source.length));
        return result;
    }

    private void notifyListeners() {
        List<Listener> copy;
        synchronized (this) { copy = new ArrayList<Listener>(listeners); }
        for (Listener listener : copy) listener.onControllersChanged();
    }
}
