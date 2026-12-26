package com.fkxstudios.boardcraft.pojlib;

/**
 * Decoder for the Nintendo Joy-Con Bluetooth HID reports.
 *
 * <p>The standard 0x30 report contains buttons, packed sticks and three 6-axis
 * samples. The IMU starts at byte 13 when the report ID is present. Each sample
 * is accelerometer X/Y/Z followed by gyroscope X/Y/Z, little endian. The parser
 * also accepts a HID callback buffer with the report ID removed.</p>
 *
 * <p>Values are converted to Android-style units using the nominal, uncalibrated
 * sensor ranges: m/s^2 and radians/second. Factory SPI calibration is deliberately
 * not guessed; raw values remain available for diagnostics.</p>
 */
public final class JoyConReportParser {
    public static final int REPORT_SUBCOMMAND = 0x21;
    public static final int REPORT_FULL = 0x30;
    public static final int REPORT_MCU = 0x31;
    public static final int REPORT_ATTACHMENT = 0x32;
    public static final int REPORT_ATTACHMENT_ALT = 0x33;
    public static final int REPORT_SIMPLE = 0x3f;

    private static final float ACCELERATION_SCALE =
            (float) (9.80665 * 16000.0 / 65535.0 / 1000.0);
    private static final float GYRO_SCALE =
            (float) (2000.0 / 32767.0 * Math.PI / 180.0);

    private JoyConReportParser() {}

    public static final class Report {
        public final int reportId;
        public final boolean left;
        public final int rightButtons;
        public final int sharedButtons;
        public final int leftButtons;
        public final float leftX;
        public final float leftY;
        public final float rightX;
        public final float rightY;
        public final float hat;
        public final boolean hasImu;
        public final float[] rawAcceleration;
        public final float[] rawGyroscope;
        public final float[] acceleration;
        public final float[] gyroscope;

        Report(int reportId, boolean left, int rightButtons, int sharedButtons, int leftButtons,
               float leftX, float leftY, float rightX, float rightY, float hat,
               boolean hasImu, float[] rawAcceleration, float[] rawGyroscope,
               float[] acceleration, float[] gyroscope) {
            this.reportId = reportId;
            this.left = left;
            this.rightButtons = rightButtons;
            this.sharedButtons = sharedButtons;
            this.leftButtons = leftButtons;
            this.leftX = leftX;
            this.leftY = leftY;
            this.rightX = rightX;
            this.rightY = rightY;
            this.hat = hat;
            this.hasImu = hasImu;
            this.rawAcceleration = rawAcceleration;
            this.rawGyroscope = rawGyroscope;
            this.acceleration = acceleration;
            this.gyroscope = gyroscope;
        }
    }

    /** Parse a complete HID input report, including its one-byte report ID. */
    public static Report parse(byte[] packet, boolean left) {
        if (packet == null || packet.length == 0) return null;
        int id = packet[0] & 0xff;
        if (!isSupportedReport(id)) return null;
        if (id == REPORT_SIMPLE) {
            if (packet.length < 12) return null;
            return parseSimple(packet, left);
        }
        if (packet.length < 13) return null;
        return parseStandard(packet, id, left);
    }

    /**
     * Parse a Bluetooth HID interrupt buffer. Android versions differ on whether
     * the report ID is included, so both representations are accepted.
     */
    public static Report parseInterrupt(byte[] data, int reportId, boolean left) {
        if (data == null || data.length == 0) return null;
        int id = reportId & 0xff;
        if ((data[0] & 0xff) == id) return parse(data, left);
        byte[] packet = new byte[data.length + 1];
        packet[0] = (byte) id;
        System.arraycopy(data, 0, packet, 1, data.length);
        return parse(packet, left);
    }

    public static boolean isSupportedReport(int id) {
        return id == REPORT_SUBCOMMAND || id == REPORT_FULL || id == REPORT_MCU
                || id == REPORT_ATTACHMENT || id == REPORT_ATTACHMENT_ALT
                || id == REPORT_SIMPLE;
    }

