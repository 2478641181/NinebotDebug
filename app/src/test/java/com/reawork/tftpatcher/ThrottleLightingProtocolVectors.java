package com.reawork.tftpatcher;

import java.util.ArrayList;
import java.util.List;

/** App wire vectors for the native DIS throttle-lighting F2 handler. */
public final class ThrottleLightingProtocolVectors {
    private static final List<String> rows = new ArrayList<>();

    public static void main(String[] args) {
        add("read-default", ThrottleLightingProtocol.readSettingsRequest(), ThrottleLightingProtocol.defaults());
        for (int source = 0; source < 3; source++) {
          for (int threshold : new int[]{0, 1, 50, 73, 99, 100}) {
            for (boolean enabled : new boolean[]{false, true}) {
                ThrottleLightingProtocol.Settings setting = new ThrottleLightingProtocol.Settings(
                        enabled, threshold, source, 13 + threshold, 91, 255 - threshold,
                        source == 0 ? 10 : 1000, source == 0 ? 240 : 60000);
                add("write-s" + source + "-e" + (enabled ? 1 : 0) + "-t" + threshold,
                        ThrottleLightingProtocol.setRequest(setting), setting);
                add("read-s" + source + "-e" + (enabled ? 1 : 0) + "-t" + threshold,
                        ThrottleLightingProtocol.readSettingsRequest(), setting);
            }
          }
        }
        add("reset-default", ThrottleLightingProtocol.resetSettingsRequest(), ThrottleLightingProtocol.defaults());
        for (int[] raw : new int[][]{{0,0,0,0},{37,1150,4200,5000},{255,65535,65535,65535}}) {
            byte[] response = new byte[]{0x5A,(byte)0xA5,10,1,0x3E,0x71,(byte)0xF3,1,15,
                    (byte)raw[0],(byte)raw[1],(byte)(raw[1]>>>8),(byte)raw[2],(byte)(raw[2]>>>8),
                    (byte)raw[3],(byte)(raw[3]>>>8),(byte)0xA5};
            ThrottleLightingProtocol.Inputs actual = ThrottleLightingProtocol.readInputs(response);
            if (actual.mcuHandle != raw[0] || actual.localHandleAd != raw[1] || actual.vcuCanHandleAd != raw[2]
                    || actual.vcu5vAd != raw[3]) throw new AssertionError("App F3 parser differs");
            byte[] request = ThrottleLightingProtocol.readInputsRequest();
            rows.add("{\"name\":\"read-inputs-" + raw[0] + "\",\"raw_values\":[" + raw[0] + "," + raw[1]
                    + "," + raw[2] + "," + raw[3] + "],\"plain_request\":\"" + hex(request)
                    + "\",\"uart_request\":\"" + uart(request) + "\",\"plain_ack\":\"" + hex(response)
                    + "\",\"uart_ack\":\"" + uart(response) + "\"}");
        }
        System.out.println("[" + String.join(",\n", rows) + "]");
    }

    private static void add(String name, byte[] request, ThrottleLightingProtocol.Settings expected) {
        byte[] ack = ThrottleLightingProtocol.setRequest(expected);
        ack[3] = 0x01;
        ack[4] = 0x3E;
        ack[5] = 0x71;
        rows.add("{\"name\":\"" + name + "\",\"plain_request\":\"" + hex(request)
                + "\",\"uart_request\":\"" + uart(request) + "\",\"plain_ack\":\""
                + hex(ack) + "\",\"uart_ack\":\"" + uart(ack) + "\"}");
    }

    private static String uart(byte[] frame) {
        int sum = 0;
        for (int i = 2; i < frame.length; i++) sum += frame[i] & 255;
        int checksum = ~sum & 0xFFFF;
        return hex(frame) + String.format("%02X%02X", checksum & 255, checksum >>> 8);
    }

    private static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder();
        for (byte value : bytes) result.append(String.format("%02X", value & 255));
        return result.toString();
    }
}
