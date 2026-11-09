package com.shorts.downloader;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Encrypted, no-backup, app-internal vault. No world-readable paths or plaintext catalog. */
public final class VaultStorage {
    public static final class Entry {
        public final String id, name, mime;
        public final long size, added;
        Entry(String id, String name, String mime, long size, long added) {
            this.id = id; this.name = name; this.mime = mime; this.size = size; this.added = added;
        }
    }
    private final File directory;
    private final File entriesDir;
    private final File masterFile;
    private final File catalogFile;
    private final File biometricFile;
    private static final byte[] CATALOG_AAD = "shorts-private-vault-catalog-v1".getBytes(StandardCharsets.UTF_8);

    public VaultStorage(Context context) {
        directory = new File(context.getNoBackupFilesDir(), "shorts_private_vault");
        entriesDir = new File(directory, "items");
        masterFile = new File(directory, "master.vkey");
        catalogFile = new File(directory, "catalog.vdat");
        biometricFile = new File(directory, "biometric.vkey");
    }

    public boolean exists() { return masterFile.isFile(); }
    public boolean hasBiometricKey() { return biometricFile.isFile(); }
    public File biometricKeyFile() { return biometricFile; }

    public synchronized byte[] create(char[] password) throws Exception {
        if (exists()) throw new GeneralSecurityException("Vault already exists");
        ensureDirs();
        byte[] key = VaultCrypto.randomMasterKey();
        try {
            byte[] wrapped = VaultCrypto.wrapMaster(key, password);
            // Store an authenticated empty catalog before the key file is exposed.
            writeEncryptedCatalog(key, new ArrayList<>());
            atomicWrite(masterFile, wrapped);
            return key;
        } catch (Exception e) { Arrays.fill(key, (byte) 0); throw e; }
    }

    public byte[] unlock(char[] password) throws Exception {
        byte[] record = readBounded(masterFile, 1024);
        byte[] key = VaultCrypto.unwrapMaster(record, password);
        try {
            readCatalog(key);
            // Silently migrate legacy SHA-1 key records to PBKDF2-SHA256 once the password is proven correct.
            if (VaultCrypto.needsUpgrade(record)) {
                try { synchronized (this) { atomicWrite(masterFile, VaultCrypto.wrapMaster(key, password)); } }
                catch (Exception ignored) { /* keep the working legacy record */ }
            }
            return key;
        }
        catch (Exception e) { Arrays.fill(key, (byte) 0); throw e; }
    }

    public synchronized void changePassword(byte[] key, char[] newPassword) throws Exception {
        // Called only with an unlocked, catalog-verified master key.
        readCatalog(key);
        atomicWrite(masterFile, VaultCrypto.wrapMaster(key, newPassword));
    }

    public synchronized ArrayList<Entry> list(byte[] key) throws Exception { return readCatalog(key); }

    public synchronized Entry importFile(Context context, Uri source, byte[] key) throws Exception {
        ensureDirs();
        ContentResolver resolver = context.getContentResolver();
        String name = "Private file";
        long declaredSize = -1;
        try (Cursor cursor = resolver.query(source, new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int n = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int s = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (n >= 0 && !cursor.isNull(n)) name = cursor.getString(n);
                if (s >= 0 && !cursor.isNull(s)) declaredSize = cursor.getLong(s);
            }
        } catch (Exception ignored) { }
        if (name == null || name.trim().isEmpty()) name = "Private file";
        if (name.length() > 200) name = name.substring(0, 200);
        String mime = resolver.getType(source);
        if (mime == null || mime.isEmpty()) mime = "application/octet-stream";
        if (mime.length() > 120) mime = "application/octet-stream";
        // Bound single-file imports so encrypted backups can always round-trip.
        final long maxVaultItemBytes = 2L * 1024 * 1024 * 1024 - 65536;
        if (declaredSize > maxVaultItemBytes) throw new IOException("File exceeds the 2 GB vault limit");
        String id = UUID.randomUUID().toString();
        File temporary = new File(entriesDir, id + ".part");
        File destination = new File(entriesDir, id + ".enc");
        boolean success = false;
        try {
            long read = 0;
            try (InputStream input = resolver.openInputStream(source);
                 FileOutputStream output = new FileOutputStream(temporary)) {
                if (input == null) throw new IOException("File cannot be opened");
                final long[] count = {0};
                InputStream counted = new java.io.FilterInputStream(input) {
                    @Override public int read() throws IOException {
                        int v = super.read();
                        if (v != -1 && ++count[0] > maxVaultItemBytes)
                            throw new IOException("File exceeds the 2 GB vault limit");
                        return v;
                    }
                    @Override public int read(byte[] b, int off, int len) throws IOException {
                        int v = super.read(b, off, len);
                        if (v > 0) {
                            count[0] += v;
                            if (count[0] > maxVaultItemBytes) throw new IOException("File exceeds the 2 GB vault limit");
                        }
                        return v;
                    }
                };
                VaultCrypto.encryptStream(counted, output, key, fileAad(id));
                output.getFD().sync();
                read = count[0];
            }
            // Authenticate the finished ciphertext BEFORE adding it to the catalog.
            try (InputStream stream = new FileInputStream(temporary)) {
                VaultCrypto.decryptStream(stream, new OutputStream() {
                    @Override public void write(int b) { }
                    @Override public void write(byte[] b, int o, int l) { }
                }, key, fileAad(id));
            }
            if (!temporary.renameTo(destination)) throw new IOException("Could not save encrypted file");
            ArrayList<Entry> entries = readCatalog(key);
            Entry entry = new Entry(id, name, mime, read, System.currentTimeMillis());
            entries.add(0, entry);
            writeEncryptedCatalog(key, entries);
            success = true;
            return entry;
        } finally {
            if (temporary.exists()) temporary.delete();
            if (!success && destination.exists()) destination.delete();
        }
    }

