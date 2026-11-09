package com.shorts.downloader;

import java.io.Closeable;
import java.io.EOFException;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * STX2 persistent, bidirectional local-Wi-Fi session.
 *
 * A single reader owns each incoming encrypted frame stream. Outbound batches have
 * one writer thread per phone. Both peers may offer batches simultaneously: ACKs
 * are delivered to the outbound worker through a latch, not by stealing frames
 * from the inbound reader. No cloud, Android API, or file-system permission used.
 * This protocol is still experimental and requires two-device and security review.
 */
public final class TransferSession implements Closeable {
    public interface InputProvider { InputStream open(int index) throws IOException; }
    public interface Listener {
        boolean approve(String peer, List<TransferWire.Item> files);
        void progress(boolean outgoing, long done, long total, String name);
        void batchComplete(boolean outgoing, int count);
        void error(String message);
        void disconnected();
    }

    private final Socket socket;
    private final TransferWire.Channel channel;
    private final File incomingDirectory;
    private final Listener listener;
    private final String peerName;
    private final AtomicBoolean running = new AtomicBoolean(true);
    private final AtomicBoolean sending = new AtomicBoolean(false);
    private final Object acknowledgements = new Object();
    private CountDownLatch ackLatch;
    private String lastAck;
    private Thread reader;
    private volatile Thread outbound;
    private Thread heartbeat;

    public static String displayName(String name) {
        if (name == null) return "Android phone";
        String cleaned = name.replaceAll("[\\p{Cntrl}\\r\\n]", " ").trim();
        return cleaned.isEmpty() ? "Android phone" : cleaned.substring(0, Math.min(55, cleaned.length()));
    }

    /** Call on a worker thread, with an already connected socket. */
    public TransferSession(Socket peer, byte[] secret, boolean initiator, String deviceName,
                           File incomingDirectory, Listener events) throws IOException {
        this.socket = peer;
        this.incomingDirectory = incomingDirectory;
        this.listener = events;
        peer.setKeepAlive(true);
        peer.setSoTimeout(20000);
        channel = new TransferWire.Channel(peer.getInputStream(), peer.getOutputStream(), secret, initiator);
        if (initiator) {
            channel.sendText("HELLO2:" + displayName(deviceName));
            String reply = channel.receiveText();
            if (!reply.startsWith("READY2:")) throw new IOException("Incompatible receiving device");
            peerName = displayName(reply.substring(7));
        } else {
            String hello = channel.receiveText();
            if (!hello.startsWith("HELLO2:")) throw new IOException("Incompatible sending device");
            peerName = displayName(hello.substring(7));
            channel.sendText("READY2:" + displayName(deviceName));
        }
        peer.setSoTimeout(90000); // Heartbeats detect broken links; no per-batch expiry.
    }

    public String peerName() { return peerName; }
    public boolean isConnected() { return running.get(); }
    public boolean isSending() { return sending.get(); }

    public void start() {
        reader = new Thread(this::readLoop, "shorts-transfer-session-reader");
        reader.start();
        heartbeat = new Thread(()->{
            while(running.get()){
                try {
                    Thread.sleep(18000);
                    if(running.get())channel.sendText("PING2");
                } catch(InterruptedException stopped){Thread.currentThread().interrupt();return;}
                  catch(IOException failure){if(running.get())close();return;}
            }
        },"shorts-transfer-session-heartbeat");
        heartbeat.setDaemon(true);
        heartbeat.start();
    }

