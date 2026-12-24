package cn.local.medalbook;
import android.content.Context;
import android.security.keystore.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import java.io.*;
import java.nio.file.*;
import java.security.KeyStore;
import java.util.Arrays;

final class DeviceKey {
    private static final String NAME="cn.local.medalbook.catalog.2";
    static synchronized SecretKey get(Context context,File dir)throws Exception{
        File wrapped=new File(context.getNoBackupFilesDir(),"shelf-key.v2");
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        if(!store.containsAlias(NAME)){
            if(wrapped.exists()||Book.hasEncryptedData(dir))throw new IOException("设备密钥不可用");
            KeyGenerator g=KeyGenerator.getInstance("AES","AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder(NAME,KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            g.generateKey();
        }
        SecretKey wrapping=(SecretKey)store.getKey(NAME,null);
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        if(!wrapped.exists()){
            if(Book.hasEncryptedData(dir))throw new IOException("缺少设备密钥");
            c.init(Cipher.ENCRYPT_MODE,wrapping);
            File tmp=new File(wrapped.getParentFile(),"shelf-key.tmp");
            try(FileOutputStream out=new FileOutputStream(tmp)){
                out.write(c.getIV());out.write(c.doFinal(Seal.random(32)));out.getFD().sync();
            }
            Files.move(tmp.toPath(),wrapped.toPath(),StandardCopyOption.ATOMIC_MOVE);
        }
        byte[] b=Files.readAllBytes(wrapped.toPath());
        if(b.length!=60)throw new IOException();
        c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,wrapping,new GCMParameterSpec(128,b,0,12));
        byte[] key=c.doFinal(b,12,48);
        try{return new SecretKeySpec(key,"AES");}finally{Arrays.fill(key,(byte)0);}
    }
}
