package com.shorts.downloader;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Real encrypted TCP loopback test, no Android SDK/Node needed. */
public final class TransferLoopbackTest {
    private static final class Audit implements TransferSession.Listener {
        final CountDownLatch received = new CountDownLatch(1);
        final CountDownLatch sent = new CountDownLatch(1);
        final AtomicReference<String> lastError = new AtomicReference<>();
        @Override public boolean approve(String peer, List<TransferWire.Item> files) {return true;}
        @Override public void progress(boolean outgoing,long done,long total,String name) {}
        @Override public void batchComplete(boolean outgoing,int count) {(outgoing?sent:received).countDown();}
        @Override public void error(String issue) {lastError.set(issue);}
        @Override public void disconnected() {}
    }
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("shorts-transfer-proof");
        byte[] payload = new byte[175_541];
        new Random(20261021L).nextBytes(payload);
        final byte[] key = TransferWire.newSecret();
        Audit a = new Audit(), b = new Audit();
        AtomicReference<TransferSession> incoming = new AtomicReference<>();
        AtomicReference<Exception> receiverFailure = new AtomicReference<>();
        try (ServerSocket server = new ServerSocket(0)) {
            Thread accept = new Thread(() -> {
                try {
                    Socket s = server.accept();
                    TransferSession session = new TransferSession(s,key,false,"TECNO Pop 2F",dir.resolve("receiver").toFile(),b);
                    incoming.set(session);
                    session.start();
                } catch(Exception x) {receiverFailure.set(x);}
            },"test-accept");
            accept.start();
            Socket dial = new Socket("127.0.0.1",server.getLocalPort());
            TransferSession outgoing = new TransferSession(dial,key,true,"Shorts Test",dir.resolve("sender").toFile(),a);
            outgoing.start();
            accept.join(5000);
            if(receiverFailure.get()!=null) throw receiverFailure.get();
            if(incoming.get()==null)throw new AssertionError("No receiver session");
            ArrayList<TransferWire.Item> batch = new ArrayList<>();
            batch.add(new TransferWire.Item("payload.bin",payload.length));
            if(!outgoing.sendBatch(batch,i->new ByteArrayInputStream(payload))) throw new AssertionError("Send rejected");
            if(!a.sent.await(15,TimeUnit.SECONDS) || !b.received.await(15,TimeUnit.SECONDS))
                throw new AssertionError("Incomplete transfer. sender="+a.lastError.get()+", receiver="+b.lastError.get());
            byte[] actual = Files.readAllBytes(dir.resolve("receiver").resolve("payload.bin"));
            if(!Arrays.equals(payload,actual))throw new AssertionError("Payload corrupted");
            // Reverse direction without re-pairing, as supported by both dashboards.
            byte[] reply = "Two-way test on the same socket".getBytes(StandardCharsets.UTF_8);
            ArrayList<TransferWire.Item> reverse = new ArrayList<>();
            reverse.add(new TransferWire.Item("return.txt",reply.length));
            if (!incoming.get().sendBatch(reverse,i->new ByteArrayInputStream(reply)))
                throw new AssertionError("Reverse Send rejected");
            if (!b.sent.await(15,TimeUnit.SECONDS) || !a.received.await(15,TimeUnit.SECONDS))
                throw new AssertionError("Reverse send did not complete");
            if (!Arrays.equals(reply,Files.readAllBytes(dir.resolve("sender/return.txt"))))
                throw new AssertionError("Reverse payload corrupted");
            outgoing.close(); incoming.get().close();
            System.out.println("PASS: encrypted send + receive, two-way same socket, approval, SHA256 and saved output");
        }
    }
}
