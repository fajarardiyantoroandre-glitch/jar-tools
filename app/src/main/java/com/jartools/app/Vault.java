package com.jartools.app;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Penyimpanan data sensitif (mis. sesi Instagram) terenkripsi AES-GCM. Kuncinya tersimpan di Android Keystore
 *  dan tidak bisa disalin keluar dari perangkat, jadi berkas yang ikut tersalin/ter-backup tidak bisa dibaca. */
final class Vault{
    private Vault(){}
    private static final String ALIAS="jt_vault_v1";
    private static final byte[] MAGIC={'J','T','V','1'};

    private static SecretKey key()throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(ALIAS))return (SecretKey)ks.getKey(ALIAS,null);
        KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build());
        return g.generateKey();
    }

    /** Menulis teks terenkripsi. Bila enkripsi gagal, berkas dihapus (tidak pernah menyimpan teks polos). */
    static boolean writeText(File f,String text){
        try{
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());
            byte[] iv=c.getIV(),ct=c.doFinal(text.getBytes(StandardCharsets.UTF_8));
            try(OutputStream o=new FileOutputStream(f)){o.write(MAGIC);o.write(iv.length);o.write(iv);o.write(ct);}
            return true;
        }catch(Exception e){f.delete();return false;}
    }

    /** Membaca teks. Berkas lama yang masih polos (versi sebelumnya) dibaca lalu langsung dienkripsi ulang. */
    static String readText(File f){
        try{
            if(!f.isFile())return "";
            byte[] all;
            try(InputStream in=new FileInputStream(f);ByteArrayOutputStream bo=new ByteArrayOutputStream()){
                byte[] buf=new byte[4096];int n;while((n=in.read(buf))>0)bo.write(buf,0,n);all=bo.toByteArray();
            }
            boolean enc=all.length>5&&all[0]==MAGIC[0]&&all[1]==MAGIC[1]&&all[2]==MAGIC[2]&&all[3]==MAGIC[3];
            if(!enc){
                String plain=new String(all,StandardCharsets.UTF_8);
                if(!plain.isEmpty())writeText(f,plain);   // migrasi ke bentuk terenkripsi
                return plain;
            }
            int il=all[4]&0xFF;
            if(all.length<5+il+16)return "";
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,all,5,il));
            return new String(c.doFinal(all,5+il,all.length-5-il),StandardCharsets.UTF_8);
        }catch(Exception e){return "";}
    }
}
