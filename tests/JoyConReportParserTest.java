package com.fkxstudios.boardcraft.pojlib;

import java.util.Arrays;

/** Host-side regression tests; run with tools/test-parser.sh. */
public final class JoyConReportParserTest {
    public static void main(String[] args) {
        testFullReportAndImu();
        testInterruptBufferWithoutId();
        testButtons();
        testSimpleReports();
        testAdditionalStandardReports();
        testMalformedInput();
        System.out.println("JoyConReportParserTest: all tests passed");
    }

    private static void testFullReportAndImu() {
        byte[] packet = fullReport();
        packet[3] = 0x08; // right A
        packet[4] = 0x02; // plus
        packet[5] = 0x01; // left down
        // Three identical accelerometer/gyro samples make the average exact.
        for (int sample = 0; sample < 3; sample++) {
            int at = 13 + sample * 12;
            put16(packet, at, 4096);
            put16(packet, at + 2, -2048);
            put16(packet, at + 4, 1024);
            put16(packet, at + 6, 1337);
            put16(packet, at + 8, -1337);
            put16(packet, at + 10, 2000);
        }
        JoyConReportParser.Report report = JoyConReportParser.parse(packet, true);
        check(report != null, "full report parsed");
        check(report.hasImu, "IMU present");
        check(report.rightButtons == 0x08, "right A bit");
        check(report.sharedButtons == 0x02, "shared plus bit");
        check(report.leftButtons == 0x01, "left down bit");
        check(Math.abs(report.rawAcceleration[0] - 4096f) < 0.01f, "accelerometer average");
        check(Math.abs(report.rawGyroscope[2] - 2000f) < 0.01f, "gyroscope average");
        check(report.acceleration.length == 3 && report.gyroscope.length == 3, "three axes");
        check(Float.isFinite(report.acceleration[0]) && Float.isFinite(report.gyroscope[0]), "finite units");
        check(report.acceleration[0] > 0 && report.acceleration[2] < 0, "left accelerometer axes");
        check(report.gyroscope[0] > 0 && report.gyroscope[1] > 0 && report.gyroscope[2] < 0,
                "left gyroscope axes");
        check(report.leftX == 0f && report.leftY == 0f, "centered left stick");
        check(report.rightX == 0f && report.rightY == 0f, "centered right stick");
        JoyConReportParser.Report right = JoyConReportParser.parse(packet, false);
        check(right.acceleration[0] < 0 && right.acceleration[1] < 0, "right accelerometer axes");
        check(right.gyroscope[0] < 0 && right.gyroscope[1] < 0 && right.gyroscope[2] < 0,
                "right gyroscope axes");

        // Nonzero samples must not be discarded merely because their average is zero.
        byte[] cancelling = fullReport();
        put16(cancelling, 13, 4096);
        put16(cancelling, 25, -4096);
        check(JoyConReportParser.parse(cancelling, true).hasImu, "IMU samples are not averaged away");
        check(!JoyConReportParser.parse(fullReport(), true).hasImu, "zero IMU report");
    }

    private static void testInterruptBufferWithoutId() {
        byte[] full = fullReport();
        put16(full, 13, 4096); // a non-zero IMU sample
        byte[] withoutId = Arrays.copyOfRange(full, 1, full.length);
        JoyConReportParser.Report report = JoyConReportParser.parseInterrupt(withoutId, 0x30, false);
        check(report != null && report.reportId == 0x30, "report ID restored");
        check(report.hasImu, "IMU retained without ID");
    }

    private static void testButtons() {
        byte[] packet = fullReport();
        packet[3] = 0x08;
        packet[4] = 0x02 | 0x20;
        packet[5] = 0x01;
        ControllerState rightState = new ControllerState(1, "test", ControllerState.Kind.JOYCON_RIGHT);
        JoyConReportParser.applyButtons(JoyConReportParser.parse(packet, false), rightState);
        check(rightState.isDown(ControllerState.Action.A), "A action");
        check(rightState.isDown(ControllerState.Action.START), "plus action");
        check(rightState.isDown(ControllerState.Action.CAPTURE), "capture action");
        ControllerState leftState = new ControllerState(2, "test L", ControllerState.Kind.JOYCON_LEFT);
        JoyConReportParser.applyButtons(JoyConReportParser.parse(packet, true), leftState);
        check(leftState.isDown(ControllerState.Action.DPAD_DOWN), "left dpad action");
        check(leftState.isDown(ControllerState.Action.START), "shared plus action");
    }

