package com.carterminal.server;
import android.content.*;
public final class CarSettings {
 private final SharedPreferences p;
 public CarSettings(Context c){p=c.getSharedPreferences("car_mode",Context.MODE_PRIVATE);}
 public boolean enabled(){return p.getBoolean("enabled",false);}
 public int delay(){return Math.max(10,Math.min(300,p.getInt("delay",60)));}
 public void save(boolean enabled,int delay){p.edit().putBoolean("enabled",enabled).putInt("delay",Math.max(10,Math.min(300,delay))).apply();}
}
