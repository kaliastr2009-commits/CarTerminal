package com.carterminal.common;
import java.io.*;
import java.net.*;
public final class UpdateServer implements AutoCloseable {
    private final String secret;
    private volatile ServerSocket listener;
    private volatile Socket active;
    private volatile boolean closed;
    public UpdateServer(String fingerprint)throws Exception{secret=fingerprint;}
    private ServerSocket listen(int port)throws Exception{
        if(closed)throw new IOException("Server closed");
        ServerSocket server=new ServerSocket();
        listener=server;
        try{
            server.setReuseAddress(true);
            server.bind(new java.net.InetSocketAddress(port));server.setSoTimeout(15000);
            if(closed)throw new IOException("Server closed");
            return server;
        }catch(Exception e){server.close();throw e;}
    }
    public synchronized void sendUpdate(File apk)throws Exception{
        if(!apk.isFile())throw new IOException("APK not found");
        try(ServerSocket server=listen(UpdateTransfer.PORT);Socket socket=(Socket)server.accept()){
            active=socket;if(closed)throw new IOException("Server closed");TcpAuth.authenticate(socket,secret,true,UpdateTransfer.PORT);UpdateTransfer.send(socket,apk);
        }finally{active=null;listener=null;}
    }
    public synchronized long queryVersion()throws Exception{
        try(ServerSocket server=listen(UpdateVersionProtocol.PORT);Socket socket=(Socket)server.accept()){
            active=socket;if(closed)throw new IOException("Server closed");TcpAuth.authenticate(socket,secret,true,UpdateVersionProtocol.PORT);return UpdateVersionProtocol.query(socket);
        }finally{active=null;listener=null;}
    }
    @Override public void close(){
        closed=true;Socket socket=active;ServerSocket server=listener;
        try{if(socket!=null)socket.close();}catch(IOException ignored){}
        try{if(server!=null)server.close();}catch(IOException ignored){}
    }
}