    /** Send another batch over the same established connection (never scan again). */
    public boolean sendBatch(List<TransferWire.Item> files, InputProvider sources) {
        if (!running.get() || !sending.compareAndSet(false, true)) return false;
        final ArrayList<TransferWire.Item> batch = new ArrayList<>(files);
        try { TransferWire.manifest(batch); }
        catch (IOException invalid) { sending.set(false); listener.error(invalid.getMessage()); return false; }
        outbound = new Thread(() -> {
            try {
                startAck();
                channel.sendPair("OFFER2".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                        TransferWire.manifest(batch));
                String answer = waitForAck();
                if (!"ACCEPT2".equals(answer)) {
                    listener.error("BUSY2".equals(answer) ? "Receiver is busy. Try again." :
                            "NO_SPACE2".equals(answer) ? "Receiver does not have enough storage" : "Receiver declined this batch");
                    return;
                }
                long total = 0, done = 0;
                for (TransferWire.Item item : batch) total += item.size;
                for (int i = 0; i < batch.size(); i++) {
                    TransferWire.Item item = batch.get(i);
                    MessageDigest hash = MessageDigest.getInstance("SHA-256");
                    long remaining = item.size;
                    startAck(); // Must be registered BEFORE sending last chunk/hash.
                    try (InputStream stream = sources.open(i)) {
                        if (stream == null) throw new IOException("Cannot read " + item.name);
                        byte[] bytes = new byte[TransferWire.CHUNK];
                        while (remaining > 0) {
                            if (!running.get()) throw new IOException("Disconnected");
                            int n = stream.read(bytes, 0, (int) Math.min(remaining, bytes.length));
                            if (n < 0) throw new EOFException("File changed: " + item.name);
                            if (n == 0) continue;
                            hash.update(bytes, 0, n);
                            channel.send(TransferWire.chunk(bytes, n));
                            remaining -= n; done += n;
                            listener.progress(true, done, total, item.name);
                        }
                        if (stream.read() != -1) throw new IOException("File changed while sending: " + item.name);
                    }
                    channel.send(TransferWire.hashFinish(hash));
                    if (!"OK2".equals(waitForAck())) throw new IOException("Receiver couldn't verify " + item.name);
                }
                startAck();
                channel.sendText("DONE2");
                if (!"COMPLETE2".equals(waitForAck())) throw new IOException("Receiver did not finish saving files");
                listener.batchComplete(true, batch.size());
            } catch (Exception failure) {
                if (running.get()) { listener.error(failure.getMessage()); close(); }
            } finally { sending.set(false); }
        }, "shorts-transfer-session-sender");
        outbound.start();
        return true;
    }

    private void startAck() {
        synchronized (acknowledgements) {
            ackLatch = new CountDownLatch(1);
            lastAck = null;
        }
    }
    private String waitForAck() throws IOException {
        CountDownLatch latch;
        synchronized (acknowledgements) { latch = ackLatch; }
        try {
            if (!latch.await(90, TimeUnit.SECONDS) || !running.get()) throw new IOException("Transfer timed out or disconnected");
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IOException("Transfer interrupted", e); }
        synchronized (acknowledgements) { return lastAck; }
    }
    private void signalAck(String text) {
        synchronized (acknowledgements) {
            if (ackLatch != null && ackLatch.getCount() > 0) {
                lastAck = text;
                ackLatch.countDown();
            }
        }
    }

