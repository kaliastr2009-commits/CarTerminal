package com.carterminal.common;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import java.io.*;
public final class UpdateInstaller {
    public static boolean canInstall(Context context){
        return context.getPackageManager().canRequestPackageInstalls();
    }
    public static boolean hasPendingSession(Context context){
        for(PackageInstaller.SessionInfo info:context.getPackageManager().getPackageInstaller().getMySessions()){
            if(context.getPackageName().equals(info.getAppPackageName()))return true;
        }
        return false;
    }
    public static synchronized int install(Context context,File apk)throws Exception{
        if(hasPendingSession(context))throw new IOException("Установка уже ожидает завершения");
        UpdateVerifier.verify(context,apk);
        if(!canInstall(context))throw new SecurityException("Разрешите установку обновлений");
        PackageInstaller installer=context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(context.getPackageName());params.setSize(apk.length());
        int sessionId=installer.createSession(params);
        boolean committed=false;
        try(PackageInstaller.Session session=installer.openSession(sessionId)){
            try(InputStream in=new FileInputStream(apk);OutputStream out=session.openWrite("base.apk",0,apk.length())){
                byte[] buffer=new byte[32768];int count;
                while((count=in.read(buffer))!=-1)out.write(buffer,0,count);
                session.fsync(out);
            }
            Intent result=new Intent(context,UpdateResultReceiver.class);
            result.setAction(context.getPackageName()+".UPDATE_RESULT");
            int flags=PendingIntent.FLAG_UPDATE_CURRENT;
            if(Build.VERSION.SDK_INT>=31)flags|=PendingIntent.FLAG_MUTABLE;
            PendingIntent callback=PendingIntent.getBroadcast(context,sessionId,result,flags);
            if(!context.getSharedPreferences("update_state",Context.MODE_PRIVATE).edit().putString("local_install_state","installing").putInt("install_session_id",sessionId).commit())throw new IOException("Cannot persist install session");
            session.commit(callback.getIntentSender());committed=true;return sessionId;
        }finally{if(!committed)installer.abandonSession(sessionId);}
    }
}
