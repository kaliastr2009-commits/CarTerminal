package com.carterminal.common;
import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
public final class CarLog {
 public static synchronized void add(Context c,String event){
  File f=new File(c.getFilesDir(),"car-events.log");
  try{
   if(f.length()>65536){File old=new File(c.getFilesDir(),"car-events.old");old.delete();if(!f.renameTo(old))return;}
   try(FileOutputStream o=new FileOutputStream(f,true)){
    o.write((System.currentTimeMillis()+" "+event.replace('\n',' ').replace('\r',' ')+"\n").getBytes(StandardCharsets.UTF_8));
   }
  }catch(IOException ignored){}
 }
 public static synchronized String read(Context c){
  File f=new File(c.getFilesDir(),"car-events.log");
  if(!f.isFile())return "Нет событий";
  try(FileInputStream in=new FileInputStream(f);ByteArrayOutputStream out=new ByteArrayOutputStream()){
   byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1&&out.size()<70000)out.write(b,0,n);
   return new String(out.toByteArray(),StandardCharsets.UTF_8);
  }catch(IOException e){return "Журнал недоступен";}
 }
}
