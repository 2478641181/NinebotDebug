package com.reawork.tftpatcher;

import java.util.ArrayList;
import java.util.List;

/** Exports App-encoded frames for execution by the independent firmware harness. */
public final class LightingProtocolVectors {
    private static final List<String> rows = new ArrayList<>();

    public static void main(String[] args) {
        LightingProtocol.Settings settings = LightingProtocol.defaults();
        add("read-defaults", LightingProtocol.readRequest(), settings);
        for (int pMode = 0; pMode < 3; pMode++) {
            for (int dMode = 0; dMode < 3; dMode++) {
                settings = new LightingProtocol.Settings(
                        new LightingProtocol.State(0, pMode, 17 + pMode, 0, 255),
                        new LightingProtocol.State(1, dMode, 255, 31 + dMode, 128));
                add("write-" + pMode + "-" + dMode,
                        LightingProtocol.setRequest(settings), settings);
                add("read-" + pMode + "-" + dMode, LightingProtocol.readRequest(), settings);
            }
        }
        settings = settings.with(new LightingProtocol.State(0, 1, 200, 125, 50));
        add("parking-only-preserves-running", LightingProtocol.setRequest(settings), settings);
        settings = settings.with(LightingProtocol.defaultState(1));
        add("running-reset-preserves-parking", LightingProtocol.setRequest(settings), settings);
        settings = settings.with(new LightingProtocol.State(1, 2, 55, 66, 77));
        add("running-only-preserves-parking", LightingProtocol.setRequest(settings), settings);
        settings = settings.with(LightingProtocol.defaultState(0));
        add("parking-reset-preserves-running", LightingProtocol.setRequest(settings), settings);
        settings = LightingProtocol.defaults();
        add("reset-both", LightingProtocol.resetRequest(), settings);
        add("read-after-reset", LightingProtocol.readRequest(), settings);
        System.out.println("[" + String.join(",\n", rows) + "]");
    }

    private static void add(String name, byte[] request, LightingProtocol.Settings expected) {
        byte[] ack = LightingProtocol.setRequest(expected);
        ack[3] = 1;
        ack[4] = 0x3E;
        ack[5] = 0x71;
        rows.add("{\"name\":\"" + name + "\",\"plain_request\":\"" + hex(request)
                + "\",\"uart_request\":\"" + uart(request) + "\",\"plain_ack\":\""
                + hex(ack) + "\",\"uart_ack\":\"" + uart(ack) + "\"}");
    }

    private static String uart(byte[] frame) {
        int sum = 0;
        for (int i = 2; i < frame.length; i++) {
            sum += frame[i] & 255;
        }
        int checksum = ~sum & 0xFFFF;
        return hex(frame) + String.format("%02X%02X", checksum & 255, checksum >>> 8);
    }

    private static String hex(byte[] value) {
        StringBuilder text = new StringBuilder();
        for (byte item : value) {
            text.append(String.format("%02X", item & 255));
        }
        return text.toString();
    }
}