    /** Decode a control frame without trying to interpret potentially binary file bytes. */
    private static boolean is(byte[] frame, String marker) {
        return java.util.Arrays.equals(frame, marker.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    private IncomingBatch incoming;
    private final class IncomingBatch {
        final ArrayList<TransferWire.Item> files;
        final long total;
        long done;
        int index;
        File partial;
        File output;
        OutputStream sink;
        MessageDigest hash;
        long remaining;
        IncomingBatch(ArrayList<TransferWire.Item> items, long bytes) { files=items;total=bytes; }
        void nextFile() throws IOException {
            TransferWire.Item item=files.get(index);
            output=safeOutputFile(incomingDirectory,item.name);
            partial=File.createTempFile(".shorts-", ".partial", incomingDirectory);
            try { hash=MessageDigest.getInstance("SHA-256"); }
            catch (NoSuchAlgorithmException ex) { throw new IOException("Verification unavailable", ex); }
            remaining=item.size;
            sink=new FileOutputStream(partial);
        }
        void onFileFrame(byte[] frame) throws IOException {
            if (remaining > 0) {
                int n=TransferWire.readChunk(frame,sink,hash,remaining);
                remaining-=n;done+=n;
                listener.progress(false,done,total,files.get(index).name);
                return;
            }
            if (!TransferWire.verifyHash(frame,hash)) throw new IOException("File integrity check failed");
            sink.close();sink=null;
            if (!partial.renameTo(output)) throw new IOException("Unable to save received file");
            partial=null;
            channel.sendText("OK2");
            index++;
            if (index < files.size()) nextFile();
        }
        void cleanup(){
            if(sink!=null)try{sink.close();}catch(IOException ignored){}
            if(partial!=null)partial.delete();
        }
    }
    private void readLoop() {
        try {
            while (running.get()) {
                byte[] frame=channel.receive();
                // ACK frames can arrive while this phone is simultaneously receiving
                // a large file. Never wait for an ACK by reading from another thread.
                if (is(frame,"PING2")) channel.sendText("PONG2");
                else if (is(frame,"PONG2")) { /* peer is still reachable */ }
                else if (is(frame,"ACCEPT2") || is(frame,"DECLINE2") || is(frame,"BUSY2")
                        || is(frame,"NO_SPACE2") || is(frame,"OK2") || is(frame,"COMPLETE2")) {
                    signalAck(new String(frame,java.nio.charset.StandardCharsets.UTF_8));
                } else if(is(frame,"DISCONNECT2")) {
                    break;
                } else if(is(frame,"OFFER2")) {
                    ArrayList<TransferWire.Item> offered=TransferWire.readManifest(channel.receive());
                    if (incoming != null) channel.sendText("BUSY2");
                    else beginReceive(offered);
                } else if(incoming != null && is(frame,"DONE2")) {
                    if (incoming.index != incoming.files.size()) throw new IOException("Batch finished early");
                    int count=incoming.files.size();
                    incoming.cleanup();incoming=null;
                    channel.sendText("COMPLETE2");
                    listener.batchComplete(false,count);
                } else if(incoming != null && incoming.index < incoming.files.size()) {
                    incoming.onFileFrame(frame);
                } else {
                    throw new IOException("Unexpected transfer frame");
                }
            }
        } catch (Exception ex) {
            if (running.get()) listener.error(ex.getMessage() == null ? "Connection lost" : ex.getMessage());
        } finally {if(incoming!=null){incoming.cleanup();incoming=null;}close();}
    }
    private void beginReceive(ArrayList<TransferWire.Item> files) throws IOException {
        boolean approved=listener.approve(peerName,files);
        if (!running.get()) return;
        if (!approved) {channel.sendText("DECLINE2");return;}
        if (!incomingDirectory.isDirectory() && !incomingDirectory.mkdirs()) throw new IOException("Storage unavailable");
        long bytes=0;for(TransferWire.Item file:files)bytes+=file.size;
        if (incomingDirectory.getUsableSpace()<bytes+(16L<<20)) {
            channel.sendText("NO_SPACE2");return;
        }
        incoming=new IncomingBatch(files,bytes);
        try {incoming.nextFile();}
        catch(IOException ex){incoming.cleanup();incoming=null;throw ex;}
        channel.sendText("ACCEPT2");
    }
    private static File safeOutputFile(File folder, String name) throws IOException {
        String safe = TransferWire.safeFilename(name);
        File candidate = new File(folder, safe);
        int suffix = 1;
        while (candidate.exists()) {
            int dot = safe.lastIndexOf('.');
            String base = dot <= 0 ? safe : safe.substring(0, dot);
            String ext = dot <= 0 ? "" : safe.substring(dot);
            candidate = new File(folder, base + " (" + suffix++ + ")" + ext);
            if (suffix > 10000) throw new IOException("Too many matching filenames");
        }
        return candidate;
    }
    @Override public void close() {
        if (!running.getAndSet(false)) return;
        // Never perform a socket write on the caller's thread: Android main-thread
        // Disconnect and lifecycle callbacks must not wait for a stalled outputLock.
        // Preserve the graceful wire DISCONNECT2 frame expected by existing peers.
        Thread goodbye = new Thread(() -> {
            try { channel.sendText("DISCONNECT2"); }
            catch (IOException ignored) { /* peer may already be gone */ }
            finally { try { socket.close(); } catch (IOException ignored) {} }
        }, "shorts-transfer-close");
        goodbye.setDaemon(true);
        goodbye.start();
        // A blocked writer must not keep an abandoned connection open forever.
        Thread deadline = new Thread(() -> {
            try { goodbye.join(500); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            if (goodbye.isAlive()) try { socket.close(); } catch (IOException ignored) {}
        }, "shorts-transfer-close-deadline");
        deadline.setDaemon(true);
        deadline.start();
        if(heartbeat!=null)heartbeat.interrupt();
        synchronized (acknowledgements) { if (ackLatch != null) ackLatch.countDown(); }
        listener.disconnected();
    }
}