    private static Report parseStandard(byte[] p, int id, boolean left) {
        int right = p[3] & 0xff;
        int shared = p[4] & 0xff;
        int leftButtons = p[5] & 0xff;
        float leftX = 0f, leftY = 0f, rightX = 0f, rightY = 0f;
        if (left) {
            leftX = stick(p[6] & 0xff | ((p[7] & 0x0f) << 8));
            leftY = stick(packedY(p, 6));
        } else {
            rightX = stick(p[9] & 0xff | ((p[10] & 0x0f) << 8));
            rightY = stick(packedY(p, 9));
        }

        // A 0x21 packet is a subcommand reply, not an IMU report. The other
        // standard report IDs carry three IMU samples when they are long enough.
        if (id == REPORT_SUBCOMMAND || p.length < 49) {
            return new Report(id, left, right, shared, leftButtons, leftX, leftY, rightX, rightY,
                    0f, false, new float[3], new float[3], new float[3], new float[3]);
        }

        float[] rawAcc = new float[3];
        float[] rawGyro = new float[3];
        boolean hasImu = false;
        for (int sample = 0; sample < 3; sample++) {
            int at = 13 + sample * 12;
            for (int axis = 0; axis < 3; axis++) {
                int acc = (short) u16(p, at + axis * 2);
                int gyro = (short) u16(p, at + 6 + axis * 2);
                hasImu |= acc != 0 || gyro != 0;
                rawAcc[axis] += acc;
                rawGyro[axis] += gyro;
            }
        }
        for (int axis = 0; axis < 3; axis++) {
            rawAcc[axis] /= 3f;
            rawGyro[axis] /= 3f;
        }

        // JoyShock's Switch mounting transform, before optional SPI calibration.
        // The packet's first accelerometer group is physically Z, X, Y; the
        // gyro groups are X, Y, Z in the packet.
        float ax = -rawAcc[1];
        float ay = rawAcc[2];
        float az = -rawAcc[0];
        float gx = -rawGyro[1];
        float gy = rawGyro[2];
        float gz = rawGyro[0];
        if (left) {
            gz = -gz;
        } else {
            ax = -ax;
            ay = -ay;
            gx = -gx;
            gy = -gy;
            gz = -gz;
        }
        float[] acceleration = new float[] {
                ax * ACCELERATION_SCALE, ay * ACCELERATION_SCALE, az * ACCELERATION_SCALE
        };
        float[] gyroscope = new float[] {
                gx * GYRO_SCALE, gy * GYRO_SCALE, gz * GYRO_SCALE
        };
        return new Report(id, left, right, shared, leftButtons, leftX, leftY, rightX, rightY,
                0f, hasImu, rawAcc, rawGyro, acceleration, gyroscope);
    }

    private static Report parseSimple(byte[] p, boolean left) {
        int first = p[1] & 0xff;
        int second = p[2] & 0xff;
        int right = left ? 0 : first;
        int leftButtons = left ? first : 0;
        float hat = p[3] & 0xff;
        // Joy-Con 0x3F reports contain filler in bytes 4..11, not analog stick
        // values. Full 0x30 reports are required for Joy-Con stick positions.
        return new Report(REPORT_SIMPLE, left, right, second, leftButtons,
                0f, 0f, 0f, 0f, hat, false,
                new float[3], new float[3], new float[3], new float[3]);
    }

    private static int u16(byte[] p, int at) {
        return (p[at] & 0xff) | ((p[at + 1] & 0xff) << 8);
    }

    private static int packedY(byte[] p, int at) {
        return ((p[at + 1] & 0xff) >> 4) | ((p[at + 2] & 0xff) << 4);
    }

    private static float stick(int raw) {
        // Full reports use a 12-bit stick value with center approximately 2048.
        float normalized = (raw & 0x0fff) / 2048.0f - 1.0f;
        return Math.max(-1f, Math.min(1f, normalized));
    }

