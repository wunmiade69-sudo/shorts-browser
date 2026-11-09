package com.shorts.downloader;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Platform-neutral Shorts Transfer v1 wire format. No cloud, account, or Android dependency.
 * This is an initial protocol and MUST be device-interoperability and security audited before
 * being used as a high-assurance production transfer service.
 *
 * Every frame is authenticated and encrypted with AES-256-GCM. Sender/receiver use separate
 * derived keys, fresh random 96-bit nonces and direction + sequential frame counter as AAD.
 * Recipients never publish an incomplete file. Pairing QR contains a one-session 256-bit secret;
 * it must not be posted publicly. No unauthenticated file payload is ever accepted.
 */
public final class TransferWire {
    public static final int PORT_HINT = 42771;
    public static final int MAX_FILES = 100;
    public static final int MAX_FRAME = 65536;
    public static final int CHUNK = 49152;
    public static final long MAX_FILE_BYTES = 20L * 1024 * 1024 * 1024; // Per-file safety ceiling.
    public static final long MAX_BATCH_BYTES = 40L * 1024 * 1024 * 1024;
    private static final byte[] PROTOCOL = "STX1".getBytes(StandardCharsets.US_ASCII);
    private static final SecureRandom RANDOM = new SecureRandom();
    private TransferWire() {}

    public static byte[] newSecret() {
        byte[] bytes = new byte[32]; RANDOM.nextBytes(bytes); return bytes;
    }

    public static final class Ticket {
        public final String host;
        public final int port;
        public final byte[] secret;
        public final String ssid;
        public final String wifiPassword;
        Ticket(String host, int port, byte[] secret, String ssid, String password) {
            this.host = host; this.port = port; this.secret = secret.clone();
            this.ssid = ssid; this.wifiPassword = password;
        }
    }

    private static String encode(String value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
    private static String decode(String value) throws IOException {
        try { return new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8); }
        catch (IllegalArgumentException e) { throw new IOException("Invalid QR data", e); }
    }
    public static String ticket(String host, int port, byte[] secret, String ssid, String password) {
        if (host == null || host.length() > 80 || port < 1 || port > 65535 || secret.length != 32)
            throw new IllegalArgumentException("Invalid pairing ticket");
        return "STX1|" + encode(host) + "|" + port + "|"
                + Base64.getUrlEncoder().withoutPadding().encodeToString(secret)
                + "|" + encode(ssid == null ? "" : ssid) + "|" + encode(password == null ? "" : password);
    }
    public static Ticket parseTicket(String scanned) throws IOException {
        if (scanned == null || scanned.length() > 2048) throw new IOException("Invalid QR size");
        String[] fields = scanned.split("\\|", -1);
        if (fields.length != 6 || !"STX1".equals(fields[0])) throw new IOException("Not a Shorts Transfer QR code");
        String host = decode(fields[1]);
        int port;
        try { port = Integer.parseInt(fields[2]); }
        catch (NumberFormatException e) { throw new IOException("Invalid port", e); }
        byte[] secret;
        try { secret = Base64.getUrlDecoder().decode(fields[3]); }
        catch (IllegalArgumentException e) { throw new IOException("Invalid pairing secret", e); }
        if ((!"gateway".equals(host) && !isLanIpv4(host)) || port < 1024 || port > 65535 || secret.length != 32)
            throw new IOException("Invalid pairing address");
        String ssid = decode(fields[4]), password = decode(fields[5]);
        if (ssid.length() > 32 || password.length() > 63 || (!ssid.isEmpty() && password.length() < 8))
            throw new IOException("Invalid Wi-Fi configuration");
        return new Ticket(host, port, secret, ssid, password);
    }
    // Do not permit arbitrary Internet or localhost targets from untrusted QR codes.
    public static boolean isLanIpv4(String address) {
        if (address == null || address.length() > 15 || !address.matches("[0-9.]+")) return false;
        String[] octets = address.split("\\.");
        if (octets.length != 4) return false;
        int[] p = new int[4];
        try {
            for (int i = 0; i < 4; i++) {
                if (octets[i].length() < 1 || octets[i].length() > 3) return false;
                p[i] = Integer.parseInt(octets[i]);
                if (p[i] > 255 || p[i] < 0) return false;
            }
        } catch (NumberFormatException ex) { return false; }
        return p[0] == 10 || (p[0] == 172 && p[1] >= 16 && p[1] <= 31)
                || (p[0] == 192 && p[1] == 168);
    }