    public synchronized void decryptTo(Entry entry, byte[] key, OutputStream destination) throws Exception {
        if (entry == null || !idAllowed(entry.id)) throw new GeneralSecurityException("Invalid vault file");
        boolean found = false;
        for (Entry item : readCatalog(key)) if (item.id.equals(entry.id)) { found = true; break; }
        if (!found) throw new GeneralSecurityException("File is not in vault catalog");
        File encryptedFile = fileFor(entry.id);
        // Check authentication before copying any plaintext to an external document.
        // An altered ciphertext must never create a partial unauthenticated export.
        try (InputStream verify = new FileInputStream(encryptedFile)) {
            VaultCrypto.decryptStream(verify, new OutputStream() {
                @Override public void write(int b) { }
                @Override public void write(byte[] b, int off, int len) { }
            }, key, fileAad(entry.id));
        }
        try (InputStream encrypted = new FileInputStream(encryptedFile)) {
            VaultCrypto.decryptStream(encrypted, destination, key, fileAad(entry.id));
        }
    }

    /** Bounded in-memory plaintext for private previews; no decrypted disk cache. */
    public synchronized byte[] previewBytes(Entry entry, byte[] key, int maxSize) throws Exception {
        if (entry.size < 0 || entry.size > maxSize || entry.size > Integer.MAX_VALUE)
            throw new IOException("Private preview is larger than the in-memory limit");
        byte[] data = new byte[(int) entry.size];
        try {
            final int[] index = {0};
            OutputStream out = new OutputStream() {
                @Override public void write(int b) throws IOException {
                    if (index[0] >= data.length) throw new IOException("Unexpected preview length");
                    data[index[0]++] = (byte) b;
                }
                @Override public void write(byte[] buffer, int offset, int count) throws IOException {
                    if ((long) index[0] + count > data.length) throw new IOException("Unexpected preview length");
                    System.arraycopy(buffer, offset, data, index[0], count);
                    index[0] += count;
                }
            };
            decryptTo(entry, key, out);
            if (index[0] != data.length) throw new IOException("Incomplete private preview");
            return data;
        } catch (Exception ex) {
            Arrays.fill(data, (byte) 0);
            throw ex;
        }
    }

