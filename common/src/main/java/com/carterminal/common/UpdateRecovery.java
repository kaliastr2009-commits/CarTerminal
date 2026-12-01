package com.carterminal.common;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import java.io.File;
public final class UpdateRecovery {
    public enum State {IDLE,READY,INSTALLING,INSTALLED,RETRY_REQUIRED}
    public static State recover(Context context,String apkName)throws Exception{
        if(!"server.apk".equals(apkName)&&!"client.apk".equals(apkName))throw new IllegalArgumentException("Invalid APK name");
        SharedPreferences prefs=context.getSharedPreferences("update_state",Context.MODE_PRIVATE);
        long target=prefs.getLong("target_version",0);
        long installed=UpdateVerifier.installedVersion(context);
        if(target<=0)return State.IDLE;
        if(installed>=target)return State.INSTALLED;
        PackageInstaller installer=context.getPackageManager().getPackageInstaller();
        for(PackageInstaller.SessionInfo session:installer.getMySessions()){
            if(context.getPackageName().equals(session.getAppPackageName())&&session.isSealed())return State.INSTALLING;
        }
        File apk=new File(context.getFilesDir(),"updates/"+apkName);
        if(!apk.isFile())return State.RETRY_REQUIRED;
        try{
            if(UpdateVerifier.verify(context,apk)!=target)return State.RETRY_REQUIRED;
            return State.READY;
        }catch(Exception e){return State.RETRY_REQUIRED;}
    }
}