    private static byte[] derive(byte[] secret, String label) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret, "HmacSHA256"));
        return mac.doFinal(("shorts-transfer-v1/" + label).getBytes(StandardCharsets.UTF_8));
    }

    public static final class Channel {
        private final DataInputStream in;
        private final DataOutputStream out;
        private final SecretKeySpec incomingKey, outgoingKey;
        private final byte[] inDirection, outDirection;
        private long reads, writes;
        private final Object inputLock = new Object(), outputLock = new Object();
        public Channel(InputStream input, OutputStream output, byte[] secret, boolean sender)
                throws IOException {
            if (secret == null || secret.length != 32) throw new IOException("Invalid session key");
            in = new DataInputStream(input); out = new DataOutputStream(output);
            try {
                incomingKey = new SecretKeySpec(derive(secret, sender ? "receiver" : "sender"), "AES");
                outgoingKey = new SecretKeySpec(derive(secret, sender ? "sender" : "receiver"), "AES");
            } catch (GeneralSecurityException e) { throw new IOException("Crypto unavailable", e); }
            inDirection = (sender ? "R" : "S").getBytes(StandardCharsets.US_ASCII);
            outDirection = (sender ? "S" : "R").getBytes(StandardCharsets.US_ASCII);
        }
        private byte[] aad(byte[] direction, long sequence) throws IOException {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream d = new DataOutputStream(bytes);
            d.write(PROTOCOL); d.write(direction); d.writeLong(sequence);
            return bytes.toByteArray();
        }
        public void send(byte[] plaintext) throws IOException {
            synchronized (outputLock) {
            if (plaintext == null || plaintext.length > MAX_FRAME - 28) throw new IOException("Oversized frame");
            try {
                byte[] nonce = new byte[12]; RANDOM.nextBytes(nonce);
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.ENCRYPT_MODE, outgoingKey, new GCMParameterSpec(128, nonce));
                cipher.updateAAD(aad(outDirection, writes++));
                byte[] encrypted = cipher.doFinal(plaintext);
                out.writeInt(nonce.length + encrypted.length); out.write(nonce); out.write(encrypted); out.flush();
            } catch (GeneralSecurityException e) { throw new IOException("Could not encrypt transfer", e); }
            }
        }
        /** Send an offer command and its manifest as one uninterrupted pair. */
        public void sendPair(byte[] first, byte[] second) throws IOException {
            synchronized (outputLock) { send(first); send(second); }
        }
        public byte[] receive() throws IOException {
            synchronized (inputLock) {
            int size = in.readInt();
            if (size < 28 || size > MAX_FRAME) throw new IOException("Unsafe transfer frame length");
            byte[] nonce = new byte[12]; in.readFully(nonce);
            byte[] encrypted = new byte[size - nonce.length]; in.readFully(encrypted);
            try {
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.DECRYPT_MODE, incomingKey, new GCMParameterSpec(128, nonce));
                cipher.updateAAD(aad(inDirection, reads++));
                return cipher.doFinal(encrypted);
            } catch (GeneralSecurityException e) { throw new IOException("Transfer authentication failed", e); }
            }
        }
        public void sendText(String value) throws IOException { send(value.getBytes(StandardCharsets.UTF_8)); }
        public String receiveText() throws IOException {
            byte[] frame = receive();
            if (frame.length > 4096) throw new IOException("Unexpected response size");
            return new String(frame, StandardCharsets.UTF_8);
        }
    }
    public static final class Item {
        public final String name; public final long size;
        public Item(String name, long size) throws IOException {
            if (name == null || name.isEmpty() || name.length() > 180 || name.indexOf('\u0000') != -1 ||
                    size < 0 || size > MAX_FILE_BYTES) throw new IOException("Invalid selected file");
            this.name = name; this.size = size;
        }
    }
    private static void writeString(DataOutputStream out, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > 768) throw new IOException("Invalid UTF-8 field length");
        out.writeShort(bytes.length); out.write(bytes);
    }
    private static String readString(DataInputStream in) throws IOException {
        int len = in.readUnsignedShort();
        if (len > 768) throw new IOException("Invalid UTF-8 field length");
        byte[] bytes = new byte[len]; in.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }
    public static byte[] manifest(ArrayList<Item> items) throws IOException {
        if (items == null || items.isEmpty() || items.size() > MAX_FILES) throw new IOException("Invalid batch size");
        ByteArrayOutputStream buffer = new ByteArrayOutputStream(); DataOutputStream out = new DataOutputStream(buffer);
        writeString(out,"FILES1"); out.writeInt(items.size());
        long total = 0;
        for (Item item : items) {
            total += item.size;
            if (total > MAX_BATCH_BYTES) throw new IOException("Total files exceed transfer limit");
            writeString(out,item.name); out.writeLong(item.size);
        }
        out.flush();
        if (buffer.size() > 32768) throw new IOException("Too many file names");
        return buffer.toByteArray();
    }
    public static ArrayList<Item> readManifest(byte[] bytes) throws IOException {
        if (bytes == null || bytes.length > 32768) throw new IOException("Unsafe file list");
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
        if (!"FILES1".equals(readString(in))) throw new IOException("Invalid file list");
        int count = in.readInt();
        if (count < 1 || count > MAX_FILES) throw new IOException("Invalid file count");
        ArrayList<Item> items = new ArrayList<>(); long total = 0;
        for (int i=0; i<count; i++) {
            Item item = new Item(readString(in), in.readLong());
            items.add(item); total += item.size;
            if (total > MAX_BATCH_BYTES) throw new IOException("Transfer too large");
        }
        if (in.available() != 0) throw new IOException("Invalid trailing metadata");
        return items;
    }
    public static String safeFilename(String original) {
        String name = original.replace('\\', '_').replace('/', '_')
                .replaceAll("[\\p{Cntrl}\\p{Cf}]", "_").trim();
        if (name.equals(".") || name.equals("..") || name.isEmpty()) name = "Shared_file";
        if (name.startsWith(".")) name = "Shared" + name;
        return name.length() > 150 ? name.substring(0, 150) : name;
    }
    public static byte[] chunk(byte[] data, int len) throws IOException {
        if (len < 0 || len > CHUNK) throw new IOException("Unsafe chunk");
        ByteArrayOutputStream memory = new ByteArrayOutputStream(len+5);
        memory.write('D'); memory.write((len >>> 24) & 255); memory.write((len >>> 16) & 255);
        memory.write((len >>> 8) & 255); memory.write(len & 255); memory.write(data,0,len);
        return memory.toByteArray();
    }
    public static int readChunk(byte[] frame, OutputStream out, MessageDigest digest, long remaining) throws IOException {
        if (frame.length < 5 || frame[0] != 'D') throw new IOException("Unexpected transfer data");
        int len = ((frame[1]&255)<<24)|((frame[2]&255)<<16)|((frame[3]&255)<<8)|(frame[4]&255);
        if (len < 1 || len > CHUNK || len > remaining || frame.length != len+5)
            throw new IOException("Invalid chunk boundary");
        out.write(frame,5,len); digest.update(frame,5,len); return len;
    }
    public static byte[] hashFinish(MessageDigest digest) {
        byte[] sum=digest.digest(); byte[] frame=new byte[33]; frame[0]='H';
        System.arraycopy(sum,0,frame,1,32); return frame;
    }
    public static boolean verifyHash(byte[] frame, MessageDigest digest) {
        if (frame.length != 33 || frame[0] != 'H') return false;
        byte[] expected=digest.digest(); byte[] actual=new byte[32];
        System.arraycopy(frame,1,actual,0,32);
        return MessageDigest.isEqual(expected,actual);
    }
}
