package com.carterminal.server;
import android.app.*;
import android.content.*;
import com.carterminal.common.CarLog;
public final class BootReceiver extends BroadcastReceiver {
 public void onReceive(Context c,Intent i){
  if(!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())||!new CarSettings(c).enabled())return;
  CarLog.add(c,"Redmi boot completed; capture authorization required");
  NotificationManager n=c.getSystemService(NotificationManager.class);
  n.createNotificationChannel(new NotificationChannel("recovery","CarTerminal recovery",NotificationManager.IMPORTANCE_HIGH));
  PendingIntent open=PendingIntent.getActivity(c,32,new Intent(c,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  n.notify(32,new Notification.Builder(c,"recovery").setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("CarTerminal: восстановление").setContentText("Откройте приложение для восстановления трансляции").setContentIntent(open).setAutoCancel(true).build());
 }
}
