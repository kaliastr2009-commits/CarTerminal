package com.carterminal.server;
import android.app.*;
import android.content.*;
import android.os.IBinder;
import com.carterminal.common.CarLog;
public final class CarModeService extends Service {
 private PowerMonitor monitor;
 private ScreenPower screen;
 private HotspotController hotspot;
 public IBinder onBind(Intent i){return null;}
 public int onStartCommand(Intent i,int flags,int id){
  if(!new CarSettings(this).enabled()){stopSelf();return START_NOT_STICKY;}
  NotificationManager nm=getSystemService(NotificationManager.class);
  nm.createNotificationChannel(new NotificationChannel("car_mode","Автомобильный режим",NotificationManager.IMPORTANCE_LOW));
  PendingIntent open=PendingIntent.getActivity(this,41,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  startForeground(41,new Notification.Builder(this,"car_mode").setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("CarTerminal ACC").setContentIntent(open).build());
  if(monitor!=null)monitor.close();
  if(screen!=null)screen.close();
  if(hotspot!=null)hotspot.close();
  screen=new ScreenPower(this);hotspot=new HotspotController(this);
  monitor=new PowerMonitor(this,new CarSettings(this).delay(),new PowerMonitor.Listener(){
   private boolean wasPowered;
   public void onBattery(boolean powered,int percent,float temperature){
    screen.update(powered,percent,temperature);
    if(!powered)hotspot.close();
    if(powered&&!wasPowered&&temperature<45f&&temperature> -10f){
     CarLog.add(CarModeService.this,"ACC: power restored");
     hotspot.start();
    }
    wasPowered=powered;
   }
   public void onAccChanged(boolean active){CarLog.add(CarModeService.this,active?"ACC active":"ACC parked");}
  });monitor.start();
  return START_STICKY;
 }
 public void onDestroy(){if(monitor!=null)monitor.close();if(screen!=null)screen.close();if(hotspot!=null)hotspot.close();super.onDestroy();}
}
