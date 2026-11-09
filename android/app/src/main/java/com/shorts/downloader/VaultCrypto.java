package com.shorts.downloader;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/** Pure Java vault cryptography. Random master key + PBKDF2 password wrap; bounded-memory
 * chunked AES-256-GCM, including an authenticated final chunk to detect truncation. */
public final class VaultCrypto {
    private VaultCrypto() { }
    /** Legacy (SVK2) record: PBKDF2-HMAC-SHA1, 260k rounds. Still readable; re-wrapped on unlock. */
    static final int ITERATIONS = 260_000;
    /** Current (SVK3) record: PBKDF2-HMAC-SHA256, 600k rounds. */
    static final int ITERATIONS_V3 = 600_000;
    private static final byte[] WRAP_MAGIC = {'S','V','K','2'};
    private static final byte[] WRAP_MAGIC_V3 = {'S','V','K','3'};
    private static final byte[] DATA_MAGIC = {'S','V','D','3'};
    private static final int SALT = 16;
    private static final int KEY = 32;
    private static final int PREFIX = 8;
    private static final int CHUNK = 1024 * 1024;
    private static final int TAG = 16;

    public static byte[] randomMasterKey() {
        byte[] master = new byte[KEY];
        new SecureRandom().nextBytes(master);
        return master;
    }

    /** 12 byte file-header + authenticated 20-byte (length+tag) per data chunk and final marker. */
    public static long encodedLength(long plaintextLength) {
        if (plaintextLength < 0 || plaintextLength > Long.MAX_VALUE - 1024L * 1024 * 64)
            throw new IllegalArgumentException("Invalid encrypted file size");
        long chunks = (plaintextLength + CHUNK - 1L) / CHUNK;
        return plaintextLength + 12L + 20L * (chunks + 1L);
    }

    public static byte[] wrapMaster(byte[] master, char[] password) throws GeneralSecurityException {
        if (master == null || master.length != KEY) throw new GeneralSecurityException("Invalid vault master key");
        if (password == null || password.length < 12) throw new GeneralSecurityException("A 12-character password is required");
        // Prefer SHA-256; fall back to the legacy SHA-1 record only where the provider lacks it.
        boolean v3 = sha256Available();
        byte[] magic = v3 ? WRAP_MAGIC_V3 : WRAP_MAGIC;
        byte[] salt = new byte[SALT]; new SecureRandom().nextBytes(salt);
        byte[] derived = derive(password, salt, v3);
        try {
            byte[] encrypted = encrypt(master, derived, magic);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.write(magic,0,magic.length);
            out.write(salt,0,salt.length);
            out.write(encrypted,0,encrypted.length);
            return out.toByteArray();
        } finally { Arrays.fill(derived,(byte)0); }
    }

    public static byte[] unwrapMaster(byte[] wrapped, char[] password) throws GeneralSecurityException {
        if (wrapped == null || wrapped.length != 4 + SALT + encodedLength(KEY))
            throw new GeneralSecurityException("Invalid vault key record");
        boolean v3 = matchesPrefix(wrapped, WRAP_MAGIC_V3);
        if (!v3 && !matchesPrefix(wrapped, WRAP_MAGIC)) throw new GeneralSecurityException("Invalid vault key record");
        byte[] salt = Arrays.copyOfRange(wrapped,4,4+SALT);
        byte[] derived = derive(password,salt,v3);
        try {
            byte[] master = decrypt(Arrays.copyOfRange(wrapped,4+SALT,wrapped.length),derived,v3 ? WRAP_MAGIC_V3 : WRAP_MAGIC);
            if (master.length != KEY) throw new GeneralSecurityException("Invalid master key length");
            return master;
        } finally { Arrays.fill(derived,(byte)0); }
    }

    /** True when a stored key record uses the legacy SHA-1 format and should be re-wrapped after a successful unlock. */
    public static boolean needsUpgrade(byte[] wrapped) {
        return wrapped != null && matchesPrefix(wrapped, WRAP_MAGIC) && sha256Available();
    }

    private static boolean sha256Available() {
        try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256"); return true; }
        catch (GeneralSecurityException e) { return false; }
    }

