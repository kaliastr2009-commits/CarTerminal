package com.carterminal.client;
import android.app.*;
import android.content.*;
import com.carterminal.common.*;
public final class BootReceiver extends BroadcastReceiver {
 public void onReceive(Context c,Intent i){
  if(!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())||!new PairingStore(c).isPaired())return;
  CarLog.add(c,"Boot completed");
  NotificationManager n=c.getSystemService(NotificationManager.class);
  n.createNotificationChannel(new NotificationChannel("boot","CarTerminal",NotificationManager.IMPORTANCE_DEFAULT));
  PendingIntent open=PendingIntent.getActivity(c,0,new Intent(c,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  n.notify(31,new Notification.Builder(c,"boot").setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("CarTerminal готов").setContentText("Нажмите для подключения к Redmi").setContentIntent(open).setAutoCancel(true).build());
 }
}
