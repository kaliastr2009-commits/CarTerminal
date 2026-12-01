package com.carterminal.server;
import android.content.Context;
import android.os.*;
public final class ScreenPower implements AutoCloseable {
 private final PowerManager.WakeLock lock, cpu;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private boolean safe;
 private final Runnable renew=new Runnable(){public void run(){if(!safe)return;cpu.acquire(120000L);lock.acquire(120000L);handler.postDelayed(this,60000L);}};
 @SuppressWarnings("deprecation")
 public ScreenPower(Context c){lock=c.getSystemService(PowerManager.class).newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK|PowerManager.ACQUIRE_CAUSES_WAKEUP,"CarTerminal:screen");lock.setReferenceCounted(false);cpu=c.getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"CarTerminal:cpu");cpu.setReferenceCounted(false);}
 public void update(boolean powered,int percent,float temperature){boolean next=powered&&temperature<45f&&temperature> -10f;if(next==safe)return;safe=next;if(safe)renew.run();else close();}
 public void close(){safe=false;handler.removeCallbacks(renew);if(lock.isHeld())lock.release();if(cpu.isHeld())cpu.release();}
}
