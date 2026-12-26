package com.fkxstudios.boardcraft.pojlib;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Context;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Optional Joy-Con HID-host connection.
 *
 * <p>Android's public BluetoothHidDevice API is the opposite role (it makes the
 * phone a HID peripheral), so it is not used here. This class tries the HID
 * control/interrupt L2CAP channels directly. Some Android Bluetooth stacks
 * reserve those channels for the system; on those devices the normal InputDevice
 * path in ControllerManager remains available and this manager reports that
 * motion is unavailable instead of pretending that phone sensors are Joy-Con
 * sensors.</p>
 */
public final class JoyConManager {
    public interface Listener {
        void onStatus(String status);
        void onControllersChanged();
    }

    private static final int HID_CONTROL_PSM = 0x11;
    private static final int HID_INTERRUPT_PSM = 0x13;
    private static final int HIDP_DATA_OUTPUT = 0xa2;
    private static final int HIDP_SET_REPORT_OUTPUT = 0x52;
    private static final int HIDP_SET_PROTOCOL_REPORT = 0x71;

    private final Context context;
    private final ControllerManager controllers;
    private final List<Listener> listeners = new ArrayList<Listener>();
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final Object connectionLock = new Object();

    private final BluetoothAdapter adapter;
    private BluetoothDevice device;
    private BluetoothSocket controlSocket;
    private BluetoothSocket interruptSocket;
    private OutputStream controlOutput;
    private OutputStream interruptOutput;
    private volatile boolean running;
    private volatile boolean left;
    private long connectionGeneration;
    private int packetCounter;
    private volatile String status = "Joy-Con motion is not connected";

    public JoyConManager(Context context, ControllerManager controllers) {
        Context application = context.getApplicationContext();
        this.context = application == null ? context : application;
        this.controllers = controllers;
        this.adapter = BluetoothAdapter.getDefaultAdapter();
    }

    public void addListener(Listener listener) {
        synchronized (listeners) {
            if (!listeners.contains(listener)) listeners.add(listener);
        }
    }

    public void removeListener(Listener listener) {
        synchronized (listeners) { listeners.remove(listener); }
    }

    public String getStatus() { return status; }
    public boolean isRunning() { return running; }
    public BluetoothDevice getDevice() { return device; }

    public static boolean isJoyConName(String name) {
        if (name == null) return false;
        String n = name.toLowerCase(Locale.ROOT);
        return n.contains("joy-con") || n.contains("joycon")
                || n.contains("nintendo switch") || n.contains("pro controller");
    }

    public static boolean isLeftName(String name) {
        if (name == null) return false;
        String n = name.toLowerCase(Locale.ROOT);
        return n.contains("left") || n.contains("(l)") || n.endsWith(" l")
                || n.contains("joy-con l") || n.contains("joycon l");
    }

    public static boolean isRightName(String name) {
        if (name == null) return false;
        String n = name.toLowerCase(Locale.ROOT);
        return n.contains("right") || n.contains("(r)") || n.endsWith(" r")
                || n.contains("joy-con r") || n.contains("joycon r");
    }

    public List<BluetoothDevice> getPairedJoyCons() {
        List<BluetoothDevice> result = new ArrayList<BluetoothDevice>();
        if (adapter == null) return result;
        try {
            for (BluetoothDevice candidate : adapter.getBondedDevices()) {
                if (isJoyConName(candidate.getName()) || isJoyConName(candidate.getAlias())) {
                    result.add(candidate);
                }
            }
        } catch (SecurityException ignored) {
            setStatus("Nearby-devices permission is required to list Joy-Cons");
        }
        return result;
    }

    public void setSide(boolean left) {
        this.left = left;
    }

