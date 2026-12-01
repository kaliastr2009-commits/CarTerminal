package com.carterminal.common;
import java.io.*;
import javax.net.ssl.*;
public final class UpdateServer implements AutoCloseable {
    private final SSLContext tls;
    private volatile SSLServerSocket listener;
    private volatile SSLSocket active;
    private volatile boolean closed;
    public UpdateServer(String fingerprint)throws Exception{tls=Identity.context(fingerprint);}
    private SSLServerSocket listen(int port)throws Exception{
        if(closed)throw new IOException("Server closed");
        SSLServerSocket server=(SSLServerSocket)tls.getServerSocketFactory().createServerSocket();
        listener=server;
        try{
            server.setReuseAddress(true);server.setNeedClientAuth(true);
            server.bind(new java.net.InetSocketAddress(port));server.setSoTimeout(15000);
            if(closed)throw new IOException("Server closed");
            return server;
        }catch(Exception e){server.close();throw e;}
    }
    public synchronized void sendUpdate(File apk)throws Exception{
        if(!apk.isFile())throw new IOException("APK not found");
        try(SSLServerSocket server=listen(UpdateTransfer.PORT);SSLSocket socket=(SSLSocket)server.accept()){
            active=socket;if(closed)throw new IOException("Server closed");UpdateTransfer.send(socket,apk);
        }finally{active=null;listener=null;}
    }
    public synchronized long queryVersion()throws Exception{
        try(SSLServerSocket server=listen(UpdateVersionProtocol.PORT);SSLSocket socket=(SSLSocket)server.accept()){
            active=socket;if(closed)throw new IOException("Server closed");return UpdateVersionProtocol.query(socket);
        }finally{active=null;listener=null;}
    }
    @Override public void close(){
        closed=true;SSLSocket socket=active;SSLServerSocket server=listener;
        try{if(socket!=null)socket.close();}catch(IOException ignored){}
        try{if(server!=null)server.close();}catch(IOException ignored){}
    }
}
