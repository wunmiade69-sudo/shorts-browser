import com.shorts.downloader.TransferWire;
import java.io.*;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;

/** Dependency-free JVM protocol regression tests (not a substitute for two-phone testing). */
public final class TransferWireTest {
    private static void must(boolean ok, String why) { if (!ok) throw new AssertionError(why); }
    private static void reject(UnsafeIo action) throws Exception {
        try { action.run(); throw new AssertionError("Rejected input was accepted"); }
        catch (IOException expected) { /* pass */ }
    }
    @FunctionalInterface interface UnsafeIo { void run() throws Exception; }

    public static void main(String[] args) throws Exception {
        byte[] secret=TransferWire.newSecret(); must(secret.length==32,"invalid secret");
        String pairing=TransferWire.ticket("192.168.0.15",42044,secret,"","");
        TransferWire.Ticket parsed=TransferWire.parseTicket(pairing);
        must(parsed.port==42044 && Arrays.equals(secret,parsed.secret),"pairing roundtrip");
        must(TransferWire.isLanIpv4("192.168.1.1"),"LAN address");
        must(!TransferWire.isLanIpv4("8.8.8.8"),"Internet QR blocked");
        must(!TransferWire.isLanIpv4("127.0.0.1"),"localhost QR blocked");
        reject(()->TransferWire.parseTicket("STX1|bad"));
        reject(()->TransferWire.parseTicket(TransferWire.ticket("8.8.8.8",4444,secret,"","")));
        reject(()->TransferWire.parseTicket(TransferWire.ticket("192.168.0.5",4444,secret,"abc","x")));

        ByteArrayOutputStream stream=new ByteArrayOutputStream();
        TransferWire.Channel sender=new TransferWire.Channel(new ByteArrayInputStream(new byte[0]),stream,secret,true);
        sender.sendText("HELLO1"); sender.sendText("World");
        TransferWire.Channel receiver=new TransferWire.Channel(new ByteArrayInputStream(stream.toByteArray()),
                new ByteArrayOutputStream(),secret,false);
        must(receiver.receiveText().equals("HELLO1"),"first frame");
        must(receiver.receiveText().equals("World"),"second frame");
        byte[] tampered=stream.toByteArray(); tampered[tampered.length-1]^=0x20;
        TransferWire.Channel invalid=new TransferWire.Channel(new ByteArrayInputStream(tampered),
                new ByteArrayOutputStream(),secret,false);
        must(invalid.receiveText().equals("HELLO1"),"first authenticated frame");
        reject(invalid::receive);
        byte[] wrongKey=TransferWire.newSecret();
        TransferWire.Channel unknown=new TransferWire.Channel(new ByteArrayInputStream(stream.toByteArray()),
                new ByteArrayOutputStream(),wrongKey,false);
        reject(unknown::receive);
        TransferWire.Channel replay=new TransferWire.Channel(new ByteArrayInputStream(stream.toByteArray()),
                new ByteArrayOutputStream(),secret,true);
        reject(replay::receive); // sender frames cannot be replayed as receiver frames

        ArrayList<TransferWire.Item> manifest=new ArrayList<>();
        manifest.add(new TransferWire.Item("movie.mp4",210));
        manifest.add(new TransferWire.Item("notes.txt",12));
        ArrayList<TransferWire.Item> output=TransferWire.readManifest(TransferWire.manifest(manifest));
        must(output.size()==2 && output.get(0).size==210,"manifest roundtrip");
        must(TransferWire.safeFilename("../../secret\\name.txt").indexOf('/')<0,"path cleaned");
        reject(()->new TransferWire.Item("../bad",-1));
        reject(()->TransferWire.readManifest(new byte[]{1,2}));
        MessageDigest actual=MessageDigest.getInstance("SHA-256");
        byte[] data="encrypted file chunks".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] frame=TransferWire.chunk(data,data.length);
        ByteArrayOutputStream saved=new ByteArrayOutputStream();
        must(TransferWire.readChunk(frame,saved,actual,data.length)==data.length,"chunk read");
        must(Arrays.equals(data,saved.toByteArray()),"chunk roundtrip");
        byte[] digest=MessageDigest.getInstance("SHA-256").digest(data);
        byte[] finish=new byte[33];finish[0]='H';System.arraycopy(digest,0,finish,1,32);
        must(TransferWire.verifyHash(finish,actual),"SHA-256 integrity");
        MessageDigest wrong=MessageDigest.getInstance("SHA-256");wrong.update(data);
        finish[10]^=1;must(!TransferWire.verifyHash(finish,wrong),"detect corrupted hash");
        reject(()->TransferWire.readChunk(new byte[]{'D',0,0,0,99},new ByteArrayOutputStream(),
                MessageDigest.getInstance("SHA-256"),9));
        System.out.println("PASS: TransferWire pairing, authenticated frames, manifest, chunks, and integrity");
    }
}
