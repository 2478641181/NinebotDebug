package com.reawork.tftpatcher;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class PowerDiagnosticSelfTest {
    private static int assertions;

    public static void main(String[] args) throws Exception {
        require(hex(PowerDiagnosticProtocol.readRequest()).equals("5aa5003e0170f4"), "exact F4 query");
        NinebotEncryption2 codec = new NinebotEncryption2("NINEBOT_TEST");
        codec.establish(unhex("00112233445566778899aabbccddeeff"), unhex("ffeeddccbbaa99887766554433221100"));
        List<String> vectors = new ArrayList<>();
        for (int raw : new int[]{-32768, -8000, -1, 0, 1, 1999, 8000, 32767}) {
            for (int base : new int[]{-32768, -1, 0, 1, 1000, 32767}) {
                for (long tick : new long[]{0, 0x7FFFFFFFL, 0x80000000L, 0xFFFFFFFFL}) {
                    int flags = base > 0 ? 7 : 6;
                    int norm = base > 0 ? (short) (raw * 1000 / base) : 0;
                    byte[] frame = reply(flags, norm, raw, base, tick);
                    require(PowerDiagnosticProtocol.isReply(frame), "valid F4 snapshot");
                    PowerDiagnosticProtocol.Sample sample = PowerDiagnosticProtocol.parseReply(frame);
                    require(sample.raw == raw && sample.divisor == base && sample.normalized == norm && sample.tick == tick, "signed LE values and uint32 tick");
                    require(sample.rawValid() && sample.divisorValid() && sample.normalizedValid() == (base > 0), "per-field validity");
                    require(!LightingProtocol.isReply(frame) && !ThrottleLightingProtocol.isInputsReply(frame)
                            && !ThrottleLightingProtocol.isSettingsReply(frame), "F4 isolated");
                    byte[] encrypted = codec.encryptFrame(2, frame);
                    NinebotEncryption2.DecryptedFrame decrypted = codec.decryptFrame(encrypted);
                    require(encrypted.length == 26 && decrypted.valid && Arrays.equals(decrypted.plain, frame), "actual Encryption2 ACK round trip");
                    encrypted[11] ^= 1;
                    require(!codec.decryptFrame(encrypted).valid, "tampering detected");
                    if (tick == 0xFFFFFFFFL) vectors.add("{\"request_hex\":\"" + hex(PowerDiagnosticProtocol.readRequest())
                            + "\",\"reply_hex\":\"" + hex(frame) + "\",\"raw\":" + raw + ",\"divisor\":" + base
                            + ",\"tick\":" + tick + ",\"status\":" + flags + ",\"normalized\":" + norm + "}");
                }
            }
        }
        for (int flags : new int[]{0, 2, 4, 6, 7}) {
            byte[] frame = reply(flags, 7, -15, 3, 5);
            require(PowerDiagnosticProtocol.isReply(frame), "accept independent validity flags");
            PowerDiagnosticProtocol.Sample sample = PowerDiagnosticProtocol.parseReply(frame);
            require(sample.rawValid() == ((flags & 2) != 0) && sample.divisorValid() == ((flags & 4) != 0), "validity independent");
            if ((flags & 1) == 0) require(sample.normalizedText().equals("无效"), "invalid does not look current");
        }
        for (int flags : new int[]{1, 3, 5, 8, 15, 128, 255}) require(!PowerDiagnosticProtocol.isReply(reply(flags, 1, 1, 1, 1)), "reject flags/inconsistent normalized");
        require(!PowerDiagnosticProtocol.isReply(reply(7, 0, 1, 0, 1)), "nonpositive divisor cannot validate normalized");
        require(!PowerDiagnosticProtocol.isReply(reply(7, 0, 1, -1, 1)), "negative divisor cannot validate normalized");
        byte[] frame = reply(7, -1000, -1, 1, 0xFFFFFFFFL);
        for (int pos : new int[]{0,1,2,3,4,5,6,7,19}) { byte[] bad = frame.clone(); bad[pos] ^= 1; require(!PowerDiagnosticProtocol.isReply(bad), "reject header/marker" + pos); }
        for (int length : new int[]{0, 7, 19, 21}) require(!PowerDiagnosticProtocol.isReply(Arrays.copyOf(frame, length)), "reject wrong length");
        require(!PowerDiagnosticProtocol.isReply(null), "reject null");
        byte[] queryWire = codec.encryptFrame(2, PowerDiagnosticProtocol.readRequest());
        require(queryWire.length == 13 && codec.decryptFrame(queryWire).valid, "actual empty query Encryption2");
        framingTests(codec, frame);
        pollerTests();
        if (args.length > 0) Files.write(Path.of(args[0]), ("{\"protocol\":\"F4\",\"vectors\":[" + String.join(",", vectors) + "]}\n").getBytes(StandardCharsets.UTF_8));
        System.out.println("PowerDiagnosticSelfTest PASS (" + assertions + " assertions, " + vectors.size() + " firmware vectors)");
    }

    private static void framingTests(NinebotEncryption2 codec, byte[] ack) throws Exception {
        byte[] wire = codec.encryptFrame(3, ack);
        for (int split=1; split<wire.length; split++) {
            EncryptedNotificationBuffer buffer = new EncryptedNotificationBuffer();
            require(buffer.append(Arrays.copyOfRange(wire,0,split)).isEmpty(), "fragment incomplete " + split);
            List<byte[]> result = buffer.append(Arrays.copyOfRange(wire,split,wire.length));
            require(result.size()==1 && Arrays.equals(result.get(0),wire), "fragment joins " + split);
            require(PowerDiagnosticProtocol.parseReply(codec.decryptFrame(result.get(0)).plain).raw==-1, "fragment actual decryption " + split);
        }
        EncryptedNotificationBuffer bytes = new EncryptedNotificationBuffer();
        int count=0;
        for(byte b:wire) count+=bytes.append(new byte[]{b}).size();
        require(count==1, "bytewise fragmentation");
        byte[] next = codec.encryptFrame(4, ack);
        byte[] joined = new byte[wire.length+next.length];
        System.arraycopy(wire,0,joined,0,wire.length);System.arraycopy(next,0,joined,wire.length,next.length);
        List<byte[]> result = new EncryptedNotificationBuffer().append(joined);
        require(result.size()==2 && Arrays.equals(result.get(0),wire) && Arrays.equals(result.get(1),next), "coalesced frames");
        byte[] noise = new byte[wire.length+4];System.arraycopy(new byte[]{0,1,2,3},0,noise,0,4);System.arraycopy(wire,0,noise,4,wire.length);
        require(new EncryptedNotificationBuffer().append(noise).size()==1, "noise before frame");
        bytes.append(Arrays.copyOf(wire,8));bytes.reset();
        require(bytes.append(wire).size()==1, "reconnect resets partial frame");
    }

    private static void pollerTests() {
        FakeScheduler schedule = new FakeScheduler();
        List<CompletableFuture<Integer>> pending = new ArrayList<>();
        List<Integer> samples = new ArrayList<>();
        List<Throwable> errors = new ArrayList<>();
        List<Boolean> states = new ArrayList<>();
        PowerDiagnosticPoller<Integer> poller = new PowerDiagnosticPoller<>(schedule, () -> {
            CompletableFuture<Integer> future = new CompletableFuture<>(); pending.add(future); return future;
        }, new PowerDiagnosticPoller.Listener<Integer>() {
            public void onSample(Integer value) { samples.add(value); }
            public void onError(Throwable error) { errors.add(error); }
            public void onRunningChanged(boolean running) { states.add(running); }
        });
        require(poller.whenIdle().isDone(), "initial poller idle");
        poller.start(); poller.start(); schedule.advance(0);
        CompletableFuture<Void> firstIdle = poller.whenIdle();
        require(!firstIdle.isDone(), "request drain waits for actual completion");
        require(pending.size() == 1 && poller.isInFlight(), "start idempotent and one request");
        schedule.advance(10000); require(pending.size() == 1, "no overlap while in flight");
        pending.get(0).complete(10); schedule.advance(0);
        require(firstIdle.isDone(), "successful request drains for exclusive setting");
        require(samples.equals(Arrays.asList(10)), "successful delivery");
        schedule.advance(499); require(pending.size() == 1, "success waits 500 ms");
        schedule.advance(1); require(pending.size() == 2, "success resumes after delay");
        poller.pause(); CompletableFuture<Void> pausedIdle = poller.whenIdle();
        require(!pausedIdle.isDone(), "pause does not pretend in-flight request drained");
        pending.get(1).complete(11); schedule.advance(0);
        require(pausedIdle.isDone(), "paused late request completes drain future");
        require(samples.size() == 1 && !poller.isRunning() && !poller.isInFlight(), "pause ignores late result");
        schedule.advance(5000); require(pending.size() == 2, "pause cancels future requests");
        poller.start(); schedule.advance(0); require(pending.size() == 3, "resume starts once");
        poller.pause(); poller.start(); schedule.advance(0);
        require(pending.size() == 3, "restart cannot overlap old flight");
        pending.get(2).complete(12); schedule.advance(0);
        require(samples.size() == 1 && pending.size() == 4, "old epoch ignored and new flight starts after drain");
        pending.get(3).completeExceptionally(new IllegalStateException("timeout")); schedule.advance(0);
        require(errors.size() == 1, "error delivered");
        schedule.advance(999); require(pending.size() == 4, "first error waits 1 second");
        schedule.advance(1); pending.get(4).completeExceptionally(new IllegalStateException("timeout2")); schedule.advance(0);
        schedule.advance(1999); require(pending.size() == 5, "second error waits 2 seconds");
        schedule.advance(1); pending.get(5).completeExceptionally(new IllegalStateException("timeout3")); schedule.advance(0);
        schedule.advance(2999); require(pending.size() == 6, "third error waits 3 seconds");
        schedule.advance(1); pending.get(6).complete(20); schedule.advance(0);
        require(samples.equals(Arrays.asList(10,20)), "success after errors");
        schedule.advance(500); require(pending.size() == 8, "success resets interval");
        poller.close(); CompletableFuture<Void> closingIdle = poller.whenIdle();
        require(!closingIdle.isDone(), "close drain waits for actual outstanding request");
        pending.get(7).complete(30); schedule.advance(0); poller.start(); schedule.advance(10000);
        require(closingIdle.isDone(), "closed late request resolves drain without new polling");
        require(pending.size() == 8 && samples.size() == 2 && !poller.isRunning(), "close permanent and late callback suppressed");
        require(states.equals(Arrays.asList(true,false,true,false,true,false)), "running state sequence");
    }

    private static byte[] reply(int flags, int norm, int raw, int base, long tick) {
        byte[] out = new byte[20];
        byte[] header = unhex("5aa50d013e71f401");
        System.arraycopy(header, 0, out, 0, header.length);
        out[19] = (byte) 0xA5;
        out[8]=(byte)flags; put16(out,9,norm); put16(out,11,raw); put16(out,13,base);
        for(int i=0;i<4;i++) out[15+i]=(byte)(tick >>> (i*8));
        return out;
    }
    private static void put16(byte[] out,int pos,int value) { out[pos]=(byte)value; out[pos+1]=(byte)(value>>>8); }
    private static String hex(byte[] value) { StringBuilder b=new StringBuilder(); for(byte x:value)b.append(String.format("%02x",x&255));return b.toString(); }
    private static byte[] unhex(String value) { byte[] b=new byte[value.length()/2];for(int i=0;i<b.length;i++)b[i]=(byte)Integer.parseInt(value.substring(i*2,i*2+2),16);return b; }
    private static void require(boolean valid,String message) { if(!valid)throw new AssertionError(message);assertions++; }

    private static final class FakeScheduler implements PowerDiagnosticPoller.Scheduler {
        long now;
        List<Event> events = new ArrayList<>();
        public PowerDiagnosticPoller.Ticket post(Runnable action,long delay) { Event event=new Event(now+delay,action);events.add(event);return ()->event.cancelled=true; }
        void advance(long delta) { long target=now+delta;while(true){Event event=events.stream().filter(x->!x.cancelled&&x.when<=target).min(Comparator.comparingLong(x->x.when)).orElse(null);if(event==null)break;events.remove(event);now=event.when;event.action.run();}now=target; }
        static final class Event { long when;Runnable action;boolean cancelled;Event(long when,Runnable action){this.when=when;this.action=action;} }
    }
}
