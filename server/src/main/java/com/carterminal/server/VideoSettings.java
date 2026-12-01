package com.carterminal.server;
import android.content.Context;
public final class VideoSettings {
    private final Context context;
    public static final String[] LABELS={"Экономичный — 960 px / 20 FPS","Стандартный — 1280 px / 24 FPS","Плавный — 1280 px / 30 FPS"};
    public VideoSettings(Context c){context=c;}
    public int preset(){return Math.max(0,Math.min(2,context.getSharedPreferences("video_settings",0).getInt("preset",1)));}
    public void save(int p){context.getSharedPreferences("video_settings",0).edit().putInt("preset",Math.max(0,Math.min(2,p))).apply();}
    public int maxEdge(){return preset()==0?960:1280;}
    public int fps(){return new int[]{20,24,30}[preset()];}
    public int bitrate(){return new int[]{1500000,2500000,3500000}[preset()];}
}
