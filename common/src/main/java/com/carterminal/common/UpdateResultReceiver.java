package com.carterminal.common;
import android.content.*;
import android.content.pm.PackageInstaller;
public final class UpdateResultReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if(!(context.getPackageName()+".UPDATE_RESULT").equals(intent.getAction()))return;
        int status=intent.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
        context.getSharedPreferences("update_state",Context.MODE_PRIVATE).edit()
            .putInt("install_status",status)
            .putString("install_message",intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)).apply();
        if(status==PackageInstaller.STATUS_PENDING_USER_ACTION){
            Intent confirmation=intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if(confirmation!=null){
                confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try{context.startActivity(confirmation);}catch(RuntimeException ignored){}
            }
        }
    }
}