    private static byte[] derive(char[] password,byte[] salt,boolean v3) throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(password,salt,v3 ? ITERATIONS_V3 : ITERATIONS,256);
        try {
            return SecretKeyFactory.getInstance(v3 ? "PBKDF2WithHmacSHA256" : "PBKDF2WithHmacSHA1")
                    .generateSecret(spec).getEncoded();
        } finally { spec.clearPassword(); }
    }

    public static byte[] encrypt(byte[] clear,byte[] key,byte[] aad) throws GeneralSecurityException {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            encryptStream(new ByteArrayInputStream(clear),output,key,aad);
            return output.toByteArray();
        } catch(IOException e) { throw new GeneralSecurityException("Encryption failed",e); }
    }
    public static byte[] decrypt(byte[] encrypted,byte[] key,byte[] aad) throws GeneralSecurityException {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            decryptStream(new ByteArrayInputStream(encrypted),output,key,aad);
            return output.toByteArray();
        } catch(IOException e) { throw new GeneralSecurityException("Decryption failed",e); }
    }

    public static void encryptStream(InputStream source,OutputStream dest,byte[] key,byte[] aad)
            throws GeneralSecurityException,IOException {
        checkKey(key);
        byte[] prefix = new byte[PREFIX];new SecureRandom().nextBytes(prefix);
        dest.write(DATA_MAGIC);dest.write(prefix);
        byte[] input = new byte[CHUNK];
        int index = 0;
        try {
            while (true) {
                int count=0;
                while (count<CHUNK) {
                    int n=source.read(input,count,CHUNK-count);
                    if(n<0) break;
                    if(n>0) count+=n;
                }
                if (count==0) break;
                writeInt(dest,count);
                byte[] ciphertext=transform(Cipher.ENCRYPT_MODE,input,0,count,key,aad,prefix,index,false);
                dest.write(ciphertext);
                Arrays.fill(ciphertext,(byte)0);
                index++;
                if(count<CHUNK) break;
            }
            // An authenticated end-of-file record prevents truncation at chunk boundaries.
            writeInt(dest,0);
            byte[] finalTag=transform(Cipher.ENCRYPT_MODE,new byte[0],0,0,key,aad,prefix,index,true);
            dest.write(finalTag);
            Arrays.fill(finalTag,(byte)0);
        } finally { Arrays.fill(input,(byte)0); }
    }

    public static void decryptStream(InputStream source,OutputStream dest,byte[] key,byte[] aad)
            throws GeneralSecurityException,IOException {
        checkKey(key);
        byte[] header=new byte[4+PREFIX];
        readExactly(source,header,header.length);
        if(!matchesPrefix(header,DATA_MAGIC))throw new GeneralSecurityException("Unknown encrypted data format");
        byte[] prefix=Arrays.copyOfRange(header,4,header.length);
        int index=0;
        byte[] chunk = new byte[CHUNK + TAG];
        try {
            while (true) {
                int size=readInt(source);
                if(size<0 || size>CHUNK)throw new GeneralSecurityException("Invalid encrypted chunk size");
                readExactly(source,chunk,size+TAG);
                boolean end = size==0;
                byte[] plaintext=transform(Cipher.DECRYPT_MODE,chunk,0,size+TAG,key,aad,prefix,index,end);
                try {
                    if(end) {
                        if(plaintext.length!=0 || source.read()!=-1)
                            throw new GeneralSecurityException("Encrypted file has trailing data");
                        return;
                    }
                    if(plaintext.length!=size)throw new GeneralSecurityException("Invalid decrypted chunk length");
                    // No plaintext reaches the caller until the chunk's GCM tag is verified.
                    dest.write(plaintext);
                    index++;
                } finally { Arrays.fill(plaintext,(byte)0); }
            }
        } finally { Arrays.fill(chunk,(byte)0); }
    }

    private static byte[] transform(int mode,byte[] data,int offset,int length,byte[] key,byte[] aad,
                                    byte[] prefix,int index,boolean finalChunk) throws GeneralSecurityException {
        byte[] iv=new byte[12];
        System.arraycopy(prefix,0,iv,0,PREFIX);
        iv[8]=(byte)(index>>>24);iv[9]=(byte)(index>>>16);iv[10]=(byte)(index>>>8);iv[11]=(byte)index;
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));
        if(aad!=null)cipher.updateAAD(aad);
        int clearLength = finalChunk ? 0 : (mode==Cipher.DECRYPT_MODE ? length-TAG : length);
        cipher.updateAAD(new byte[]{(byte)(finalChunk?1:0),
                (byte)(index>>>24),(byte)(index>>>16),(byte)(index>>>8),(byte)index,
                (byte)(clearLength>>>24),(byte)(clearLength>>>16),
                (byte)(clearLength>>>8),(byte)clearLength});
        return cipher.doFinal(data,offset,length);
    }

    private static void writeInt(OutputStream dest,int value) throws IOException {
        dest.write((value>>>24)&255);dest.write((value>>>16)&255);
        dest.write((value>>>8)&255);dest.write(value&255);
    }
    private static int readInt(InputStream source) throws IOException {
        byte[] bytes=new byte[4];readExactly(source,bytes,4);
        return ((bytes[0]&255)<<24)|((bytes[1]&255)<<16)|((bytes[2]&255)<<8)|(bytes[3]&255);
    }
    private static void readExactly(InputStream in,byte[] data,int count) throws IOException {
        int offset=0;
        while(offset<count){
            int n=in.read(data,offset,count-offset);
            if(n<0)throw new IOException("Encrypted file was truncated");
            if(n>0)offset+=n;
        }
    }
    private static boolean matchesPrefix(byte[] data,byte[] prefix){
        if(data.length<prefix.length)return false;
        for(int i=0;i<prefix.length;i++)if(data[i]!=prefix[i])return false;
        return true;
    }
    private static void checkKey(byte[] key) throws GeneralSecurityException {
        if(key==null || key.length!=KEY)throw new GeneralSecurityException("Invalid AES key");
    }
}