    public synchronized void remove(Entry entry, byte[] key) throws Exception {
        ArrayList<Entry> entries = readCatalog(key);
        boolean removed = false;
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).id.equals(entry.id)) { entries.remove(i); removed = true; break; }
        }
        if (!removed) throw new GeneralSecurityException("Vault entry no longer exists");
        // Update encrypted catalog first; an interrupted deletion can leave only orphan ciphertext.
        writeEncryptedCatalog(key, entries);
        File encrypted = fileFor(entry.id);
        if (encrypted.exists() && !encrypted.delete()) throw new IOException("Could not erase encrypted file");
    }

    /** A portable encrypted backup: ZIP contains only ciphertext, random IDs and a version marker.
     * The user MUST retain the password. Fingerprint keys are intentionally not backed up. */
    public synchronized void createEncryptedBackup(OutputStream destination, byte[] key) throws Exception {
        ArrayList<Entry> list = readCatalog(key);
        ZipOutputStream zip = new ZipOutputStream(destination);
        zip.setLevel(0); // Encrypted data is incompressible and should not waste CPU.
        addZipBytes(zip, "format.txt", "SHORTS_VAULT_BACKUP_V1\n".getBytes(StandardCharsets.UTF_8));
        addZipBytes(zip, "master.vkey", readBounded(masterFile, 1024));
        addZipBytes(zip, "catalog.vdat", readBounded(catalogFile, 8 * 1024 * 1024));
        byte[] buffer = new byte[65536];
        for (Entry entry : list) {
            File encrypted = fileFor(entry.id);
            if (!encrypted.isFile() || encrypted.length() != VaultCrypto.encodedLength(entry.size))
                throw new IOException("Encrypted file is missing or has changed");
            // Verify integrity before considering the backup usable.
            try (InputStream check = new FileInputStream(encrypted)) {
                VaultCrypto.decryptStream(check, new OutputStream() {
                    @Override public void write(int value) { }
                    @Override public void write(byte[] bytes, int off, int len) { }
                }, key, fileAad(entry.id));
            }
            zip.putNextEntry(new ZipEntry("items/" + entry.id + ".enc"));
            try (InputStream source = new FileInputStream(encrypted)) {
                int n;
                while ((n = source.read(buffer)) != -1) zip.write(buffer,0,n);
            }
            zip.closeEntry();
        }
        zip.finish();
        zip.flush();
    }

    /** Restore is permitted only when a vault has NOT been created on this installation.
     * Stage, authenticate the password and every AES-GCM file, THEN install atomically. */
    public synchronized byte[] restoreEncryptedBackup(InputStream source, char[] password) throws Exception {
        if (exists() || directory.exists()) throw new GeneralSecurityException(
                "Vault already exists. Restore only before creating a new vault.");
        File stage = new File(directory.getParentFile(), "vault_restore_" + UUID.randomUUID());
        File stageItems = new File(stage, "items");
        if (!stageItems.mkdirs()) throw new IOException("Could not create restore directory");
        boolean committed = false;
        byte[] master = null;
        try {
            int count = 0;
            long total = 0;
            java.util.HashSet<String> names = new java.util.HashSet<>();
            try (ZipInputStream zip = new ZipInputStream(source)) {
                ZipEntry zipEntry;
                while ((zipEntry = zip.getNextEntry()) != null) {
                    if (zipEntry.isDirectory()) throw new GeneralSecurityException("Unexpected directory in backup");
                    String name = zipEntry.getName();
                    if (!name.equals("format.txt") && !name.equals("master.vkey") && !name.equals("catalog.vdat")
                            && !name.matches("items/[0-9a-f-]{36}\\.enc"))
                        throw new GeneralSecurityException("Invalid encrypted backup entry");
                    if (!names.add(name) || ++count > 10003) throw new GeneralSecurityException("Duplicate/oversized backup");
                    long max = name.equals("catalog.vdat") ? 8 * 1024 * 1024L :
                            name.equals("master.vkey") || name.equals("format.txt") ? 1024 : 2L * 1024 * 1024 * 1024;
                    File file = new File(stage,name);
                    try (FileOutputStream out = new FileOutputStream(file)) {
                        byte[] block = new byte[65536];
                        int n;
                        long saved = 0;
                        while ((n = zip.read(block)) != -1) {
                            saved += n; total += n;
                            if (saved > max || total > 128L * 1024 * 1024 * 1024)
                                throw new IOException("Encrypted backup exceeds supported size");
                            out.write(block,0,n);
                        }
                        out.getFD().sync();
                    }
                    zip.closeEntry();
                }
            }
            if (!names.contains("format.txt") || !names.contains("master.vkey") || !names.contains("catalog.vdat"))
                throw new GeneralSecurityException("Incomplete encrypted vault backup");
            byte[] marker = readBounded(new File(stage,"format.txt"),1024);
            if (!Arrays.equals(marker,"SHORTS_VAULT_BACKUP_V1\n".getBytes(StandardCharsets.UTF_8)))
                throw new GeneralSecurityException("Unsupported backup version");
            master = VaultCrypto.unwrapMaster(readBounded(new File(stage,"master.vkey"),1024),password);
            byte[] catalog = VaultCrypto.decrypt(readBounded(new File(stage,"catalog.vdat"),8*1024*1024),
                    master,CATALOG_AAD);
            JSONArray entries;
            try { entries = new JSONArray(new String(catalog,StandardCharsets.UTF_8)); }
            finally { Arrays.fill(catalog,(byte)0); }
            if (entries.length() > 10000 || names.size() != entries.length()+3)
                throw new GeneralSecurityException("Encrypted backup file count mismatch");
            for (int i=0;i<entries.length();i++) {
                JSONObject record = entries.getJSONObject(i);
                String id = record.getString("id");
                long expected = record.getLong("size");
                if (!idAllowed(id) || expected < 0) throw new GeneralSecurityException("Invalid vault backup entry");
                File encrypted = new File(stageItems,id+".enc");
                if (encrypted.length()!=VaultCrypto.encodedLength(expected)) throw new GeneralSecurityException("Encrypted file size mismatch");
                try (InputStream test = new FileInputStream(encrypted)) {
                    VaultCrypto.decryptStream(test,new OutputStream() {
                        @Override public void write(int b) { }
                        @Override public void write(byte[] b,int offset,int len) { }
                    },master,fileAad(id));
                }
            }
            // Staged directory and live vault share their parent filesystem.
            if (!stage.renameTo(directory)) throw new IOException("Could not activate restored encrypted vault");
            committed = true;
            // Restored fingerprint is deliberately disabled. Setup requires fresh authentication.
            return master;
        } finally {
            if (!committed) {
                if (master != null) Arrays.fill(master,(byte)0);
                deleteTree(stage);
            }
        }
    }
    private static void addZipBytes(ZipOutputStream zip,String name,byte[] value) throws IOException {
        zip.putNextEntry(new ZipEntry(name));zip.write(value);zip.closeEntry();
    }
    private static void deleteTree(File path) {
        if (path == null || !path.exists()) return;
        File[] children = path.listFiles();
        if (children != null) for (File child:children) deleteTree(child);
        path.delete();
    }

    public synchronized void disableBiometric() throws IOException {
        if (biometricFile.exists() && !biometricFile.delete()) throw new IOException("Unable to disable fingerprint key");
    }

    public synchronized void saveBiometric(byte[] iv, byte[] ciphertext) throws Exception {
        if (iv.length != 12 || ciphertext.length != 48) throw new GeneralSecurityException("Invalid biometric wrapper");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[]{'S', 'V', 'B', '1'});
        out.write(iv);
        out.write(ciphertext);
        atomicWrite(biometricFile, out.toByteArray());
    }

    public synchronized void saveBiometricCompatible(byte[] iv, byte[] ciphertext, byte[] tag) throws Exception {
        if (iv == null || iv.length != 16 || ciphertext == null || ciphertext.length != 32
                || tag == null || tag.length != 32)
            throw new GeneralSecurityException("Invalid fingerprint record");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[]{'S', 'V', 'B', '2'});
        out.write(iv);
        out.write(ciphertext);
        out.write(tag);
        atomicWrite(biometricFile, out.toByteArray());
    }

    /** SVB3 stores the Android 11+ strongly-authenticated AES-GCM wrapper.
     * No plaintext fingerprint, PIN or master key is saved. */
    public synchronized void saveBiometricTimed(byte[] iv, byte[] ciphertext) throws Exception {
        if (iv == null || iv.length != 12 || ciphertext == null || ciphertext.length != 48)
            throw new GeneralSecurityException("Invalid fingerprint record");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[]{'S','V','B','3'});
        out.write(iv);
        out.write(ciphertext);
        atomicWrite(biometricFile, out.toByteArray());
    }

    /** SVB4 stores the "basic fingerprint" AES-GCM wrapper (Keystore key not bound to the fingerprint). */
    public synchronized void saveBiometricBasic(byte[] iv, byte[] ciphertext) throws Exception {
        if (iv == null || iv.length != 12 || ciphertext == null || ciphertext.length != 48)
            throw new GeneralSecurityException("Invalid fingerprint record");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[]{'S','V','B','4'});
        out.write(iv);
        out.write(ciphertext);
        atomicWrite(biometricFile, out.toByteArray());
    }

    /** SVB1 stays readable so earlier vaults do not lose biometric access on upgrade. */
    public byte[][] readBiometric() throws IOException, GeneralSecurityException {
        byte[] data = readBounded(biometricFile, 128);
        if (data.length == 64 && data[0] == 'S' && data[1] == 'V' && data[2] == 'B' && data[3] == '1')
            return new byte[][]{Arrays.copyOfRange(data, 4, 16), Arrays.copyOfRange(data, 16, 64)};
        if (data.length == 84 && data[0] == 'S' && data[1] == 'V' && data[2] == 'B' && data[3] == '2')
            return new byte[][]{Arrays.copyOfRange(data, 4, 20), Arrays.copyOfRange(data, 20, 52),
                    Arrays.copyOfRange(data, 52, 84)};
        if (data.length == 64 && data[0] == 'S' && data[1] == 'V' && data[2] == 'B' && data[3] == '3')
            // A distinct 4-element shape identifies the SVB3 format while retaining
            // the two legacy array shapes consumed by older vaults.
            return new byte[][]{Arrays.copyOfRange(data, 4, 16), Arrays.copyOfRange(data, 16, 64),
                    new byte[0], new byte[0]};
        if (data.length == 64 && data[0] == 'S' && data[1] == 'V' && data[2] == 'B' && data[3] == '4')
            // Five elements identify the basic-fingerprint (SVB4) format.
            return new byte[][]{Arrays.copyOfRange(data, 4, 16), Arrays.copyOfRange(data, 16, 64),
                    new byte[0], new byte[0], new byte[0]};
        throw new GeneralSecurityException("Invalid fingerprint record");
    }

    private ArrayList<Entry> readCatalog(byte[] key) throws Exception {
        byte[] ciphertext = readBounded(catalogFile, 8 * 1024 * 1024);
        byte[] clear = VaultCrypto.decrypt(ciphertext, key, CATALOG_AAD);
        ArrayList<Entry> entries = new ArrayList<>();
        try {
            JSONArray rows = new JSONArray(new String(clear, StandardCharsets.UTF_8));
            if (rows.length() > 10_000) throw new IOException("Catalog limit exceeded");
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                String id = row.getString("id");
                if (!idAllowed(id)) throw new GeneralSecurityException("Invalid catalog path");
                entries.add(new Entry(id, row.getString("name"), row.getString("mime"),
                        row.getLong("size"), row.getLong("added")));
            }
            return entries;
        } finally { Arrays.fill(clear, (byte) 0); }
    }

    private void writeEncryptedCatalog(byte[] key, ArrayList<Entry> entries) throws Exception {
        JSONArray rows = new JSONArray();
        for (Entry entry : entries) {
            JSONObject object = new JSONObject();
            object.put("id", entry.id);
            object.put("name", entry.name);
            object.put("mime", entry.mime);
            object.put("size", entry.size);
            object.put("added", entry.added);
            rows.put(object);
        }
        byte[] clear = rows.toString().getBytes(StandardCharsets.UTF_8);
        try { atomicWrite(catalogFile, VaultCrypto.encrypt(clear, key, CATALOG_AAD)); }
        finally { Arrays.fill(clear, (byte) 0); }
    }

    private void ensureDirs() throws IOException {
        if ((!directory.isDirectory() && !directory.mkdirs()) || (!entriesDir.isDirectory() && !entriesDir.mkdirs()))
            throw new IOException("Cannot create private vault directory");
    }
    private static byte[] fileAad(String id) { return ("shorts-vault-file-v1:" + id).getBytes(StandardCharsets.UTF_8); }
    private static boolean idAllowed(String id) { return id != null && id.matches("[0-9a-f-]{36}"); }
    private File fileFor(String id) throws GeneralSecurityException {
        if (!idAllowed(id)) throw new GeneralSecurityException("Unsafe vault path");
        return new File(entriesDir, id + ".enc");
    }
    private static void atomicWrite(File destination, byte[] data) throws IOException {
        File temp = new File(destination.getParentFile(), destination.getName() + ".tmp");
        try (FileOutputStream output = new FileOutputStream(temp)) { output.write(data); output.getFD().sync(); }
        if (!temp.renameTo(destination)) {
            // Android/Linux rename generally replaces atomically on the same filesystem.
            temp.delete();
            throw new IOException("Could not safely save vault state");
        }
    }
    private static byte[] readBounded(File file, int limit) throws IOException {
        if (!file.isFile() || file.length() > limit) throw new IOException("Missing or oversized vault data");
        try (FileInputStream input = new FileInputStream(file); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] block = new byte[8192];
            int count;
            while ((count = input.read(block)) != -1) {
                if (out.size() + count > limit) throw new IOException("Vault data exceeds limit");
                out.write(block, 0, count);
            }
            return out.toByteArray();
        }
    }
}