    /** Apply the button and hat layout to a ControllerState. */
    public static void applyButtons(Report report, ControllerState state) {
        if (report == null || state == null) return;
        state.clearButtons();
        if (report.reportId == REPORT_SIMPLE) {
            applySimpleButtons(report, state);
            applyHat(report.hat, state);
            return;
        }

        int shared = report.sharedButtons;
        setBit(state, shared, 0x01, ControllerState.Action.SELECT);       // minus
        setBit(state, shared, 0x02, ControllerState.Action.START);        // plus
        setBit(state, shared, 0x04, ControllerState.Action.RIGHT_STICK);
        setBit(state, shared, 0x08, ControllerState.Action.LEFT_STICK);
        setBit(state, shared, 0x10, ControllerState.Action.HOME);
        setBit(state, shared, 0x20, ControllerState.Action.CAPTURE);
        if (report.left) {
            int b = report.leftButtons;
            setBit(state, b, 0x01, ControllerState.Action.DPAD_DOWN);
            setBit(state, b, 0x02, ControllerState.Action.DPAD_UP);
            setBit(state, b, 0x04, ControllerState.Action.DPAD_RIGHT);
            setBit(state, b, 0x08, ControllerState.Action.DPAD_LEFT);
            // SR, SL and L are separate physical buttons but one logical bumper.
            state.setDown(ControllerState.Action.LEFT_BUMPER, (b & 0x70) != 0);
            setBit(state, b, 0x80, ControllerState.Action.LEFT_TRIGGER);  // ZL
        } else {
            int b = report.rightButtons;
            setBit(state, b, 0x01, ControllerState.Action.Y);
            setBit(state, b, 0x02, ControllerState.Action.X);
            setBit(state, b, 0x04, ControllerState.Action.B);
            setBit(state, b, 0x08, ControllerState.Action.A);
            state.setDown(ControllerState.Action.RIGHT_BUMPER, (b & 0x70) != 0);
            setBit(state, b, 0x80, ControllerState.Action.RIGHT_TRIGGER); // ZR
        }
    }

    private static void applySimpleButtons(Report report, ControllerState state) {
        int shared = report.sharedButtons;
        setBit(state, shared, 0x01, ControllerState.Action.SELECT);
        setBit(state, shared, 0x02, ControllerState.Action.START);
        // Unlike the standard report, compact reports use bit 2 for the left
        // stick and bit 3 for the right stick.
        setBit(state, shared, 0x04, ControllerState.Action.LEFT_STICK);
        setBit(state, shared, 0x08, ControllerState.Action.RIGHT_STICK);
        setBit(state, shared, 0x10, ControllerState.Action.HOME);
        setBit(state, shared, 0x20, ControllerState.Action.CAPTURE);
        if (report.left) {
            int b = report.leftButtons;
            // L and SL/SR all contribute to the same logical bumper; do not let
            // a later false bit clear an earlier true bit.
            state.setDown(ControllerState.Action.LEFT_BUMPER,
                    (shared & 0x40) != 0 || (b & 0x30) != 0);
            setBit(state, shared, 0x80, ControllerState.Action.LEFT_TRIGGER);
            setBit(state, b, 0x01, ControllerState.Action.DPAD_DOWN);
            setBit(state, b, 0x02, ControllerState.Action.DPAD_RIGHT);
            setBit(state, b, 0x04, ControllerState.Action.DPAD_LEFT);
            setBit(state, b, 0x08, ControllerState.Action.DPAD_UP);
        } else {
            state.setDown(ControllerState.Action.RIGHT_BUMPER, (shared & 0x40) != 0);
            setBit(state, shared, 0x80, ControllerState.Action.RIGHT_TRIGGER);
            int b = report.rightButtons;
            setBit(state, b, 0x01, ControllerState.Action.A);
            setBit(state, b, 0x02, ControllerState.Action.X);
            setBit(state, b, 0x04, ControllerState.Action.B);
            setBit(state, b, 0x08, ControllerState.Action.Y);
        }
    }

    private static void applyHat(float hat, ControllerState state) {
        int value = (int) hat;
        boolean up = value == 7 || value < 2;
        boolean right = value > 0 && value < 4;
        boolean down = value > 2 && value < 6;
        boolean left = value > 4 && value < 8;
        state.setHat(
                (right ? 1f : 0f) - (left ? 1f : 0f),
                (down ? 1f : 0f) - (up ? 1f : 0f),
                value <= 8);
    }

    private static void setBit(ControllerState state, int bits, int mask, ControllerState.Action action) {
        state.setDown(action, (bits & mask) != 0);
    }
}
