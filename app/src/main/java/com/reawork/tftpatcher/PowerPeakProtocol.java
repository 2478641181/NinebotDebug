package com.reawork.tftpatcher;

/** F5: boot-local positive raw peak and its independent running-light rule. */
final class PowerPeakProtocol {
    static final int INDEX = 0xF5;
    static final int RAW_VALID = 1, PEAK_VALID = 2, THRESHOLD_MET = 4, SAMPLED = 8;

    private PowerPeakProtocol() { }

    static final class Settings {
        final boolean enabled;
        final int thresholdPercent, red, green, blue;

        Settings(boolean enabled, int thresholdPercent, int red, int green, int blue) {
            if (thresholdPercent < 0 || thresholdPercent > 100) throw new IllegalArgumentException("阈值须为 0 到 100 的整数百分比");
            if ((red | green | blue) < 0 || red > 255 || green > 255 || blue > 255) throw new IllegalArgumentException("颜色须为 0 到 255");
            this.enabled=enabled;this.thresholdPercent=thresholdPercent;this.red=red;this.green=green;this.blue=blue;
        }

        int rgb() { return 0xFF000000 | red << 16 | green << 8 | blue; }
        Settings withEnabled(boolean enabled) { return new Settings(enabled, thresholdPercent, red, green, blue); }
        boolean sameSetting(Settings other) { return other != null && enabled==other.enabled && thresholdPercent==other.thresholdPercent
                && red==other.red && green==other.green && blue==other.blue; }
    }

    static final class Snapshot {
        final Settings settings;
        final int flags, raw, peak, percent;
        final long tick;
        Snapshot(Settings settings, int flags, int raw, int peak, int percent, long tick) {
            this.settings=settings;this.flags=flags;this.raw=raw;this.peak=peak;this.percent=percent;this.tick=tick;
        }
        boolean rawValid() { return (flags & RAW_VALID) != 0; }
        boolean peakValid() { return (flags & PEAK_VALID) != 0; }
        boolean sampled() { return (flags & SAMPLED) != 0; }
        boolean thresholdMet() { return (flags & THRESHOLD_MET) != 0; }
        boolean percentValid() { return rawValid() && peakValid() && raw >= 0; }
        String rawText() { return rawValid() ? Integer.toString(raw) : "不可用"; }
        String peakText() { return peakValid() ? Integer.toString(peak) : "尚未学到正值"; }
        String percentText() { return percentValid() ? percent + "%" : "—"; }
    }

    static Settings defaults() { return new Settings(false,50,255,105,180); }
    static byte[] readRequest() { return frame(new byte[0]); }
    static byte[] clearPeakRequest() { return frame(new byte[8]); }
    static byte[] setRequest(Settings value) {
        if (value==null) throw new IllegalArgumentException("功率爆闪设置不能为空");
        return frame(new byte[]{1,(byte)(value.enabled?1:0),(byte)value.thresholdPercent,(byte)value.red,(byte)value.green,(byte)value.blue,0,(byte)0xA5});
    }
    private static byte[] frame(byte[] payload) {
        byte[] frame=new byte[7+payload.length];
        frame[0]=0x5A;frame[1]=(byte)0xA5;frame[2]=(byte)payload.length;frame[3]=0x3E;frame[4]=1;frame[5]=0x70;frame[6]=(byte)INDEX;
        System.arraycopy(payload,0,frame,7,payload.length);return frame;
    }

    static boolean isReply(byte[] frame) {
        if(frame==null || frame.length!=24 || (frame[0]&255)!=0x5A || (frame[1]&255)!=0xA5 || (frame[2]&255)!=17
                || (frame[3]&255)!=1 || (frame[4]&255)!=0x3E || (frame[5]&255)!=0x71 || (frame[6]&255)!=INDEX
                || frame[7]!=1 || (frame[8]&255)>1 || (frame[9]&255)>100 || (frame[13]&~15)!=0 || (frame[18]&255)>100
                || (frame[23]&255)!=0xA5) return false;
        int flags=frame[13]&255,raw=signed16(frame,14),peak=unsigned16(frame,16),percent=frame[18]&255;
        if (((flags&PEAK_VALID)!=0)!=(peak>0) || peak>32767) return false;
        if ((flags&SAMPLED)==0 && (flags!=0 || raw!=0 || peak!=0 || percent!=0 || uint32(frame,19)!=0)) return false;
        if ((flags&RAW_VALID)==0 && raw!=0) return false;
        if ((flags&RAW_VALID)!=0 && raw>peak) return false;
        int expected=(flags&RAW_VALID)!=0 && raw>0 && peak>0 ? raw*100/peak : 0;
        if(percent!=expected) return false;
        boolean met=frame[8]==1 && (flags&RAW_VALID)!=0 && raw>0 && peak>0 && raw*100>(frame[9]&255)*peak;
        return ((flags&THRESHOLD_MET)!=0)==met;
    }

    static Snapshot parseReply(byte[] frame) {
        if(!isReply(frame)) throw new IllegalArgumentException("F5 功率峰值回执格式无效");
        return new Snapshot(new Settings(frame[8]==1,frame[9]&255,frame[10]&255,frame[11]&255,frame[12]&255),
                frame[13]&255,signed16(frame,14),unsigned16(frame,16),frame[18]&255,uint32(frame,19));
    }
    private static int unsigned16(byte[] value,int offset) { return (value[offset]&255)|((value[offset+1]&255)<<8); }
    private static int signed16(byte[] value,int offset) { return (short)unsigned16(value,offset); }
    private static long uint32(byte[] value,int offset) { return (value[offset]&255L)|((value[offset+1]&255L)<<8)|((value[offset+2]&255L)<<16)|((value[offset+3]&255L)<<24); }
}
