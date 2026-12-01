package com.carterminal.common;
import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import javax.net.ssl.SSLSocket;
public final class UpdateEndpoint {
    private final Context context;
    public UpdateEndpoint(Context context){this.context=context.getApplicationContext();}
    private SSLSocket connect(String host,String fingerprint,int port)throws Exception{
        SSLSocket socket=(SSLSocket)Identity.context(fingerprint).getSocketFactory().createSocket();
        try{
            socket.connect(new InetSocketAddress(host,port),5000);
            socket.setSoTimeout(30000);socket.startHandshake();return socket;
        }catch(Exception e){socket.close();throw e;}
    }
    public synchronized long receiveUpdate(String host,String fingerprint)throws Exception{
        File directory=new File(context.getFilesDir(),"updates");
        if(!directory.exists()&&!directory.mkdirs())throw new IOException("Storage unavailable");
        File apk=new File(directory,"client.apk");
        try(SSLSocket socket=connect(host,fingerprint,UpdateTransfer.PORT)){
            long version=UpdateTransfer.receive(context,socket,apk);
            if(!context.getSharedPreferences("update_state",Context.MODE_PRIVATE).edit().putLong("target_version",version).putString("stage","received").commit())throw new IOException("Cannot save state");
            return version;
        }
    }
    public synchronized void reportVersion(String host,String fingerprint)throws Exception{
        try(SSLSocket socket=connect(host,fingerprint,UpdateVersionProtocol.PORT)){
            UpdateVersionProtocol.respond(context,socket);
        }
    }
    public synchronized int installPrepared()throws Exception{
        File apk=new File(context.getFilesDir(),"updates/client.apk");
        return UpdateInstaller.install(context,apk);
    }
}
