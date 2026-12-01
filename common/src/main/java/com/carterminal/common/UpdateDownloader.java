package com.carterminal.common;
import java.io.*;
import java.net.URL;
import java.security.MessageDigest;
import javax.net.ssl.HttpsURLConnection;
public final class UpdateDownloader {
    private static final long MAX_SIZE=128L*1024*1024;
    public interface Progress { void onProgress(int percent); }
    public static void download(String url,File destination,String expectedHash,long expectedSize,Progress progress)throws Exception{
        if(!expectedHash.matches("[a-fA-F0-9]{64}"))throw new IOException("Invalid SHA-256");
        if(expectedSize<=0||expectedSize>MAX_SIZE)throw new IOException("Invalid file size");
        File temp=new File(destination.getPath()+".part");
        HttpsURLConnection connection=(HttpsURLConnection)new URL(url).openConnection();
        connection.setConnectTimeout(15000);connection.setReadTimeout(30000);
        try{
            if(connection.getResponseCode()!=200)throw new IOException("Download failed");
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            long received=0;
            try(InputStream in=connection.getInputStream();FileOutputStream out=new FileOutputStream(temp)){
                byte[] buffer=new byte[32768];int count;
                while((count=in.read(buffer))!=-1){
                    received+=count;
                    if(received>expectedSize)throw new IOException("File too large");
                    out.write(buffer,0,count);digest.update(buffer,0,count);
                    if(progress!=null)progress.onProgress((int)(received*100/expectedSize));
                }
                out.getFD().sync();
            }
            if(received!=expectedSize)throw new IOException("Incomplete download");
            StringBuilder hash=new StringBuilder();
            for(byte b:digest.digest())hash.append(String.format(java.util.Locale.US,"%02x",b&255));
            if(!expectedHash.equalsIgnoreCase(hash.toString()))throw new SecurityException("SHA-256 mismatch");
            android.system.Os.rename(temp.getAbsolutePath(),destination.getAbsolutePath());
        }finally{connection.disconnect();temp.delete();}
    }
}
