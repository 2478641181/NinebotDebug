package com.reawork.tftpatcher;

/** DIS v601 independent parking and running-light settings. */
final class LightingProtocol {
    static final int BOARD_ID = 0x01;
    static final int BT_ID = 0x3E;
    static final int COMMAND = 0x70;
    static final int ACK_COMMAND = 0x71;
    static final int INDEX = 0xF1;
    static final int MARKER = 0xA5;
    static final int VERSION = 2;
    static final int PARKING = 0;
    static final int RUNNING = 1;
    static final int SOLID = 0;
    static final int STROBE = 1;
    static final int BREATHING = 2;

    private LightingProtocol() {
    }

    static final class State {
        final int zone;
        final int mode;
        final int red;
        final int green;
        final int blue;

        State(int zone, int mode, int red, int green, int blue) {
            checkZone(zone);
            checkMode(mode);
            checkChannel(red);
            checkChannel(green);
            checkChannel(blue);
            this.zone = zone;
            this.mode = mode;
            this.red = red;
            this.green = green;
            this.blue = blue;
        }

        int rgb() {
            return 0xFF000000 | (red << 16) | (green << 8) | blue;
        }

        boolean sameSetting(State other) {
            return other != null && zone == other.zone && mode == other.mode
                    && red == other.red && green == other.green && blue == other.blue;
        }
    }

    static State defaultState(int zone) {
        checkZone(zone);
        return zone == PARKING
                ? new State(zone, BREATHING, 255, 105, 180)
                : new State(zone, SOLID, 135, 206, 250);
    }

    static final class Settings {
        final State parking;
        final State running;

        Settings(State parking, State running) {
            if (parking == null || parking.zone != PARKING
                    || running == null || running.zone != RUNNING) {
                throw new IllegalArgumentException("灯效设置必须包含 P 档灯与行车灯");
            }
            this.parking = parking;
            this.running = running;
        }

        State state(int zone) {
            checkZone(zone);
            return zone == PARKING ? parking : running;
        }

        Settings with(State replacement) {
            if (replacement == null) {
                throw new IllegalArgumentException("灯效设置不能为空");
            }
            return replacement.zone == PARKING
                    ? new Settings(replacement, running) : new Settings(parking, replacement);
        }

        boolean sameSetting(Settings other) {
            return other != null && parking.sameSetting(other.parking)
                    && running.sameSetting(other.running);
        }
    }

    static Settings defaults() {
        return new Settings(defaultState(PARKING), defaultState(RUNNING));
    }

    static byte[] setRequest(Settings settings) {
        if (settings == null) {
            throw new IllegalArgumentException("灯效设置不能为空");
        }
        State parking = settings.parking;
        State running = settings.running;
        return frame(new byte[]{VERSION, (byte) parking.mode,
                (byte) parking.red, (byte) parking.green, (byte) parking.blue,
                (byte) running.mode, (byte) running.red, (byte) running.green,
                (byte) running.blue, (byte) MARKER});
    }

    static byte[] readRequest() {
        return frame(new byte[0]);
    }

    static byte[] resetRequest() {
        return frame(new byte[10]);
    }

    static boolean isReply(byte[] value) {
        return value != null && value.length == 17
                && value[0] == 0x5A && (value[1] & 255) == 0xA5
                && (value[2] & 255) == 10
                && (value[3] & 255) == BOARD_ID && (value[4] & 255) == BT_ID
                && (value[5] & 255) == ACK_COMMAND && (value[6] & 255) == INDEX
                && (value[7] & 255) == VERSION
                && (value[8] & 255) <= BREATHING && (value[12] & 255) <= BREATHING
                && (value[16] & 255) == MARKER;
    }

    static Settings readSettings(byte[] value) {
        if (!isReply(value)) {
            throw new IllegalArgumentException("灯效应答格式或版本无效");
        }
        return new Settings(
                new State(PARKING, value[8] & 255, value[9] & 255,
                        value[10] & 255, value[11] & 255),
                new State(RUNNING, value[12] & 255, value[13] & 255,
                        value[14] & 255, value[15] & 255));
    }

    static String zoneName(int zone) {
        checkZone(zone);
        return zone == PARKING ? "P 档灯" : "行车灯";
    }

    static String modeName(int mode) {
        checkMode(mode);
        return new String[]{"单色", "爆闪", "呼吸"}[mode];
    }

    private static byte[] frame(byte[] payload) {
        byte[] result = new byte[7 + payload.length];
        result[0] = 0x5A;
        result[1] = (byte) 0xA5;
        result[2] = (byte) payload.length;
        result[3] = (byte) BT_ID;
        result[4] = (byte) BOARD_ID;
        result[5] = (byte) COMMAND;
        result[6] = (byte) INDEX;
        System.arraycopy(payload, 0, result, 7, payload.length);
        return result;
    }

    private static void checkZone(int zone) {
        if (zone != PARKING && zone != RUNNING) {
            throw new IllegalArgumentException("灯效区域无效");
        }
    }

    private static void checkMode(int mode) {
        if (mode < SOLID || mode > BREATHING) {
            throw new IllegalArgumentException("灯效模式无效");
        }
    }

    private static void checkChannel(int value) {
        if (value < 0 || value > 255) {
            throw new IllegalArgumentException("RGB 通道必须在 0 到 255 之间");
        }
    }
}
