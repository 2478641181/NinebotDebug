package com.reawork.tftpatcher;

import java.util.Arrays;

public final class ThrottleLightingProtocolSelfTest {
    private static int assertions;
    public static void main(String[] args) throws Exception {
        equal("5AA5003E0170F2", ThrottleLightingProtocol.readSettingsRequest());
        equal("5AA5003E0170F3", ThrottleLightingProtocol.readInputsRequest());
        equal("5AA50C3E0170F201003200FF69B400000000A5",
                ThrottleLightingProtocol.setRequest(ThrottleLightingProtocol.defaults()));
        equal("5AA50C3E0170F2000000000000000000000000", ThrottleLightingProtocol.resetSettingsRequest());
        byte[] normalBefore = LightingProtocol.setRequest(LightingProtocol.defaults());
        NinebotEncryption2 codec = new NinebotEncryption2("NINEBOT_TEST");
        codec.establish(hex("00112233445566778899AABBCCDDEEFF"), hex("FFEEDDCCBBAA99887766554433221100"));
        byte[] ack = null;
        for (int source = 0; source < 3; source++) {
            for (boolean enabled : new boolean[]{false, true}) {
                for (int threshold : new int[]{0, 1, 50, 99, 100}) {
                    for (boolean descending : new boolean[]{false, true}) {
                        int low = source == 0 ? 10 : 1000;
                        int high = source == 0 ? 240 : 60000;
                        ThrottleLightingProtocol.Settings setting = new ThrottleLightingProtocol.Settings(enabled,
                                threshold, source, 17, 119, 255, descending ? high : low, descending ? low : high);
                        byte[] request = ThrottleLightingProtocol.setRequest(setting);
                        require(request.length == 19 && request[2] == 12, "complete F2 request");
                        require((request[10] & 255) == source, "source encoded");
                        ack = reply(request);
                        require(ThrottleLightingProtocol.isSettingsReply(ack), "recognize F2 ACK");
                        require(setting.sameSetting(ThrottleLightingProtocol.readSettings(ack)), "all F2 values round trip");
                        require(!LightingProtocol.isReply(ack) && !ThrottleLightingProtocol.isInputsReply(ack), "F2 isolated");
                        byte[] wire = codec.encryptFrame(2, request);
                        require(wire.length == 25, "F2 encrypted size below auth frame");
                        NinebotEncryption2.DecryptedFrame decoded = codec.decryptFrame(wire);
                        require(decoded.valid && Arrays.equals(decoded.plain, request), "actual F2 Encryption2 round trip");
                        byte[] replyWire = codec.encryptFrame(3, ack);
                        require(ThrottleLightingProtocol.readSettings(codec.decryptFrame(replyWire).plain).sameSetting(setting),
                                "F2 encrypted ACK parsed");
                    }
                }
            }
        }
        require(Arrays.equals(normalBefore, LightingProtocol.setRequest(LightingProtocol.defaults())), "F1 bytes untouched by F2 operations");
        require(!ThrottleLightingProtocol.isSettingsReply(null), "reject null F2");
        require(!ThrottleLightingProtocol.isSettingsReply(Arrays.copyOf(ack, 18)), "reject short F2");
        require(!ThrottleLightingProtocol.isSettingsReply(Arrays.copyOf(ack, 20)), "reject trailing F2");
        for (int index : new int[]{0,1,2,3,4,5,6,7,18}) {
            byte[] bad = ack.clone(); bad[index] ^= 1;
            require(!ThrottleLightingProtocol.isSettingsReply(bad), "bad F2 header " + index);
        }
        for (int[] badField : new int[][]{{8,2},{8,255},{9,101},{9,255},{10,3},{10,255}}) {
            byte[] bad = ack.clone(); bad[badField[0]] = (byte) badField[1];
            require(!ThrottleLightingProtocol.isSettingsReply(bad), "bad F2 value " + badField[0]);
        }
        invalid(() -> new ThrottleLightingProtocol.Settings(true, 50, 0, 1, 2, 3, 0, 0));
        invalid(() -> new ThrottleLightingProtocol.Settings(false, -1, 0, 1, 2, 3, 0, 0));
        invalid(() -> new ThrottleLightingProtocol.Settings(false, 101, 0, 1, 2, 3, 0, 0));
        invalid(() -> new ThrottleLightingProtocol.Settings(false, 50, 3, 1, 2, 3, 0, 0));
        invalid(() -> new ThrottleLightingProtocol.Settings(false, 50, 0, 1, 2, 3, 0, 256));
        invalid(() -> new ThrottleLightingProtocol.Settings(false, 50, 1, 1, 2, 3, 65536, 0));
        invalid(() -> new ThrottleLightingProtocol.Settings(false, 50, 1, 1, 2, 256, 0, 0));
        invalid(() -> ThrottleLightingProtocol.setRequest(null));
        byte[] inputs = hex("5AA50A013E71F3010F80E80360EA8813A5");
        require(ThrottleLightingProtocol.isInputsReply(inputs), "accept valid F3");
        require(!ThrottleLightingProtocol.isSettingsReply(inputs) && !LightingProtocol.isReply(inputs), "F3 isolated");
        ThrottleLightingProtocol.Inputs read = ThrottleLightingProtocol.readInputs(inputs);
        require(read.value(0) == 128 && read.value(1) == 1000 && read.value(2) == 60000 && read.vcu5vAd == 5000, "F3 LE decoding");
        for (int source = 0; source < 3; source++) require(read.validFor(source), "F3 validity bit " + source);
        byte[] badMask = inputs.clone(); badMask[8] = 16;
        require(!ThrottleLightingProtocol.isInputsReply(badMask), "reject unknown F3 mask bits");
        byte[] invalidInputs = inputs.clone(); invalidInputs[8] = 0;
        for (int source = 0; source < 3; source++) require(!ThrottleLightingProtocol.readInputs(invalidInputs).validFor(source), "zero mask invalid");
        for (int index : new int[]{0,1,2,3,4,5,6,7,16}) {
            byte[] bad = inputs.clone(); bad[index] ^= 1;
            require(!ThrottleLightingProtocol.isInputsReply(bad), "bad F3 header " + index);
        }
        require(!ThrottleLightingProtocol.isInputsReply(Arrays.copyOf(inputs, 16)), "reject short F3");
        byte[] encrypted = codec.encryptFrame(3, inputs);
        require(ThrottleLightingProtocol.readInputs(codec.decryptFrame(encrypted).plain).vcu5vAd == 5000, "F3 actual Encryption2 round trip");
        encrypted[11] ^= 1;
        require(!codec.decryptFrame(encrypted).valid, "F3 tamper fails MAC");
        ThrottleLightingProtocol.Settings resetSource = new ThrottleLightingProtocol.Settings(true, 60, 0, 1, 2, 3, 5, 220).withSource(2);
        require(!resetSource.enabled && !resetSource.calibrated(), "changing source clears calibration and enable");
        System.out.println("ThrottleLightingProtocolSelfTest PASS (" + assertions + " assertions)");
    }
    private static byte[] reply(byte[] request) { byte[] x=request.clone(); x[3]=1; x[4]=0x3E; x[5]=0x71; return x; }
    private static void equal(String expected, byte[] value) { require(Arrays.equals(hex(expected),value), "exact wire bytes"); }
    private static void invalid(Runnable call) { try { call.run(); } catch(IllegalArgumentException expected) { assertions++; return; } throw new AssertionError("expected reject"); }
    private static void require(boolean ok,String why) { if(!ok) throw new AssertionError(why); assertions++; }
    private static byte[] hex(String x) { byte[] b=new byte[x.length()/2]; for(int i=0;i<b.length;i++) b[i]=(byte)Integer.parseInt(x.substring(i*2,i*2+2),16); return b; }
}
