package cn.local.medalbook;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Arrays;
import javax.crypto.*;
import javax.crypto.spec.*;

// Authenticated, bounded records. The header, purpose, length and record number
// are authenticated for every block including the mandatory last empty block.
final class Seal {
    private static final int LOCAL = 0x48434c32, BACKUP = 0x48434232, BLOCK = 128*1024;
    private static final SecureRandom rng=new SecureRandom();
    static byte[] random(int n){byte[] b=new byte[n];rng.nextBytes(b);return b;}
    private static SecretKey derive(char[] pass,byte[] salt) throws Exception{
        PBEKeySpec spec=new PBEKeySpec(pass,salt,600000,256);
        try {
            byte[] key=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            try{return new SecretKeySpec(key,"AES");}finally{Arrays.fill(key,(byte)0);}
        }finally{spec.clearPassword();}
    }
    private static byte[] crypt(int mode,SecretKey key,byte[] salt,String label,long ordinal,int size,byte[] iv,byte[] in,int len) throws IOException {
        try{
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode,key,new GCMParameterSpec(128,iv));
            cipher.updateAAD(salt);
            cipher.updateAAD(label.getBytes(StandardCharsets.UTF_8));
            cipher.updateAAD(ByteBuffer.allocate(12).putLong(ordinal).putInt(size).array());
            return cipher.doFinal(in,0,len);
        }catch(GeneralSecurityException e){throw new IOException("密码不正确或文件校验失败",e);}
    }
    static OutputStream lock(OutputStream out,SecretKey master,String label,char[] pass) throws Exception {
        byte[] salt=random(16);
        SecretKey key=pass==null?master:derive(pass,salt);
        DataOutputStream dst=new DataOutputStream(new BufferedOutputStream(out));
        dst.writeInt(pass==null?LOCAL:BACKUP);
        dst.write(salt);
        return new OutputStream(){
            final byte[] buf=new byte[BLOCK];int used;long seq;boolean done;
            private void emit()throws IOException{
                byte[] iv=random(12);
                byte[] enc=crypt(Cipher.ENCRYPT_MODE,key,salt,label,seq++,used,iv,buf,used);
                dst.writeInt(used);dst.write(iv);dst.write(enc);
                used=0;
            }
            @Override public void write(int b)throws IOException{
                if(done)throw new IOException();
                buf[used++]=(byte)b;if(used==BLOCK)emit();
            }
            @Override public void write(byte[] b,int off,int n)throws IOException{
                if(done)throw new IOException();
                while(n>0){
                    int take=Math.min(n,BLOCK-used);
                    System.arraycopy(b,off,buf,used,take);used+=take;n-=take;off+=take;
                    if(used==BLOCK)emit();
                }
            }
            @Override public void close()throws IOException{
                if(done)return;done=true;
                try{if(used>0)emit();emit();dst.flush();}
                finally{Arrays.fill(buf,(byte)0);dst.close();}
            }
        };
    }
    static InputStream unlock(InputStream raw,SecretKey master,String label,char[] pass)throws Exception{
        DataInputStream src=new DataInputStream(new BufferedInputStream(raw));
        if(src.readInt()!=(pass==null?LOCAL:BACKUP))throw new IOException("文件格式不匹配");
        byte[] salt=new byte[16];src.readFully(salt);
        SecretKey key=pass==null?master:derive(pass,salt);
        return new InputStream(){
            byte[] buf=new byte[0];int pos;long seq;boolean done;
            private boolean more()throws IOException{
                if(pos<buf.length)return true;
                if(done)return false;
                int n=src.readInt();
                if(n<0||n>BLOCK)throw new IOException("文件损坏");
                byte[] iv=new byte[12];src.readFully(iv);
                byte[] data=new byte[n+16];src.readFully(data);
                buf=crypt(Cipher.DECRYPT_MODE,key,salt,label,seq++,n,iv,data,data.length);
                pos=0;
                if(n==0){
                    done=true;
                    if(src.read()!=-1)throw new IOException("备份尾部异常");
                    return false;
                }
                return true;
            }
            @Override public int read()throws IOException{return more()?buf[pos++]&255:-1;}
            @Override public int read(byte[] b,int off,int n)throws IOException{
                if(n==0)return 0;
                if(!more())return -1;
                int take=Math.min(n,buf.length-pos);
                System.arraycopy(buf,pos,b,off,take);pos+=take;return take;
            }
            @Override public void close()throws IOException{Arrays.fill(buf,(byte)0);src.close();}
        };
    }
    static void write(File dest,SecretKey key,InputStream in,long max)throws Exception{
        File tmp=File.createTempFile("seal-", ".part",dest.getParentFile());
        try{
            try(FileOutputStream raw=new FileOutputStream(tmp);OutputStream out=lock(raw,key,dest.getName(),null)){
                Book.transfer(in,out,max,null);
            }
            try(RandomAccessFile a=new RandomAccessFile(tmp,"rw")){a.getFD().sync();}
            java.nio.file.Files.move(tmp.toPath(),dest.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } finally{tmp.delete();}
    }
    static InputStream read(File f,SecretKey key)throws Exception{
        FileInputStream raw=new FileInputStream(f);
        try{return unlock(raw,key,f.getName(),null);}
        catch(Exception e){raw.close();throw e;}
    }
}
