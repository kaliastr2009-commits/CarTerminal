package com.carterminal.common;
import android.content.Context;
import org.json.JSONObject;
import java.io.File;
public final class UpdateManager {
    public static final long CHECK_INTERVAL=30L*60*1000;
    private final Context context;
    public UpdateManager(Context context){this.context=context.getApplicationContext();}
    public synchronized boolean prepare(JSONObject release,JSONObject manifest,long terminalVersion,UpdateDownloader.Progress progress)throws Exception{
        long targetVersion=manifest.getLong("versionCode");
        long phoneVersion=UpdateVerifier.installedVersion(context);
        if(targetVersion<phoneVersion||targetVersion<terminalVersion)throw new SecurityException("Downgrade blocked");
        if(targetVersion==phoneVersion&&targetVersion==terminalVersion)return false;
        File directory=new File(context.getFilesDir(),"updates");
        if(!directory.exists()&&!directory.mkdirs())throw new java.io.IOException("Storage unavailable");
        if(targetVersion>phoneVersion){
            File phone=new File(directory,"server.apk");
            download(release,manifest,"CarTerminal-Server.apk",phone,progress);
            if(UpdateVerifier.verify(context,phone)!=targetVersion)throw new SecurityException("Version mismatch");
        }
        if(targetVersion>terminalVersion){
            download(release,manifest,"CarTerminal-Client.apk",new File(directory,"client.apk"),progress);
        }
        if(!context.getSharedPreferences("update_state",Context.MODE_PRIVATE).edit().putLong("target_version",targetVersion).putString("stage","prepared").commit())throw new java.io.IOException("Cannot persist update state");
        return true;
    }
    private void download(JSONObject release,JSONObject manifest,String name,File destination,UpdateDownloader.Progress progress)throws Exception{
        JSONObject asset=manifest.getJSONObject("files").getJSONObject(name);
        UpdateDownloader.download(ReleaseChecker.findAsset(release,name),destination,asset.getString("sha256"),asset.getLong("size"),progress);
    }
}
