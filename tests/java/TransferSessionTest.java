import com.shorts.downloader.TransferSession;
import com.shorts.downloader.TransferWire;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Two-way, multi-batch JVM loopback test; NOT a real-device Wi-Fi test. */
public final class TransferSessionTest {
    private static void must(boolean cond,String why){ if(!cond)throw new AssertionError(why); }
    private static final class Reporter implements TransferSession.Listener {
        final AtomicInteger sent=new AtomicInteger(), received=new AtomicInteger(), disconnected=new AtomicInteger();
        final AtomicReference<String> error=new AtomicReference<>();
        public boolean approve(String name,java.util.List<TransferWire.Item> items){return true;}
        public void progress(boolean outbound,long done,long total,String item){}
        public void batchComplete(boolean outbound,int count){
            if(outbound)sent.addAndGet(count);else received.addAndGet(count);
        }
        public void error(String message){error.set(message);}
        public void disconnected(){disconnected.incrementAndGet();}
    }
    private static void waitUntil(java.util.function.BooleanSupplier okay,String fail) throws Exception {
        long end=System.currentTimeMillis()+8000;
        while(System.currentTimeMillis()<end){if(okay.getAsBoolean())return;Thread.sleep(25);}
        throw new AssertionError(fail);
    }
    private static ArrayList<TransferWire.Item> manifest(String name,byte[] bytes)throws Exception{
        ArrayList<TransferWire.Item> list=new ArrayList<>();list.add(new TransferWire.Item(name,bytes.length));return list;
    }
    public static void main(String[] args) throws Exception {
        byte[] key=TransferWire.newSecret();
        File a=Files.createTempDirectory("stxa").toFile();File b=Files.createTempDirectory("stxb").toFile();
        try (ServerSocket server=new ServerSocket(0)) {
            AtomicReference<TransferSession> responder=new AtomicReference<>();
            AtomicReference<Throwable> setupError=new AtomicReference<>();
            Reporter reportA=new Reporter(), reportB=new Reporter();
            Thread serverThread=new Thread(()->{
                try {responder.set(new TransferSession(server.accept(),key,false,"Redmi A5",b,reportB));responder.get().start();}
                catch(Throwable ex){setupError.set(ex);}
            });
            serverThread.start();
            TransferSession initiator=new TransferSession(new Socket("127.0.0.1",server.getLocalPort()),key,true,"Galaxy A13",a,reportA);
            serverThread.join(5000);
            must(setupError.get()==null,"responder handshake: "+setupError.get());
            TransferSession receiver=responder.get();
            must(receiver!=null&&initiator.peerName().equals("Redmi A5"),"device names");
            initiator.start();
            byte[] m1="hello from galaxy".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            must(initiator.sendBatch(manifest("first.txt",m1),i->new ByteArrayInputStream(m1)),"batch 1 start");
            waitUntil(()->reportA.sent.get()==1&&reportB.received.get()==1,"batch 1 incomplete "+reportA.error.get());
            must(Arrays.equals(Files.readAllBytes(new File(b,"first.txt").toPath()),m1),"first file contents");
            byte[] m2=new byte[750000];new java.security.SecureRandom().nextBytes(m2);
            must(receiver.sendBatch(manifest("back.mp4",m2),i->new ByteArrayInputStream(m2)),"reverse batch start");
            waitUntil(()->reportB.sent.get()==1&&reportA.received.get()==1,"reverse incomplete: "+reportB.error.get());
            must(Arrays.equals(Files.readAllBytes(new File(a,"back.mp4").toPath()),m2),"reverse bytes");
            // The original initiator can send again without a new socket or QR pairing.
            must(initiator.sendBatch(manifest("again.txt",m1),i->new ByteArrayInputStream(m1)),"batch 3 start");
            waitUntil(()->reportA.sent.get()==2&&reportB.received.get()==2,"batch 3 incomplete");
            must(initiator.isConnected()&&receiver.isConnected(),"session closed after a batch");
            // Concurrent opposite-direction batches must not deadlock the two readers.
            byte[] simA=new byte[140000],simB=new byte[160000];
            new java.security.SecureRandom().nextBytes(simA);
            new java.security.SecureRandom().nextBytes(simB);
            must(initiator.sendBatch(manifest("sim-a.bin",simA),i->new ByteArrayInputStream(simA)),"sim A start");
            must(receiver.sendBatch(manifest("sim-b.bin",simB),i->new ByteArrayInputStream(simB)),"sim B start");
            waitUntil(()->reportA.sent.get()==3&&reportB.sent.get()==2&&reportA.received.get()==2&&reportB.received.get()==3,
                    "simultaneous batches failed A="+reportA.error.get()+" B="+reportB.error.get());
            must(Arrays.equals(Files.readAllBytes(new File(a,"sim-b.bin").toPath()),simB),"sim B data");
            must(Arrays.equals(Files.readAllBytes(new File(b,"sim-a.bin").toPath()),simA),"sim A data");
            initiator.close();
            waitUntil(()->reportB.disconnected.get()>0,"peer did not observe disconnect");
            receiver.close();
            must(reportA.error.get()==null,"initiator error: "+reportA.error.get());
            must(reportB.error.get()==null,"receiver error: "+reportB.error.get());
        }
        System.out.println("PASS: 2-way persistent session, repeated batches, integrity, disconnect");
    }
}
