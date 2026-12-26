package com.fkxstudios.boardcraft.pojlib;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.view.MotionEvent;
import android.view.View;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A lightweight, dependency-free Cardboard-style stereoscopic view.
 * It renders a perspective grid/cube into two eye viewports and fuses phone
 * rotation-vector/gyro input with recent Joy-Con gyroscope reports.
 */
public final class CardboardView extends View implements SensorEventListener {
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint accentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SensorManager sensorManager;
    private final ControllerManager controllers;
    private final Sensor rotationVector;
    private final Sensor gyroscope;
    private final Sensor accelerometer;
    private final float[] rotation = new float[9];
    private final float[] orientation = new float[3];
    private final float[] gravity = new float[3];

    private float yaw;
    private float pitch;
    private float roll;
    private long lastGyroNanos;
    private final Map<Integer, Long> controllerMotionTimes = new HashMap<Integer, Long>();
    private boolean sensorsStarted;
    private float touchX;
    private float touchY;
    private boolean dragging;

    public CardboardView(Context context, ControllerManager controllers) {
        super(context);
        this.controllers = controllers;
        sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        rotationVector = sensorManager == null ? null : sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        gyroscope = sensorManager == null ? null : sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        accelerometer = sensorManager == null ? null : sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2f);
        linePaint.setColor(Color.rgb(70, 105, 125));
        accentPaint.setStyle(Paint.Style.STROKE);
        accentPaint.setStrokeWidth(4f);
        accentPaint.setColor(Ui.ACCENT);
        textPaint.setColor(Ui.MUTED);
        textPaint.setTextSize(28f);
        setFocusable(true);
        setKeepScreenOn(true);
    }

    public void start() {
        if (sensorsStarted || sensorManager == null) return;
        sensorsStarted = true;
        if (rotationVector != null) sensorManager.registerListener(this, rotationVector, SensorManager.SENSOR_DELAY_GAME);
        if (gyroscope != null) sensorManager.registerListener(this, gyroscope, SensorManager.SENSOR_DELAY_GAME);
        if (accelerometer != null) sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME);
    }

    public void stop() {
        if (sensorManager != null) sensorManager.unregisterListener(this);
        sensorsStarted = false;
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        start();
    }

    @Override protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    @Override public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rotation, event.values);
            SensorManager.getOrientation(rotation, orientation);
            yaw = orientation[0];
            pitch = orientation[1];
            roll = orientation[2];
        } else if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            System.arraycopy(event.values, 0, gravity, 0, Math.min(3, event.values.length));
        } else if (event.sensor.getType() == Sensor.TYPE_GYROSCOPE && rotationVector == null
                && !hasRecentControllerMotion()) {
            long now = System.nanoTime();
            if (lastGyroNanos != 0L) {
                float dt = Math.min(0.1f, (now - lastGyroNanos) / 1_000_000_000f);
                pitch += event.values[0] * dt;
                roll += event.values[1] * dt;
                yaw += event.values[2] * dt;
            }
            lastGyroNanos = now;
        }
        postInvalidateOnAnimation();
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    @Override public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                touchX = event.getX();
                touchY = event.getY();
                dragging = true;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging) {
                    yaw += (event.getX() - touchX) * 0.008f;
                    pitch += (event.getY() - touchY) * 0.008f;
                    touchX = event.getX();
                    touchY = event.getY();
                    postInvalidateOnAnimation();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(Ui.BACKGROUND);
        linePaint.setColor(Color.rgb(70, 105, 125));
        applyRecentControllerMotion();
        float half = getWidth() / 2f;
        RectF left = new RectF(0, 0, half, getHeight());
        RectF right = new RectF(half, 0, getWidth(), getHeight());
        drawEye(canvas, left, -1f);
        drawEye(canvas, right, 1f);
        linePaint.setColor(Color.rgb(50, 65, 80));
        canvas.drawLine(half, 0, half, getHeight(), linePaint);
        textPaint.setTextSize(24f);
        canvas.drawText("LEFT", 18f, 38f, textPaint);
        canvas.drawText("RIGHT", half + 18f, 38f, textPaint);
        canvas.drawText("Drag to look  •  Back to exit", 18f, getHeight() - 18f, textPaint);
        postInvalidateOnAnimation();
    }

    private void applyRecentControllerMotion() {
        // A rotation-vector sensor is an absolute orientation source. Do not add
        // controller gyro to it, or the view will drift away from the phone pose.
        if (rotationVector != null) return;
        long now = System.nanoTime();
        List<ControllerState> states = controllers.getStates();
        for (ControllerState state : states) {
            if (state.kind != ControllerState.Kind.JOYCON_LEFT
                    && state.kind != ControllerState.Kind.JOYCON_RIGHT) continue;
            long reportTime = state.lastReportNanos;
            if (reportTime == 0L || now - reportTime > 120_000_000L) {
                controllerMotionTimes.remove(state.deviceId);
                continue;
            }
            Long previous = controllerMotionTimes.get(state.deviceId);
            if (previous == null || reportTime <= previous) {
                controllerMotionTimes.put(state.deviceId, reportTime);
                continue;
            }
            float dt = (reportTime - previous) / 1_000_000_000f;
            controllerMotionTimes.put(state.deviceId, reportTime);
            lastGyroNanos = 0L;
            if (dt <= 0f || dt > 0.1f) continue;
            float[] gyro = state.gyroscope;
            yaw += gyro[2] * dt;
            pitch += gyro[0] * dt;
            roll += gyro[1] * dt;
        }
    }

    private boolean hasRecentControllerMotion() {
        long now = System.nanoTime();
        for (ControllerState state : controllers.getStates()) {
            if ((state.kind == ControllerState.Kind.JOYCON_LEFT
                    || state.kind == ControllerState.Kind.JOYCON_RIGHT)
                    && state.lastReportNanos != 0L && now - state.lastReportNanos <= 120_000_000L) {
                return true;
            }
        }
        return false;
    }

    private void drawEye(Canvas canvas, RectF eye, float side) {
        canvas.save();
        canvas.clipRect(eye);
        float cx = eye.centerX();
        float cy = eye.centerY();
        float focal = Math.min(eye.width(), eye.height()) * 0.95f;
        float eyeShift = side * eye.width() * 0.018f;

        // Floor grid.
        for (int x = -4; x <= 4; x++) {
            drawLine3D(canvas, x, -1.5f, -1f, x, -1.5f, -10f, cx, cy, focal, eyeShift, linePaint);
        }
        for (int z = -1; z >= -10; z--) {
            drawLine3D(canvas, -4f, -1.5f, z, 4f, -1.5f, z, cx, cy, focal, eyeShift, linePaint);
        }
        // A cube gives the stereo view a readable depth reference.
        float[][] vertices = {
                {-1f, -1.5f, -4f}, {1f, -1.5f, -4f}, {1f, 0.5f, -4f}, {-1f, 0.5f, -4f},
                {-1f, -1.5f, -6f}, {1f, -1.5f, -6f}, {1f, 0.5f, -6f}, {-1f, 0.5f, -6f}
        };
        int[][] edges = {{0,1},{1,2},{2,3},{3,0},{4,5},{5,6},{6,7},{7,4},{0,4},{1,5},{2,6},{3,7}};
        for (int[] edge : edges) {
            drawLine3D(canvas, vertices[edge[0]][0], vertices[edge[0]][1], vertices[edge[0]][2],
                    vertices[edge[1]][0], vertices[edge[1]][1], vertices[edge[1]][2],
                    cx, cy, focal, eyeShift, accentPaint);
        }
        // Crosshair.
        linePaint.setColor(Ui.MUTED);
        canvas.drawLine(cx - 18f, cy, cx + 18f, cy, linePaint);
        canvas.drawLine(cx, cy - 18f, cx, cy + 18f, linePaint);
        canvas.restore();
    }

    private void drawLine3D(Canvas canvas, float x1, float y1, float z1, float x2, float y2, float z2,
                            float cx, float cy, float focal, float eyeShift, Paint paint) {
        float[] a = project(x1, y1, z1, cx, cy, focal, eyeShift);
        float[] b = project(x2, y2, z2, cx, cy, focal, eyeShift);
        if (a == null || b == null) return;
        canvas.drawLine(a[0], a[1], b[0], b[1], paint);
    }

    private float[] project(float x, float y, float z, float cx, float cy, float focal, float eyeShift) {
        // Rotate around Y, then X, then Z.
        float cyaw = (float) Math.cos(yaw), syaw = (float) Math.sin(yaw);
        float x1 = x * cyaw + z * syaw;
        float z1 = -x * syaw + z * cyaw;
        float cp = (float) Math.cos(pitch), sp = (float) Math.sin(pitch);
        float y2 = y * cp - z1 * sp;
        float z2 = y * sp + z1 * cp;
        float cr = (float) Math.cos(roll), sr = (float) Math.sin(roll);
        float x3 = x1 * cr - y2 * sr;
        float y3 = x1 * sr + y2 * cr;
        float depth = -z2;
        if (depth < 0.25f || depth > 30f) return null;
        return new float[] {cx + x3 * focal / depth + eyeShift, cy - y3 * focal / depth};
    }
}
