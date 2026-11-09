package com.shorts.downloader;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shorts Browser local Wi-Fi transfer.
 * Both devices need the app installed and must share a Wi-Fi network, or the sender
 * must connect to the receiver phone's personal hotspot. The receiver must explicitly
 * start listening and approve every incoming batch. File bytes are streamed in bounded
 * buffers; they are never loaded into memory as a whole. Android's share sheet remains
 * available as a fallback for devices that do not share a local network.
 */
public final class SystemShareActivity extends EdgeToEdgeActivity {
    private static final int PICK_WIFI_FILES = 9201;
    private static final int PICK_SYSTEM_FILES = 9202;
    private static final int STORAGE_PERMISSION = 9203;
    private static final int MAGIC = 0x53425432; // SBT2
    private static final int DEFAULT_PORT = 47823;
    private static final int MAX_FILES = 30;
    private static final long MAX_FILE_BYTES = 8L * 1024L * 1024L * 1024L;
    private static final long MAX_BATCH_BYTES = 8L * 1024L * 1024L * 1024L;
    private static final int BUFFER_SIZE = 32 * 1024;
    private static final int BG = 0xff0e1621, PANEL = 0xff1c2937, GOLD = 0xffedc87c,
            TEXT = 0xfff5f7fa, SUBTLE = 0xffb7c4d2, BORDER = 0xff39495b, MINT = 0xff7dd7b9;
    private static final String TAG = "ShortsWifiTransfer";

    private final SecureRandom random = new SecureRandom();
    private volatile boolean receiving;
    private volatile ServerSocket receiverServer;
    private volatile Socket activeSocket;
    private volatile Thread receiverThread;
    private volatile CountDownLatch pendingApproval;
    private volatile TextView statusText;
    private LinearLayout content;
    private int boundPort = DEFAULT_PORT;
    private String receiverCode = "";

    private static final class SelectedFile {
        final Uri uri;
        final String name;
        final long size;
        final String mime;
        SelectedFile(Uri uri, String name, long size, String mime) {
            this.uri = uri; this.name = name; this.size = size; this.mime = mime;
        }
    }

    private static final class RemoteFile {
        final String name;
        final long size;
        final String mime;
        RemoteFile(String name, long size, String mime) { this.name = name; this.size = size; this.mime = mime; }
    }