    public void connect(final BluetoothDevice target) {
        if (target == null) {
            setStatus("Choose a paired Joy-Con first");
            return;
        }
        disconnect();
        final long generation;
        synchronized (connectionLock) {
            device = target;
            left = isLeftName(target.getName()) || isLeftName(target.getAlias());
            if (!left && !isRightName(target.getName()) && !isRightName(target.getAlias())) {
                // A generic Joy-Con name is ambiguous. The caller can set the side;
                // right is the safer default for the common single-controller case.
                left = false;
            }
            generation = ++connectionGeneration;
            running = true;
        }
        setStatus("Connecting to " + displayName(target) + "…");
        try {
            executor.execute(new Runnable() {
                @Override public void run() { openAndRead(target, generation); }
            });
        } catch (RuntimeException e) {
            if (isCurrent(target, generation)) {
                running = false;
                setStatus("Joy-Con connection could not be started: " + safeMessage(e));
            }
        }
    }

    public boolean pair(BluetoothDevice target) {
        if (target == null) return false;
        try {
            return target.createBond();
        } catch (SecurityException e) {
            setStatus("Allow Nearby devices to pair a Joy-Con");
            return false;
        }
    }

    public void disconnect() {
        BluetoothDevice oldDevice;
        synchronized (connectionLock) {
            running = false;
            connectionGeneration++;
            oldDevice = device;
            closeQuietly(interruptSocket);
            closeQuietly(controlSocket);
            interruptSocket = null;
            controlSocket = null;
            interruptOutput = null;
            controlOutput = null;
        }
        if (oldDevice != null) {
            try { controllers.removeExternalState(oldDevice.getAddress()); }
            catch (SecurityException ignored) {}
        }
        setStatus("Joy-Con motion is not connected");
    }

    public void stop() {
        disconnect();
        executor.shutdownNow();
    }

    private boolean isCurrent(BluetoothDevice target, long generation) {
        synchronized (connectionLock) {
            return running && device == target && connectionGeneration == generation;
        }
    }

    private void openAndRead(final BluetoothDevice target, final long generation) {
        BluetoothSocket control = null;
        BluetoothSocket interrupt = null;
        if (!isCurrent(target, generation)) return;
        if (adapter == null) {
            failConnection(target, generation, "Bluetooth is unavailable");
            return;
        }
        try {
            if (!adapter.isEnabled()) {
                failConnection(target, generation, "Turn on Bluetooth to connect a Joy-Con");
                return;
            }
            control = openSocket(target, HID_CONTROL_PSM);
            if (!isCurrent(target, generation)) return;
            synchronized (connectionLock) {
                if (isCurrent(target, generation)) controlSocket = control;
            }
            interrupt = openSocket(target, HID_INTERRUPT_PSM);
            final OutputStream controlStream = control.getOutputStream();
            final OutputStream interruptStream = interrupt.getOutputStream();
            synchronized (connectionLock) {
                if (!isCurrent(target, generation)) return;
                interruptSocket = interrupt;
                controlOutput = controlStream;
                interruptOutput = interruptStream;
            }
            if (!isCurrent(target, generation)) return;
            setStatusIfCurrent(target, generation, "HID channels open; enabling Joy-Con motion…");
            sendProtocolReportMode(controlStream);
            // Full mode supplies buttons/sticks and three IMU samples per report.
            sendSubcommand(interruptStream, controlStream, 0x03, new byte[] {0x30});
            sendSubcommand(interruptStream, controlStream, 0x40, new byte[] {0x01});
            if (!isCurrent(target, generation)) return;
            setStatusIfCurrent(target, generation,
                    "Reading " + displayName(target) + (left ? " (L)" : " (R)"));
            final BluetoothSocket controlReaderSocket = control;
            Thread controlReader = new Thread(new Runnable() {
                @Override public void run() { readControl(controlReaderSocket, target, generation); }
            }, "BoardCraft-HID-control");
            controlReader.setDaemon(true);
            controlReader.start();
            readInterrupt(interrupt, target, generation);
        } catch (IOException e) {
            setStatusIfCurrent(target, generation, "HID host channel unavailable: " + safeMessage(e)
                    + ". Android gamepad input is still available.");
        } catch (SecurityException e) {
            setStatusIfCurrent(target, generation, "Allow Nearby devices to read Joy-Con motion");
        } catch (RuntimeException e) {
            setStatusIfCurrent(target, generation, "Joy-Con connection failed: " + safeMessage(e));
        } finally {
            closeQuietly(interrupt);
            closeQuietly(control);
            boolean finished = false;
            synchronized (connectionLock) {
                if (interruptSocket == interrupt) interruptSocket = null;
                if (controlSocket == control) controlSocket = null;
                if (interruptSocket == null) interruptOutput = null;
                if (controlSocket == null) controlOutput = null;
                if (running && device == target && connectionGeneration == generation) {
                    running = false;
                    connectionGeneration++;
                    finished = true;
                }
            }
            if (finished) {
                try { controllers.removeExternalState(target.getAddress()); }
                catch (SecurityException ignored) {}
                if (status.startsWith("Reading ")) setStatus("Joy-Con disconnected");
            }
        }
    }

