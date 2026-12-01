package com.carterminal.common;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
public final class UpdateScheduler implements AutoCloseable {
    private static final long INTERVAL=30;
    private static final long RETRY=5;
    public interface Task {void run()throws Exception;}
    public interface ErrorListener {void onError(Exception error);}
    private final ScheduledExecutorService executor=Executors.newSingleThreadScheduledExecutor();
    private final AtomicBoolean running=new AtomicBoolean(false);
    private final Task task;
    private final ErrorListener errors;
    private ScheduledFuture<?> pending;
    private boolean started,closed;
    private volatile boolean fastMode;
    public synchronized void setFastMode(boolean enabled){fastMode=enabled;checkNow();}
    public UpdateScheduler(Task task,ErrorListener errors){this.task=task;this.errors=errors;}
    public synchronized void start(){if(closed||started)return;started=true;schedule(0);}
    public synchronized void checkNow(){
        if(closed||running.get())return;
        started=true;if(pending!=null)pending.cancel(false);schedule(0);
    }
    private synchronized void schedule(long minutes){
        if(closed||!started)return;
        pending=executor.schedule(this::execute,fastMode&&minutes>0?10:minutes*60,TimeUnit.SECONDS);
    }
    private void execute(){
        synchronized(this){if(closed||!started||!running.compareAndSet(false,true))return;}
        long next=INTERVAL;
        try{task.run();}
        catch(Exception e){next=RETRY;if(errors!=null)errors.onError(e);}
        finally{synchronized(this){running.set(false);schedule(next);}}
    }
    public boolean isRunning(){return running.get();}
    @Override public synchronized void close(){
        closed=true;started=false;if(pending!=null)pending.cancel(true);executor.shutdownNow();
    }
}