    private final class Destination {
        final Uri mediaUri;
        final File file;
        final OutputStream stream;
        boolean closed;
        Destination(Uri mediaUri, File file, OutputStream stream) {
            this.mediaUri = mediaUri; this.file = file; this.stream = stream;
        }
        void finish() throws IOException {
            if (!closed) { stream.flush(); stream.close(); closed = true; }
            if (mediaUri != null && Build.VERSION.SDK_INT >= 29) {
                ContentValues done = new ContentValues();
                done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                getContentResolver().update(mediaUri, done, null, null);
            }
        }
        void discard() {
            try { if (!closed) stream.close(); } catch (Exception ignored) { }
            closed = true;
            try {
                if (mediaUri != null) getContentResolver().delete(mediaUri, null, null);
                if (file != null) file.delete();
            } catch (Exception ignored) { }
        }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        showHome();
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private GradientDrawable panel(int color, int radius) {
        GradientDrawable shape = new GradientDrawable(); shape.setColor(color);
        shape.setCornerRadius(dp(radius)); shape.setStroke(dp(1), BORDER); return shape;
    }
    private TextView text(String words, int size, int color, boolean bold) {
        TextView view = new TextView(this); view.setText(words); view.setTextColor(color); view.setTextSize(size);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setLineSpacing(dp(3), 1.08f); return view;
    }
    private void item(LinearLayout parent, String words, int size, int color, boolean bold, int top) {
        TextView label = text(words, size, color, bold);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(top); parent.addView(label, params);
    }
    private Button button(LinearLayout parent, String title, boolean primary, View.OnClickListener click) {
        Button control = new Button(this); control.setAllCaps(false); control.setText(title); control.setTextSize(15);
        control.setTextColor(primary ? BG : TEXT); control.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        control.setBackground(panel(primary ? GOLD : 0xff2b3b4c, 13)); control.setOnClickListener(click);
        control.setMinHeight(dp(52));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(54));
        params.topMargin = dp(12); parent.addView(control, params); return control;
    }
    private LinearLayout card() {
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(panel(PANEL, 19)); box.setPadding(dp(18), dp(17), dp(18), dp(19));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(14); content.addView(box, params); return box;
    }
    private void frame(String title, String subtitle) {
        LinearLayout root = new LinearLayout(this); root.setBackgroundColor(BG); root.setOrientation(LinearLayout.VERTICAL);
        setContentView(root);
        LinearLayout head = new LinearLayout(this); head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(12), dp(6), dp(15), dp(6));
        Button back = new Button(this); back.setText("‹"); back.setTextColor(TEXT); back.setTextSize(29);
        back.setContentDescription("Back to browser"); back.setAllCaps(false); back.setBackgroundColor(Color.TRANSPARENT);
        head.addView(back, new LinearLayout.LayoutParams(dp(52), dp(55))); back.setOnClickListener(v -> finish());
        LinearLayout caption = new LinearLayout(this); caption.setOrientation(LinearLayout.VERTICAL);
        item(caption, title, 20, TEXT, true, 0); item(caption, subtitle, 12, SUBTLE, false, 2);
        head.addView(caption, new LinearLayout.LayoutParams(0, -2, 1f));
        Button help = new Button(this); help.setText("?"); help.setTextSize(20); help.setTextColor(GOLD);
        help.setAllCaps(false); help.setContentDescription("Send and Receive help"); help.setBackgroundColor(Color.TRANSPARENT);
        head.addView(help, new LinearLayout.LayoutParams(dp(42), dp(52)));
        help.setOnClickListener(v -> showTransferHelp());
        root.addView(head);
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        content = new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(15), dp(16), dp(28)); scroll.addView(content);
        statusText = null;
    }
    private TextView statusLabel(String initial) {
        TextView label = text(initial, 13, MINT, true); label.setBackground(panel(0xff142a28, 12));
        label.setPadding(dp(13), dp(12), dp(13), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.topMargin = dp(12);
        content.addView(label, lp); statusText = label; return label;
    }
    private void setStatus(String message) {
        runOnUiThread(() -> { if (!isFinishing() && statusText != null) statusText.setText(message); });
    }
    private void showHome() {
        frame("Send & Receive", "Share with another phone");
        LinearLayout send = card();
        item(send, "Send files", 21, TEXT, true, 0);
        item(send, "Photos, videos or documents", 13, SUBTLE, false, 5);
        button(send, "Choose files", true, v -> chooseFiles(true));
        LinearLayout receive = card();
        item(receive, "Receive files", 21, TEXT, true, 0);
        item(receive, "Let another phone send files to you.", 13, SUBTLE, false, 5);
        button(receive, "Start receiving", true, v -> showReceiveSetup());
        LinearLayout fallback = card();
        item(fallback, "Other options", 17, TEXT, true, 0);
        item(fallback, "Share with apps already on your phone.", 13, SUBTLE, false, 5);
        button(fallback, "Open Android sharing", false, v -> chooseFiles(false));
        item(content, "For Wi-Fi sharing, connect both phones to the same Wi-Fi or use a hotspot. No mobile data is needed.", 12, SUBTLE, false, 0);
    }

    private void showTransferHelp() {
        new AlertDialog.Builder(this)
                .setTitle("Send & Receive help")
                .setMessage("SEND\nChoose the files you want to share. Enter the receiving phone's address, port and short code when asked.\n\nRECEIVE\nTap Start receiving and share the details shown on this phone with the sender. Keep this screen open. Check the file names before accepting.\n\nCONNECT THE PHONES\nBoth phones must use the same Wi-Fi, or the sender must connect to the receiving phone's hotspot. Mobile data is not needed.\n\nKEEP YOUR FILES SAFE\nThis direct Wi-Fi option does not protect file contents from others on the same network; files are not encrypted in transit. That means someone on the same network might be able to see files as they move between phones. Use your own trusted Wi-Fi or hotspot, and accept files only from people you know. You can use Android sharing as another option.\n\nIF IT DOESN'T CONNECT\nCheck the address, port and code, and make sure both phones are still connected to the same network.")
                .setPositiveButton("Got it", null).show();
    }

    private void showReceiveSetup() {
        frame("Receive over Wi-Fi", "Use a shared Wi-Fi network or hotspot");
        LinearLayout setup = card();
        item(setup, "1. Connect both phones", 18, TEXT, true, 0);
        item(setup, "Connect both phones to the same Wi-Fi, or turn on this phone's hotspot and connect the other phone.", 14, SUBTLE, false, 8);
        button(setup, "Open Wi-Fi settings", false, v -> openWifiSettings());
        button(setup, "Start receiving", true, v -> startReceiverWithPermission());
        item(content, "You choose which files to accept. Keep this screen open while receiving.", 12, SUBTLE, false, 2);
    }
    private void openWifiSettings() {
        try { startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)); }
        catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS)); }
            catch (Exception ignored) { Toast.makeText(this, "Open Wi-Fi or Hotspot in Android Settings", Toast.LENGTH_LONG).show(); }
        }
    }
    private void startReceiverWithPermission() {
        if (Build.VERSION.SDK_INT <= 28 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, STORAGE_PERMISSION); return;
        }
        startReceiver();
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == STORAGE_PERMISSION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) startReceiver();
            else new AlertDialog.Builder(this).setTitle("Storage permission needed")
                    .setMessage("On older Android versions, Shorts Browser needs permission to save received files in Downloads.")
                    .setPositiveButton("OK", null).show();
        }
    }

    private void startReceiver() {
        if (receiving) return;
        receiving = true; receiverCode = String.format(Locale.US, "%06d", random.nextInt(900000) + 100000);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        showReceiverStarting();
        receiverThread = new Thread(() -> {
            ServerSocket server = null;
            try {
                server = new ServerSocket(); server.setReuseAddress(true);
                try { server.bind(new InetSocketAddress(InetAddress.getByName("0.0.0.0"), DEFAULT_PORT), 3); }
                catch (IOException busy) {
                    try { server.close(); } catch (IOException ignored) { }
                    server = new ServerSocket(); server.setReuseAddress(true);
                    server.bind(new InetSocketAddress(InetAddress.getByName("0.0.0.0"), 0), 3);
                }
                server.setSoTimeout(1000); receiverServer = server; boundPort = server.getLocalPort();
                final int port = boundPort; final String code = receiverCode;
                final List<String> addresses = localAddresses();
                runOnUiThread(() -> { if (!isFinishing() && receiving) showReceiverActive(port, code, addresses); });
                while (receiving && !server.isClosed()) {
                    Socket client = null;
                    try { client = server.accept(); }
                    catch (SocketTimeoutException timeout) { continue; }
                    activeSocket = client;
                    try {
                        client.setSoTimeout(120000); client.setKeepAlive(true);
                        boolean complete = processIncoming(client, code);
                        if (complete) {
                            receiving = false;
                            try { server.close(); } catch (IOException ignored) { }
                            receiverServer = null;
                            runOnUiThread(() -> { getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); showReceiverComplete(); });
                            break;
                        }
                    } catch (Exception ex) {
                        Log.w(TAG, "Transfer attempt did not complete", ex);
                        setStatus("A transfer did not finish. Check the address and code, then try again.");
                        try { if (!client.isClosed()) client.close(); } catch (Exception ignored) { }
                    } finally {
                        activeSocket = null;
                        if (client != null) try { client.close(); } catch (IOException ignored) { }
                    }
                }
            } catch (Exception ex) {
                if (receiving) {
                    Log.e(TAG, "Unable to start Wi-Fi receiver", ex); receiving = false;
                    runOnUiThread(() -> { if (!isFinishing()) { getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); showReceiverStartError(ex.getMessage()); } });
                }
            } finally {
                if (server != null) try { server.close(); } catch (IOException ignored) { }
                if (receiverServer == server) receiverServer = null;
            }
        }, "shorts-wifi-receiver");
        receiverThread.start();
    }
    private void showReceiverStarting() {
        frame("Starting receiver", "Getting this phone ready");
        item(content, "Getting ready to receive files…", 17, TEXT, true, 10);
        statusLabel("Please keep this screen open.");
    }
    private void showReceiverActive(int port, String code, List<String> addresses) {
        frame("Ready to receive", "Give these details to the sender");
        LinearLayout details = card();
        item(details, "Wi-Fi address", 14, SUBTLE, true, 0);
        String ipText = addresses.isEmpty() ? "No Wi-Fi address found" : join(addresses, "\n");
        item(details, ipText, 22, TEXT, true, 4);
        item(details, "Port", 13, SUBTLE, true, 12); item(details, String.valueOf(port), 19, TEXT, true, 2);
        item(details, "Transfer code", 13, SUBTLE, true, 12); item(details, code, 30, GOLD, true, 2);
        button(details, "Copy connection details", false, v -> copyConnectionDetails(ipText, port, code));
        button(details, "Stop receiving", false, v -> { stopReceiver(); showHome(); });
        statusLabel("Waiting for a sender. You will approve every file before it is saved.");
        item(content, "Can't connect? Check that both phones are on the same Wi-Fi or hotspot.", 12, SUBTLE, false, 6);
    }
    private void showReceiverComplete() {
        frame("Transfer complete", "Files saved to Downloads");
        LinearLayout result = card();
        item(result, "Your files have been received", 21, TEXT, true, 0);
        item(result, "Open Downloads and look for the Shorts Browser folder.", 14, SUBTLE, false, 8);
        button(result, "Open Downloads", true, v -> openDownloads());
        button(result, "Receive more files", false, v -> showReceiveSetup());
        button(result, "Back to Send & Receive", false, v -> showHome());
    }
    private void showReceiverStartError(String message) {
        frame("Could not start receiver", "Check Wi-Fi and try again");
        item(content, "Shorts Browser could not start receiving. Turn on Wi-Fi or hotspot and try again. Stop any other transfer on this phone first.", 14, SUBTLE, false, 8);
        if (message != null && !message.trim().isEmpty()) item(content, message, 12, SUBTLE, false, 8);
        button(content, "Try again", true, v -> startReceiverWithPermission());
        button(content, "Back", false, v -> showHome());
    }
    private void copyConnectionDetails(String addresses, int port, String code) {
        String details = "Shorts Browser Wi-Fi transfer\nAddress: " + addresses.replace('\n', ',') + "\nPort: " + port + "\nCode: " + code;
        try {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText("Shorts Browser transfer", details));
            Toast.makeText(this, "Connection details copied", Toast.LENGTH_SHORT).show();
        } catch (Exception e) { Toast.makeText(this, "Copy the address, port and code shown above", Toast.LENGTH_LONG).show(); }
    }

    private boolean processIncoming(Socket client, String expectedCode) throws Exception {
        DataInputStream in = new DataInputStream(new BufferedInputStream(client.getInputStream(), BUFFER_SIZE));
        DataOutputStream out = new DataOutputStream(new BufferedOutputStream(client.getOutputStream(), BUFFER_SIZE));
        int magic = in.readInt();
        if (magic != MAGIC) { try { out.writeUTF("BAD_REQUEST"); out.flush(); } catch (Exception ignored) { } return false; }
        String submittedCode = in.readUTF();
        if (!expectedCode.equals(submittedCode)) { out.writeUTF("BAD_CODE"); out.flush(); return false; }
        out.writeUTF("CODE_OK"); out.flush();
        int count = in.readInt();
        if (count < 1 || count > MAX_FILES) { out.writeUTF("REJECT"); out.flush(); return false; }
        ArrayList<RemoteFile> files = new ArrayList<>(); long total = 0;
        for (int i = 0; i < count; i++) {
            String name = safeName(in.readUTF()); long size = in.readLong(); String mime = in.readUTF();
            if (name.isEmpty() || size < 0 || size > MAX_FILE_BYTES || total > MAX_BATCH_BYTES - size) {
                out.writeUTF("REJECT"); out.flush(); return false;
            }
            total += size; files.add(new RemoteFile(name, size, cleanMime(mime)));
        }
        if (!awaitUserApproval(client.getInetAddress().getHostAddress(), files, total)) {
            out.writeUTF("DECLINE"); out.flush(); setStatus("Incoming transfer declined. Still waiting for another sender."); return false;
        }
        out.writeUTF("ACCEPT"); out.flush();
        int saved = 0;
        for (int index = 0; index < files.size(); index++) {
            final int fileNumber = index + 1;
            final int fileCount = files.size();
            RemoteFile meta = files.get(index);
            setStatus("Receiving " + fileNumber + " of " + fileCount + ": " + meta.name);
            Destination target = null;
            try {
                target = createDestination(meta.name, meta.mime);
                copyExactly(in, target.stream, meta.size, (copied) -> setStatus(
                        "Receiving " + fileNumber + " of " + fileCount + " · " + percent(copied, meta.size) + " · " + meta.name));
                target.finish(); saved++;
            } catch (Exception ex) {
                if (target != null) target.discard();
                throw ex;
            }
        }
        out.writeUTF("DONE"); out.writeInt(saved); out.flush();
        setStatus("Received " + saved + " file(s). Saved in Downloads/Shorts Browser.");
        return true;
    }
    private boolean awaitUserApproval(String peer, List<RemoteFile> files, long bytes) throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1); AtomicBoolean approved = new AtomicBoolean(false);
        pendingApproval = latch;
        StringBuilder message = new StringBuilder("From ").append(peer).append("\n\n");
        for (int i = 0; i < files.size(); i++) {
            RemoteFile file = files.get(i);
            message.append(i + 1).append(". ").append(file.name).append("  ·  ").append(formatBytes(file.size)).append('\n');
            if (i >= 9 && files.size() > 10) { message.append("… and ").append(files.size() - 10).append(" more\n"); break; }
        }
        message.append("\nTotal: ").append(formatBytes(bytes)).append("\n\nSave these files to Downloads?");
        runOnUiThread(() -> {
            if (isFinishing() || !receiving) { latch.countDown(); return; }
            AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Incoming files")
                    .setMessage(message.toString())
                    .setPositiveButton("Accept", (d, which) -> { approved.set(true); latch.countDown(); })
                    .setNegativeButton("Decline", (d, which) -> { approved.set(false); latch.countDown(); })
                    .setOnCancelListener(d -> { approved.set(false); latch.countDown(); }).create();
            dialog.setOnDismissListener(d -> { if (latch.getCount() > 0) latch.countDown(); });
            dialog.show();
        });
        boolean completed = latch.await(90, TimeUnit.SECONDS);
        if (pendingApproval == latch) pendingApproval = null;
        return completed && approved.get() && receiving;
    }

    private interface CopyProgress { void update(long copied); }
    private void copyExactly(InputStream input, OutputStream output, long expected, CopyProgress progress) throws IOException {
        byte[] buffer = new byte[BUFFER_SIZE]; long remaining = expected, copied = 0, lastReported = 0;
        while (remaining > 0) {
            int wanted = (int) Math.min(buffer.length, remaining);
            int read = input.read(buffer, 0, wanted);
            if (read < 0) throw new IOException("Connection ended before the whole file arrived");
            if (read == 0) continue;
            output.write(buffer, 0, read); remaining -= read; copied += read;
            // Throttle UI updates on low-memory phones; never enqueue one update per 32 KB block.
            if (copied == expected || copied - lastReported >= 1024L * 1024L) {
                progress.update(copied); lastReported = copied;
            }
        }
        output.flush();
    }
    private Destination createDestination(String incomingName, String mime) throws IOException {
        String name = uniqueName(safeName(incomingName));
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Shorts Browser");
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new IOException("Could not create a file in Downloads");
            try {
                OutputStream stream = getContentResolver().openOutputStream(uri, "w");
                if (stream == null) throw new IOException("Could not open the received file");
                return new Destination(uri, null, new BufferedOutputStream(stream, BUFFER_SIZE));
            } catch (Exception ex) {
                try { getContentResolver().delete(uri, null, null); } catch (Exception ignored) { }
                if (ex instanceof IOException) throw (IOException) ex;
                throw new IOException("Could not open the received file", ex);
            }
        }
        File folder = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Shorts Browser");
        if (!folder.exists() && !folder.mkdirs()) throw new IOException("Could not create the Shorts Browser folder in Downloads");
        File file = new File(folder, name);
        if (file.exists()) file = new File(folder, addSuffix(name, System.currentTimeMillis()));
        return new Destination(null, file, new BufferedOutputStream(new FileOutputStream(file), BUFFER_SIZE));
    }
    private String uniqueName(String candidate) {
        if (Build.VERSION.SDK_INT >= 29) {
            String relative = Environment.DIRECTORY_DOWNLOADS + "/Shorts Browser/";
            for (int i = 0; i < 99; i++) {
                String name = i == 0 ? candidate : addSuffix(candidate, i);
                Cursor cursor = null;
                try {
                    cursor = getContentResolver().query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                            new String[]{MediaStore.MediaColumns._ID},
                            MediaStore.MediaColumns.DISPLAY_NAME + "=? AND " + MediaStore.MediaColumns.RELATIVE_PATH + "=?",
                            new String[]{name, relative}, null);
                    if (cursor == null || !cursor.moveToFirst()) return name;
                } catch (Exception ignored) { return i == 0 ? candidate : addSuffix(candidate, i); }
                finally { if (cursor != null) cursor.close(); }
            }
            return addSuffix(candidate, System.currentTimeMillis());
        }
        File folder = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Shorts Browser");
        for (int i = 0; i < 99; i++) {
            String name = i == 0 ? candidate : addSuffix(candidate, i);
            if (!new File(folder, name).exists()) return name;
        }
        return addSuffix(candidate, System.currentTimeMillis());
    }
    private static String addSuffix(String name, long suffix) {
        int dot = name.lastIndexOf('.');
        if (dot > 0 && dot < name.length() - 1) return name.substring(0, dot) + " (" + suffix + ")" + name.substring(dot);
        return name + " (" + suffix + ")";
    }
    private static String safeName(String value) {
        if (value == null) return "received-file.bin";
        String name = value.replace('\\', '_').replace('/', '_').replace('\u0000', '_').trim();
        StringBuilder clean = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c < 32 || c == 127) continue;
            clean.append(c);
        }
        name = clean.toString().trim();
        if (name.isEmpty() || name.equals(".") || name.equals("..")) name = "received-file.bin";
        if (name.length() > 180) name = name.substring(0, 180);
        return name;
    }
    private static String cleanMime(String value) {
        if (value == null || value.length() > 120 || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0) return "application/octet-stream";
        return value.trim().isEmpty() ? "application/octet-stream" : value.trim();
    }
    private static String percent(long value, long max) { return max <= 0 ? "100%" : Math.min(100, (int) ((value * 100d) / max)) + "%"; }
    private static String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024L * 1024L) return String.format(Locale.US, "%.1f KB", bytes / 1024d);
        if (bytes < 1024L * 1024L * 1024L) return String.format(Locale.US, "%.1f MB", bytes / (1024d * 1024d));
        return String.format(Locale.US, "%.2f GB", bytes / (1024d * 1024d * 1024d));
    }

    private void chooseFiles(boolean wifi) {
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT); picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("*/*"); picker.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(picker, wifi ? PICK_WIFI_FILES : PICK_SYSTEM_FILES); }
        catch (ActivityNotFoundException ex) {
            Log.w(TAG, "File picker unavailable", ex);
            Toast.makeText(this, "Open the Files app to select documents", Toast.LENGTH_LONG).show();
        }
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if ((request != PICK_WIFI_FILES && request != PICK_SYSTEM_FILES) || result != RESULT_OK || data == null) return;
        LinkedHashSet<Uri> chosen = new LinkedHashSet<>();
        if (data.getData() != null) chosen.add(data.getData());
        ClipData clip = data.getClipData();
        if (clip != null) for (int i = 0; i < clip.getItemCount(); i++) {
            Uri uri = clip.getItemAt(i).getUri(); if (uri != null) chosen.add(uri);
        }
        if (chosen.isEmpty()) { Toast.makeText(this, "No files selected", Toast.LENGTH_SHORT).show(); return; }
        if (chosen.size() > MAX_FILES) {
            new AlertDialog.Builder(this).setMessage("Choose no more than " + MAX_FILES + " files at once.").setPositiveButton("OK", null).show(); return;
        }
        ArrayList<Uri> uris = new ArrayList<>();
        for (Uri uri : chosen) if ("content".equals(uri.getScheme())) uris.add(uri);
        if (uris.size() != chosen.size()) { Toast.makeText(this, "Select files from Android Files", Toast.LENGTH_LONG).show(); return; }
        int grants = data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION;
        if ((data.getFlags() & Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) != 0 && grants != 0) {
            for (Uri uri : uris) try { getContentResolver().takePersistableUriPermission(uri, grants); } catch (Exception ignored) { }
        }
        if (request == PICK_WIFI_FILES) showConnectionDialog(uris); else launchAndroidShare(uris);
    }
    private void showConnectionDialog(ArrayList<Uri> uris) {
        frame("Send over Wi-Fi", "Enter the receiving phone's details");
        LinearLayout help = card();
        item(help, "On the receiving phone", 18, TEXT, true, 0);
        item(help, "On the other phone, open Receive and tap Copy connection details.", 14, SUBTLE, false, 8);
        item(content, "Receiver IP address", 13, SUBTLE, true, 6);
        EditText address = input("For example, 192.168.43.1", android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        content.addView(address, fullWidth());
        item(content, "Port", 13, SUBTLE, true, 10);
        EditText port = input(String.valueOf(DEFAULT_PORT), android.text.InputType.TYPE_CLASS_NUMBER); content.addView(port, fullWidth());
        item(content, "Six-digit transfer code", 13, SUBTLE, true, 10);
        EditText code = input("Enter the code from the receiver", android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        content.addView(code, fullWidth());
        button(content, "Paste receiver details", false, v -> pasteConnectionDetails(address, port, code));
        item(content, "The other phone will show the files before saving them. Keep both phones connected.", 12, SUBTLE, false, 8);
        button(content, "Send selected files", true, v -> {
            String host = address.getText().toString().trim(); String codeValue = code.getText().toString().trim();
            int portValue;
            try { portValue = Integer.parseInt(port.getText().toString().trim()); }
            catch (Exception ex) { portValue = -1; }
            if (host.isEmpty() || host.contains(" ") || host.length() > 100) { address.setError("Enter the receiver's Wi-Fi address"); return; }
            if (portValue < 1 || portValue > 65535) { port.setError("Port must be between 1 and 65535"); return; }
            if (!codeValue.matches("[0-9]{6}")) { code.setError("Enter the six-digit code"); return; }
            startWifiSend(new ArrayList<>(uris), host, portValue, codeValue);
        });
        button(content, "Cancel", false, v -> showHome());
    }

    private void pasteConnectionDetails(EditText address, EditText port, EditText code) {
        try {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            ClipData clip = clipboard == null ? null : clipboard.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) {
                Toast.makeText(this, "Copy the receiver's connection details first", Toast.LENGTH_LONG).show();
                return;
            }
            CharSequence sequence = clip.getItemAt(0).coerceToText(this);
            String raw = sequence == null ? "" : sequence.toString();
            Matcher ip = Pattern.compile("(?<![0-9])([0-9]{1,3}(?:\\.[0-9]{1,3}){3})(?![0-9])").matcher(raw);
            Matcher portMatch = Pattern.compile("(?i)port\\s*:\\s*([0-9]{1,5})").matcher(raw);
            Matcher codeMatch = Pattern.compile("(?i)code\\s*:\\s*([0-9]{6})").matcher(raw);
            boolean found = false;
            if (ip.find()) { address.setText(ip.group(1)); found = true; }
            if (portMatch.find()) { port.setText(portMatch.group(1)); found = true; }
            if (codeMatch.find()) { code.setText(codeMatch.group(1)); found = true; }
            if (found) Toast.makeText(this, "Connection details pasted", Toast.LENGTH_SHORT).show();
            else Toast.makeText(this, "Copied text did not contain an address, port and code. Copy details from the receiver screen.", Toast.LENGTH_LONG).show();
        } catch (Exception ex) {
            Toast.makeText(this, "Couldn't read connection details from the clipboard", Toast.LENGTH_LONG).show();
        }
    }

    private EditText input(String hint, int inputType) {
        EditText field = new EditText(this); field.setSingleLine(true); field.setTextSize(15); field.setTextColor(TEXT);
        field.setHintTextColor(SUBTLE); field.setHint(hint); field.setInputType(inputType);
        field.setPadding(dp(13), dp(9), dp(13), dp(9)); field.setBackground(panel(0xff162332, 12));
        return field;
    }
    private LinearLayout.LayoutParams fullWidth() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(52)); p.topMargin = dp(5); return p;
    }
    private void launchAndroidShare(ArrayList<Uri> uris) {
        try {
            Intent send = new Intent(uris.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE);
            send.setType("*/*");
            if (uris.size() == 1) send.putExtra(Intent.EXTRA_STREAM, uris.get(0));
            else send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            ClipData grant = ClipData.newUri(getContentResolver(), "Selected files", uris.get(0));
            for (int i = 1; i < uris.size(); i++) grant.addItem(new ClipData.Item(uris.get(i)));
            send.setClipData(grant); send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(send, "Share files with"));
        } catch (Exception ex) {
            Log.e(TAG, "Unable to launch Android sharing", ex);
            new AlertDialog.Builder(this).setTitle("Sharing unavailable")
                    .setMessage("Check that a compatible sharing app or Bluetooth is enabled on this phone.")
                    .setPositiveButton("OK", null).show();
        }
    }
    private void startWifiSend(ArrayList<Uri> uris, String host, int port, String code) {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        frame("Sending files", "Waiting for the receiving phone to approve");
        item(content, "Keep both phones connected to the same Wi-Fi network until the transfer finishes.", 14, SUBTLE, false, 8);
        statusLabel("Connecting to " + host + ":" + port + "…");
        Thread sender = new Thread(() -> {
            Socket client = new Socket(); activeSocket = client;
            try {
                ArrayList<SelectedFile> files = prepareFiles(uris);
                long total = 0;
                for (SelectedFile file : files) {
                    if (file.size < 0 || file.size > MAX_FILE_BYTES || total > MAX_BATCH_BYTES - file.size)
                        throw new IOException("One of the selected files is too large or its size cannot be read.");
                    total += file.size;
                }
                client.connect(new InetSocketAddress(host, port), 12000); client.setSoTimeout(130000); client.setKeepAlive(true);
                DataOutputStream out = new DataOutputStream(new BufferedOutputStream(client.getOutputStream(), BUFFER_SIZE));
                DataInputStream in = new DataInputStream(new BufferedInputStream(client.getInputStream(), BUFFER_SIZE));
                out.writeInt(MAGIC); out.writeUTF(code); out.flush();
                String handshake = in.readUTF();
                if (!"CODE_OK".equals(handshake)) throw new IOException("The address or transfer code was not accepted. Check the receiver screen.");
                out.writeInt(files.size());
                for (SelectedFile file : files) { out.writeUTF(file.name); out.writeLong(file.size); out.writeUTF(file.mime); }
                out.flush();
                String approval = in.readUTF();
                if (!"ACCEPT".equals(approval)) throw new IOException("The receiver declined the transfer or could not accept these files.");
                long sent = 0;
                for (int i = 0; i < files.size(); i++) {
                    SelectedFile file = files.get(i); final int fileNo = i + 1;
                    setStatus("Sending " + fileNo + " of " + files.size() + ": " + file.name);
                    try (InputStream stream = getContentResolver().openInputStream(file.uri)) {
                        if (stream == null) throw new IOException("Could not open " + file.name);
                        final long already = sent;
                        copyExactly(stream, out, file.size, copied -> setStatus(
                                "Sending " + fileNo + " of " + files.size() + " · " + percent(copied, file.size) + " · " + file.name));
                        sent = already + file.size;
                    }
                    out.flush();
                }
                String result = in.readUTF();
                if (!"DONE".equals(result)) throw new IOException("The receiver did not confirm that all files were saved.");
                int received = in.readInt();
                final long totalBytes = total;
                runOnUiThread(() -> { getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); showSenderComplete(received, totalBytes); });
            } catch (Exception ex) {
                Log.w(TAG, "Wi-Fi send failed", ex);
                String message = ex instanceof SocketTimeoutException
                        ? "Connection timed out. Check Wi-Fi, receiver address, port and code."
                        : ex.getMessage() == null ? "The transfer did not finish. Check the connection and try again." : ex.getMessage();
                runOnUiThread(() -> { getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); showSenderError(message, uris); });
            } finally {
                activeSocket = null; try { client.close(); } catch (IOException ignored) { }
            }
        }, "shorts-wifi-sender");
        sender.start();
    }
    private ArrayList<SelectedFile> prepareFiles(ArrayList<Uri> uris) throws IOException {
        ArrayList<SelectedFile> result = new ArrayList<>(); ContentResolver resolver = getContentResolver();
        for (Uri uri : uris) {
            String name = "file-" + (result.size() + 1); long size = -1;
            Cursor cursor = null;
            try {
                cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null);
                if (cursor != null && cursor.moveToFirst()) {
                    int nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    int sizeColumn = cursor.getColumnIndex(OpenableColumns.SIZE);
                    if (nameColumn >= 0 && !cursor.isNull(nameColumn)) name = cursor.getString(nameColumn);
                    if (sizeColumn >= 0 && !cursor.isNull(sizeColumn)) size = cursor.getLong(sizeColumn);
                }
            } catch (Exception ignored) { }
            finally { if (cursor != null) cursor.close(); }
            if (size < 0) {
                android.content.res.AssetFileDescriptor descriptor = null;
                try { descriptor = resolver.openAssetFileDescriptor(uri, "r"); if (descriptor != null) size = descriptor.getLength(); }
                catch (Exception ignored) { }
                finally { if (descriptor != null) try { descriptor.close(); } catch (IOException ignored) { } }
            }
            if (size < 0) throw new IOException("Could not read the size of " + safeName(name) + ". Choose the file from Downloads or Gallery.");
            String mime = resolver.getType(uri);
            result.add(new SelectedFile(uri, safeName(name), size, cleanMime(mime)));
        }
        return result;
    }
    private void showSenderComplete(int count, long bytes) {
        frame("Files sent", "The receiving phone confirmed the transfer");
        LinearLayout result = card();
        item(result, count + (count == 1 ? " file sent" : " files sent"), 22, TEXT, true, 0);
        item(result, formatBytes(bytes) + " transferred successfully.", 15, MINT, true, 8);
        item(result, "The receiver saved the files in Downloads/Shorts Browser.", 13, SUBTLE, false, 7);
        button(result, "Send more files", true, v -> chooseFiles(true));
        button(result, "Back to Send & Receive", false, v -> showHome());
    }
    private void showSenderError(String message, ArrayList<Uri> uris) {
        frame("Transfer did not finish", "No success confirmation was received");
        LinearLayout result = card();
        item(result, message, 15, TEXT, true, 0);
        item(result, "Check that the other phone is ready, both phones use the same Wi-Fi or hotspot, and the connection details are correct.", 13, SUBTLE, false, 9);
        button(result, "Try again", true, v -> showConnectionDialog(uris));
        button(result, "Back to Send & Receive", false, v -> showHome());
    }
    private void openDownloads() {
        try { startActivity(new Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS)); }
        catch (Exception e) {
            try { startActivity(new Intent(Intent.ACTION_GET_CONTENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE)); }
            catch (Exception unavailable) { Toast.makeText(this, "Open the Files app and open Downloads/Shorts Browser", Toast.LENGTH_LONG).show(); }
        }
    }
    private List<String> localAddresses() {
        ArrayList<String> preferred = new ArrayList<>(), others = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface network = interfaces.nextElement();
                if (!network.isUp() || network.isLoopback()) continue;
                String name = network.getName().toLowerCase(Locale.US);
                if (name.startsWith("rmnet") || name.startsWith("ccmni") || name.startsWith("tun") || name.startsWith("ppp")) continue;
                Enumeration<InetAddress> addresses = network.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress address = addresses.nextElement();
                    if (!(address instanceof Inet4Address) || address.isLoopbackAddress() || address.isLinkLocalAddress() || !address.isSiteLocalAddress()) continue;
                    String value = address.getHostAddress();
                    if (!preferred.contains(value) && !others.contains(value)) {
                        if (name.contains("wlan") || name.contains("wifi") || name.contains("ap") || name.contains("swlan")) preferred.add(value);
                        else others.add(value);
                    }
                }
            }
        } catch (SocketException ex) { Log.w(TAG, "Could not enumerate Wi-Fi addresses", ex); }
        preferred.addAll(others); return preferred;
    }
    private static String join(List<String> values, String separator) {
        StringBuilder out = new StringBuilder(); for (String value : values) { if (out.length() > 0) out.append(separator); out.append(value); } return out.toString();
    }
    private void stopReceiver() {
        receiving = false;
        CountDownLatch waiting = pendingApproval; if (waiting != null) waiting.countDown();
        ServerSocket server = receiverServer; receiverServer = null;
        if (server != null) try { server.close(); } catch (IOException ignored) { }
        Socket socket = activeSocket; if (socket != null) try { socket.close(); } catch (IOException ignored) { }
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    @Override public void onBackPressed() { finish(); }
    @Override protected void onDestroy() {
        stopReceiver();
        Socket socket = activeSocket; if (socket != null) try { socket.close(); } catch (IOException ignored) { }
        super.onDestroy();
    }
}
