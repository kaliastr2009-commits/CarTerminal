package com.carterminal.server;
import android.content.Context;
import android.os.PowerManager;
public final class ScreenPower implements AutoCloseable {
 private final PowerManager.WakeLock lock;
 @SuppressWarnings("deprecation")
 public ScreenPower(Context c){
  lock=c.getSystemService(PowerManager.class).newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP,"CarTerminal:screen");
  lock.setReferenceCounted(false);
 }
 public void update(boolean powered,int percent,float temperature){
  boolean safe=powered && (temperature < 45f) && (temperature > -10f);
  if(safe){if(!lock.isHeld())lock.acquire(120000L);}
  else close();
 }
 public void close(){if(lock.isHeld())lock.release();}
}
