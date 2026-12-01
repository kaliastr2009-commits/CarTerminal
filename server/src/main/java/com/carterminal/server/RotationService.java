package com.carterminal.server;
import android.app.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.graphics.PixelFormat;
public class RotationService extends Service {
 private WindowManager wm;
 private View overlay;
 public IBinder onBind(Intent i){return null;}
 public int onStartCommand(Intent i,int flags,int id){
  if(!Settings.canDrawOverlays(this)){stopSelf();return START_NOT_STICKY;}
  NotificationManager nm=getSystemService(NotificationManager.class);
  nm.createNotificationChannel(new NotificationChannel("rotation","Ориентация CarTerminal",NotificationManager.IMPORTANCE_LOW));
  startForeground(43,new Notification.Builder(this,"rotation").setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("CarTerminal: горизонтальный режим").setOngoing(true).build());
  if(overlay==null)try{
   wm=getSystemService(WindowManager.class);
   WindowManager.LayoutParams p=new WindowManager.LayoutParams(1,1,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,PixelFormat.TRANSLUCENT);
   p.screenOrientation=android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
   p.gravity=Gravity.TOP|Gravity.LEFT;
   p.alpha=0.1f;
   View v=new View(this);wm.addView(v,p);overlay=v;com.carterminal.common.CarLog.add(this,"Landscape overlay enabled");
  }catch(Exception e){CarLogFailure(e);stopSelf();}
  return START_NOT_STICKY;
 }
 private void CarLogFailure(Exception e){com.carterminal.common.CarLog.add(this,"Rotation overlay: "+e);}
 public void onDestroy(){if(overlay!=null&&wm!=null)try{wm.removeView(overlay);}catch(Exception ignored){}overlay=null;stopForeground(true);super.onDestroy();}
}
