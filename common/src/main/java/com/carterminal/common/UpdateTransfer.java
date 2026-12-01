package com.carterminal.common;
import android.content.Context;
import java.io.*;
import java.security.MessageDigest;
import javax.net.ssl.SSLSocket;
public final class UpdateTransfer {
    public static final int PORT=8767;
    private static final int MAGIC=0x43545550;
    private static final long MAX_SIZE=128L*1024*1024;
    public static void send(SSLSocket socket,File apk)throws Exception{
        long size=apk.length();
        if(size<=0||size>MAX_SIZE)throw new IOException("Invalid APK size");
        socket.setSoTimeout(30000);socket.startHandshake();
        DataOutputStream out=new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
        out.writeInt(MAGIC);out.writeLong(size);out.write(hash(apk));
        try(FileInputStream in=new FileInputStream(apk)){
            byte[] buffer=new byte[32768];int count;
            while((count=in.read(buffer))!=-1)out.write(buffer,0,count);
        }
        out.flush();
        if(!new DataInputStream(socket.getInputStream()).readBoolean())throw new IOException("TEYES rejected update");
    }
    public static long receive(Context context,SSLSocket socket,File destination)throws Exception{
        socket.setSoTimeout(30000);socket.startHandshake();
        DataInputStream in=new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        DataOutputStream out=new DataOutputStream(socket.getOutputStream());
        File temp=new File(destination.getPath()+".part");
        try{
            if(in.readInt()!=MAGIC)throw new IOException("Protocol mismatch");
            long size=in.readLong();
            if(size<=0||size>MAX_SIZE)throw new IOException("Invalid size");
            byte[] expected=new byte[32];in.readFully(expected);
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            try(FileOutputStream file=new FileOutputStream(temp)){
                byte[] buffer=new byte[32768];long remaining=size;
                while(remaining>0){
                    int count=(int)Math.min(remaining,buffer.length);
                    in.readFully(buffer,0,count);file.write(buffer,0,count);digest.update(buffer,0,count);remaining-=count;
                }
                file.getFD().sync();
            }
            if(!MessageDigest.isEqual(expected,digest.digest()))throw new SecurityException("Invalid hash");
            long version=UpdateVerifier.verify(context,temp);
            android.system.Os.rename(temp.getAbsolutePath(),destination.getAbsolutePath());
            out.writeBoolean(true);out.flush();return version;
        }catch(Exception e){
            try{out.writeBoolean(false);out.flush();}catch(IOException ignored){}
            throw e;
        }finally{temp.delete();}
    }
    private static byte[] hash(File file)throws Exception{
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        try(FileInputStream in=new FileInputStream(file)){
            byte[] buffer=new byte[32768];int count;
            while((count=in.read(buffer))!=-1)digest.update(buffer,0,count);
        }
        return digest.digest();
    }
}