    private static void testSimpleReports() {
        byte[] leftPacket = new byte[12];
        leftPacket[0] = 0x3f;
        leftPacket[1] = 0x01 | 0x02 | 0x10; // down, right, SL
        leftPacket[2] = (byte) (0x02 | 0x04 | 0x08 | 0x10 | 0x20 | 0x40 | 0x80);
        leftPacket[3] = 2; // hat right
        for (int i = 4; i < 12; i++) leftPacket[i] = 0x7f; // filler, not a stick
        JoyConReportParser.Report leftReport = JoyConReportParser.parse(leftPacket, true);
        ControllerState left = new ControllerState(3, "left", ControllerState.Kind.JOYCON_LEFT);
        JoyConReportParser.applyButtons(leftReport, left);
        check(left.isDown(ControllerState.Action.DPAD_DOWN), "compact left down");
        check(left.isDown(ControllerState.Action.DPAD_RIGHT), "compact hat right");
        check(left.isDown(ControllerState.Action.LEFT_STICK), "compact left stick");
        check(left.isDown(ControllerState.Action.RIGHT_STICK), "compact right stick");
        check(left.isDown(ControllerState.Action.START), "compact plus");
        check(left.isDown(ControllerState.Action.HOME), "compact home");
        check(left.isDown(ControllerState.Action.CAPTURE), "compact capture");
        check(left.isDown(ControllerState.Action.LEFT_BUMPER), "compact L/SL");
        check(left.isDown(ControllerState.Action.LEFT_TRIGGER), "compact ZL");
        check(leftReport.leftX == 0f && leftReport.leftY == 0f, "compact filler is not analog data");

        byte[] rightPacket = new byte[12];
        rightPacket[0] = 0x3f;
        rightPacket[1] = 0x01 | 0x02 | 0x04 | 0x08; // A, X, B, Y
        rightPacket[2] = (byte) (0x04 | 0x08 | 0x40 | 0x80);
        rightPacket[3] = 8; // centered hat
        JoyConReportParser.Report rightReport = JoyConReportParser.parse(rightPacket, false);
        ControllerState right = new ControllerState(4, "right", ControllerState.Kind.JOYCON_RIGHT);
        JoyConReportParser.applyButtons(rightReport, right);
        check(right.isDown(ControllerState.Action.A), "compact right A");
        check(right.isDown(ControllerState.Action.X), "compact right X");
        check(right.isDown(ControllerState.Action.B), "compact right B");
        check(right.isDown(ControllerState.Action.Y), "compact right Y");
        check(right.isDown(ControllerState.Action.LEFT_STICK), "compact shared left stick");
        check(right.isDown(ControllerState.Action.RIGHT_STICK), "compact shared right stick");
        check(right.isDown(ControllerState.Action.RIGHT_BUMPER), "compact R");
        check(right.isDown(ControllerState.Action.RIGHT_TRIGGER), "compact ZR");
        check(!right.isDown(ControllerState.Action.DPAD_UP), "compact right face bits are not D-pad");
    }

    private static void testAdditionalStandardReports() {
        byte[] mcu = fullReport();
        mcu[0] = 0x31;
        check(JoyConReportParser.parse(mcu, true) != null, "MCU standard report");
        byte[] subcommand = new byte[13];
        subcommand[0] = 0x21;
        JoyConReportParser.Report reply = JoyConReportParser.parse(subcommand, true);
        check(reply != null && !reply.hasImu, "subcommand reply has no IMU");
    }

    private static void testMalformedInput() {
        check(JoyConReportParser.parse(null, true) == null, "null packet");
        check(JoyConReportParser.parse(new byte[] {0x30}, true) == null, "short packet");
        check(JoyConReportParser.parse(new byte[] {0x55, 1, 2}, true) == null, "unknown report");
        check(JoyConReportParser.parse(new byte[] {0x3f, 1, 2}, true) == null, "short compact report");
        check(JoyConReportParser.parseInterrupt(null, 0x30, true) == null, "null interrupt buffer");
    }

    private static byte[] fullReport() {
        byte[] packet = new byte[49];
        packet[0] = 0x30;
        packet[2] = (byte) 0x80;
        putStick(packet, 6, 2048, 2048);
        putStick(packet, 9, 2048, 2048);
        return packet;
    }

    private static void putStick(byte[] packet, int at, int x, int y) {
        packet[at] = (byte) x;
        packet[at + 1] = (byte) (((x >>> 8) & 0x0f) | ((y & 0x0f) << 4));
        packet[at + 2] = (byte) (y >>> 4);
    }

    private static void put16(byte[] packet, int at, int value) {
        packet[at] = (byte) value;
        packet[at + 1] = (byte) (value >>> 8);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
