package com.carterminal.common;
import android.content.Context;
import java.util.concurrent.*;
public final class TerminalUpdateWorker implements AutoCloseable {
    private final Context context;
    private final UpdateEndpoint endpoint;
    private final ScheduledExecutorService executor=Executors.newSingleThreadScheduledExecutor();
    private ScheduledFuture<?> task;
    public TerminalUpdateWorker(Context context){this.context=context.getApplicationContext();endpoint=new UpdateEndpoint(this.context);}
    public synchronized void start(){
        if(executor.isShutdown()||task!=null)return;
        task=executor.scheduleWithFixedDelay(this::exchange,0,3,TimeUnit.SECONDS);
    }
    private void exchange(){
        PairingStore store=new PairingStore(context);
        if(!store.isPaired())return;
        try{
            String pin=store.getFingerprint();
            String host=UpdateDiscovery.findPhone(context,pin);
            if(host==null)host=Discovery.findPhone(context);
            if(host==null)return;
            try{endpoint.reportVersion(host,pin);}catch(Exception ignored){}
            if(Thread.currentThread().isInterrupted()||executor.isShutdown())return;
            try{endpoint.receiveUpdate(host,pin);}catch(Exception ignored){}
        }catch(Exception e){android.util.Log.w("CarTerminal","Update exchange failed",e);}
    }
    public synchronized void close(){if(task!=null)task.cancel(true);executor.shutdownNow();}
}
