package com.fkxstudios.boardcraft.pojlib;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothDevice;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** BoardCraft launcher and controller setup screen. */
public final class MainActivity extends BoardCraftActivity {
    private static final int REQUEST_BLUETOOTH = 40;

    private ControllerManager controllers;
    private JoyConManager joyCon;
    private LinearLayout content;
    private TextView status;

    private final JoyConManager.Listener joyConListener = new JoyConManager.Listener() {
        @Override public void onStatus(String value) {
            runOnUiThread(new Runnable() {
                @Override public void run() { refreshStatus(); }
            });
        }
        @Override public void onControllersChanged() {
            runOnUiThread(new Runnable() {
                @Override public void run() { refreshStatus(); }
            });
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.immersive(this);
        controllers = BoardCraftSession.controllers(this);
        joyCon = BoardCraftSession.joyCon(this);
        joyCon.addListener(joyConListener);
        requestBluetoothPermission();

        ScrollView scroll = new ScrollView(this);
        content = Ui.column(this, 22);
        scroll.addView(content, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        buildContent();
        refreshStatus();
    }

    private void buildContent() {
        content.addView(Ui.text(this, "BoardCraft", 34f, Ui.TEXT));
        content.addView(Ui.text(this, "QCXR + pojlib controller workspace", 18f, Ui.ACCENT));
        content.addView(Ui.text(this,
                "Pair controllers in Android Bluetooth settings. Joy-Con buttons use Android input; motion uses the optional HID-host connection below when your phone permits it.",
                16f, Ui.MUTED));

        status = Ui.text(this, "", 17f, Ui.TEXT);
        content.addView(status);

        content.addView(Ui.button(this, "Cardboard mode", new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, CardboardActivity.class));
            }
        }));
        content.addView(Ui.button(this, "Controller & motion test", new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, ControllerActivity.class));
            }
        }));
        content.addView(Ui.button(this, "pojlib runtime", new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, PojlibActivity.class));
            }
        }));
        content.addView(Ui.button(this, "Open Bluetooth settings", new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
            }
        }));

        content.addView(Ui.text(this, "Paired Joy-Cons", 23f, Ui.TEXT));
        refreshDevices();
    }

    private void refreshDevices() {
        if (content == null) return;
        // Device rows are kept in a dedicated container so status updates do not
        // rebuild the whole screen while a controller is moving.
        View existing = content.findViewWithTag("joycon-devices");
        if (existing != null) content.removeView(existing);
        LinearLayout devices = Ui.column(this, 0);
        devices.setTag("joycon-devices");
        List<BluetoothDevice> paired = joyCon.getPairedJoyCons();
        if (paired.isEmpty()) {
            devices.addView(Ui.text(this,
                    "No paired Joy-Con found. Put the controller in pairing mode and pair it in Bluetooth settings.",
                    16f, Ui.MUTED));
        }
        for (final BluetoothDevice device : paired) {
            LinearLayout row = Ui.panel(this);
            String name = device.getName() == null ? device.getAddress() : device.getName();
            row.addView(Ui.text(this, name, 18f, Ui.TEXT));
            row.addView(Ui.button(this, "Connect motion (L/R inferred)", new View.OnClickListener() {
                @Override public void onClick(View v) { joyCon.connect(device); }
            }));
            devices.addView(row);
        }
        content.addView(devices, content.getChildCount());
        refreshStatus();
    }

    private void refreshStatus() {
        if (status == null) return;
        status.setText(joyCon.getStatus() + "\nAndroid gamepads: " + controllers.getStates().size());
    }

    private void requestBluetoothPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return;
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED) return;
        requestPermissions(new String[] {
                Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT
        }, REQUEST_BLUETOOTH);
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_BLUETOOTH) refreshDevices();
    }

    @Override protected void onResume() {
        super.onResume();
        Ui.immersive(this);
        controllers.start();
        refreshDevices();
    }

    @Override protected void onDestroy() {
        joyCon.removeListener(joyConListener);
        super.onDestroy();
    }
}
