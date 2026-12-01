package com.carterminal.server;
import android.content.Context;
import android.net.wifi.WifiManager;
public final class HotspotState {
 public enum State { ON, OFF, TRANSITION, UNKNOWN }
 private HotspotState(){}
 public static State read(Context context){
  try{
   WifiManager wifi=context.getApplicationContext().getSystemService(WifiManager.class);
   if(wifi==null)return State.UNKNOWN;
   Object value=wifi.getClass().getMethod("getWifiApState").invoke(wifi);
   if(!(value instanceof Integer))return State.UNKNOWN;
   switch((Integer)value){
    case 13:return State.ON;
    case 11:return State.OFF;
    case 10:case 12:return State.TRANSITION;
    default:return State.UNKNOWN;
   }
  }catch(Exception e){return State.UNKNOWN;}
 }
}
