package com.carterminal.common;
import android.content.Context;
import android.os.SystemClock;
import java.net.*;
import java.security.SecureRandom;
import java.util.Locale;
public final class PairingServer implements AutoCloseable {
    private final PairingStore store;
    private final ServerSocket server;
    private final String pin;
    private final long deadline;
    private volatile Socket active;
    private volatile boolean closed;
    public PairingServer(Context context) throws Exception {
        store = new PairingStore(context);
        pin = String.format(Locale.US,"%04d",new SecureRandom().nextInt(10000));
        server = new ServerSocket();
        server.bind(new InetSocketAddress(PairingConnection.PORT));
        deadline = SystemClock.elapsedRealtime()+120000;
    }
    public String getPin() { return pin; }
    public boolean awaitPairing() throws Exception {
        try {
            for(int attempt=0;attempt<3;attempt++) {
                long remaining=deadline-SystemClock.elapsedRealtime();
                if(closed||remaining<=0)return false;
                server.setSoTimeout((int)remaining);
                try(Socket socket=server.accept()) {
                    active=socket;
                    if(closed)return false;
                    String fingerprint=PairingConnection.exchange(socket,pin,true);
                    synchronized(this) {
                        if(closed||SystemClock.elapsedRealtime()>=deadline)return false;
                        store.save(fingerprint);
                        return true;
                    }
                } catch(SocketTimeoutException e) {
                    if(SystemClock.elapsedRealtime()>=deadline)return false;
                } catch(Exception e) {
                    if(closed)return false;
                } finally {active=null;}
            }
            return false;
        } finally {close();}
    }
    @Override public synchronized void close() {
        closed=true;
        try{server.close();}catch(Exception ignored){}
        try{if(active!=null)active.close();}catch(Exception ignored){}
    }
}