    private void failConnection(BluetoothDevice target, long generation, String message) {
        setStatusIfCurrent(target, generation, message);
        synchronized (connectionLock) {
            if (running && device == target && connectionGeneration == generation) {
                running = false;
                connectionGeneration++;
            }
        }
    }

    private void setStatusIfCurrent(BluetoothDevice target, long generation, String value) {
        if (isCurrent(target, generation)) setStatus(value);
    }

    private static BluetoothSocket openSocket(BluetoothDevice target, int psm) throws IOException {
        BluetoothSocket socket = null;
        try {
            try {
                socket = target.createL2capChannel(psm);
                socket.connect();
                return socket;
            } catch (IOException | SecurityException first) {
                closeQuietly(socket);
                socket = null;
            }
            socket = target.createInsecureL2capChannel(psm);
            socket.connect();
            return socket;
        } catch (IOException | SecurityException failure) {
            closeQuietly(socket);
            throw failure;
        }
    }

    private static void sendProtocolReportMode(OutputStream output) throws IOException {
        output.write(new byte[] {(byte) HIDP_SET_PROTOCOL_REPORT, 0x01});
        output.flush();
    }

    /** Send a Joy-Con output report containing a subcommand. */
    private void sendSubcommand(OutputStream interrupt, OutputStream control, int subcommand, byte[] data)
            throws IOException {
        byte[] report = new byte[64];
        final int counter;
        synchronized (connectionLock) { counter = ++packetCounter; }
        report[0] = 0x01; // output report ID
        report[1] = (byte) (counter & 0x0f);
        // Neutral rumble: two 4-byte Switch rumble structures.
        report[2] = 0x00; report[3] = 0x01; report[4] = 0x40; report[5] = 0x40;
        report[6] = 0x00; report[7] = 0x01; report[8] = 0x40; report[9] = 0x40;
        report[10] = (byte) subcommand;
        if (data != null) System.arraycopy(data, 0, report, 11, Math.min(data.length, 53));

        byte[] message = new byte[report.length + 1];
        message[0] = (byte) HIDP_DATA_OUTPUT;
        System.arraycopy(report, 0, message, 1, report.length);
        try {
            interrupt.write(message);
            interrupt.flush();
        } catch (IOException interruptFailure) {
            // Some stacks only permit SET_REPORT on the control channel.
            byte[] controlMessage = new byte[report.length + 1];
            controlMessage[0] = (byte) HIDP_SET_REPORT_OUTPUT;
            System.arraycopy(report, 0, controlMessage, 1, report.length);
            control.write(controlMessage);
            control.flush();
        }
    }

    private void readInterrupt(BluetoothSocket socket, BluetoothDevice target, long generation)
            throws IOException {
        InputStream input = socket.getInputStream();
        byte[] buffer = new byte[1024];
        while (isCurrent(target, generation)) {
            int count = input.read(buffer);
            if (count < 0) throw new IOException("HID interrupt channel closed");
            if (count == 0) continue;
            byte[] packet = new byte[count];
            System.arraycopy(buffer, 0, packet, 0, count);
            handlePacket(packet, target, generation);
        }
    }

    private void readControl(BluetoothSocket socket, BluetoothDevice target, long generation) {
        try {
            InputStream input = socket.getInputStream();
            byte[] buffer = new byte[1024];
            while (isCurrent(target, generation)) {
                int count = input.read(buffer);
                if (count < 0) return;
                if (count == 0) continue;
                byte[] packet = new byte[count];
                System.arraycopy(buffer, 0, packet, 0, count);
                handlePacket(packet, target, generation);
            }
        } catch (IOException ignored) {
            // Closing the socket is the normal way to stop this thread.
        }
    }

    private void handlePacket(byte[] packet, BluetoothDevice target, long generation) {
        if (packet == null || packet.length < 2 || !isCurrent(target, generation)) return;
        int offset = 0;
        int reportId = packet[0] & 0xff;
        if ((packet[0] & 0xf0) == 0xa0) {
            // HIDP DATA header: low nibble is the report type. Input is 1.
            if ((packet[0] & 0x0f) != 0x01 || packet.length < 3) return;
            reportId = packet[1] & 0xff;
            offset = 2;
        }
        byte[] report = new byte[packet.length - offset];
        System.arraycopy(packet, offset, report, 0, report.length);
        if (!JoyConReportParser.isSupportedReport(reportId & 0xff)) return;
        if (report.length == 0 || (report[0] & 0xff) != reportId) {
            byte[] withId = new byte[report.length + 1];
            withId[0] = (byte) reportId;
            System.arraycopy(report, 0, withId, 1, report.length);
            report = withId;
        }
        JoyConReportParser.Report parsed = JoyConReportParser.parse(report, left);
        if (parsed == null || !isCurrent(target, generation)) return;
        final String address;
        try { address = target.getAddress(); }
        catch (SecurityException e) { return; }
        int id = 0x40000000 | (address.hashCode() & 0x3fffffff);
        ControllerState state = new ControllerState(id, displayName(target) + " HID",
                left ? ControllerState.Kind.JOYCON_LEFT : ControllerState.Kind.JOYCON_RIGHT);
        JoyConReportParser.applyButtons(parsed, state);
        if (left) {
            state.leftX = parsed.leftX;
            state.leftY = parsed.leftY;
        } else {
            state.rightX = parsed.rightX;
            state.rightY = parsed.rightY;
        }
        state.acceleration = parsed.acceleration;
        state.gyroscope = parsed.gyroscope;
        state.lastReportNanos = System.nanoTime();
        if (!isCurrent(target, generation)) return;
        controllers.putExternalState(address, state);
        notifyControllers();
    }

    private void notifyControllers() {
        List<Listener> copy;
        synchronized (listeners) { copy = new ArrayList<Listener>(listeners); }
        for (Listener listener : copy) listener.onControllersChanged();
    }

    private void setStatus(String value) {
        status = value;
        List<Listener> copy;
        synchronized (listeners) { copy = new ArrayList<Listener>(listeners); }
        for (Listener listener : copy) listener.onStatus(value);
    }

    private static String displayName(BluetoothDevice device) {
        try {
            String name = device.getName();
            if (name == null || name.length() == 0) name = device.getAlias();
            return name == null || name.length() == 0 ? device.getAddress() : name;
        } catch (SecurityException e) {
            return "Joy-Con";
        }
    }

    private static String safeMessage(Exception error) {
        String message = error.getMessage();
        return message == null || message.length() == 0 ? error.getClass().getSimpleName() : message;
    }

    private static void closeQuietly(BluetoothSocket socket) {
        if (socket == null) return;
        try { socket.close(); } catch (IOException ignored) {}
    }
}
