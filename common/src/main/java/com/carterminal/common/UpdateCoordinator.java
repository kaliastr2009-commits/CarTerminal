package com.carterminal.common;
import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;
import java.io.File;
import java.io.IOException;
public final class UpdateCoordinator {
    private final Context context;
    private final UpdateManager manager;
    private final SharedPreferences state;
    public interface Listener {
        void onStatus(String message);
        void onProgress(int percent);
    }
    public UpdateCoordinator(Context context){
        this.context=context.getApplicationContext();
        manager=new UpdateManager(this.context);
        state=this.context.getSharedPreferences("update_state",Context.MODE_PRIVATE);
    }
    public synchronized boolean prepare(String fingerprint,Listener listener)throws Exception{
        listener.onStatus("Проверка обновлений");
        JSONObject release=ReleaseChecker.check();
        JSONObject manifest=UpdateManifest.load(release);
        long terminalVersion;
        try(UpdateServer server=new UpdateServer(fingerprint)){terminalVersion=server.queryVersion();}
        boolean available=manager.prepare(release,manifest,terminalVersion,listener::onProgress);
        listener.onStatus(available?"Обновление подготовлено":"Установлена последняя версия");
        return available;
    }
    public synchronized boolean update(String fingerprint,boolean installationAllowed,Listener listener)throws Exception{
        if(!installationAllowed)return false;
        long target=state.getLong("target_version",0);
        if(target<=0)throw new IOException("No prepared update");
        File directory=new File(context.getFilesDir(),"updates");
        try(UpdateServer server=new UpdateServer(fingerprint)){
            long terminalVersion=server.queryVersion();
            if(terminalVersion>target)throw new SecurityException("Downgrade blocked");
            if(terminalVersion<target){
                long now=System.currentTimeMillis();
                long previous=state.getLong("terminal_attempt_time",0);
                int attempts=state.getLong("terminal_attempt_target",0)==target?state.getInt("terminal_attempts",0):0;
                if(attempts>=3){listener.onStatus("Лимит передач исчерпан; проверьте установку на магнитоле");return false;}
                if(attempts==0||now<previous||now-previous>=300000L){
                    if(!state.edit().putLong("terminal_attempt_target",target).putLong("terminal_attempt_time",now).putInt("terminal_attempts",attempts+1).commit())throw new IOException("Cannot save retry state");
                    listener.onStatus("Передача обновления на магнитолу");
                    server.sendUpdate(new File(directory,"client.apk"));
                    saveStage("terminal_sent");
                }
                listener.onStatus("Ожидание установки на магнитоле");
                return false;
            }
        }
        if(!"phone_installing".equals(state.getString("stage","")))saveStage("terminal_confirmed");
        long installed=UpdateVerifier.installedVersion(context);
        if(installed>target)throw new SecurityException("Downgrade blocked");
        if(installed==target){
            saveStage("complete");listener.onStatus("Обновление завершено");return true;
        }
        File phoneApk=new File(directory,"server.apk");
        if(UpdateVerifier.verify(context,phoneApk)!=target)throw new SecurityException("Version mismatch");
        if(UpdateInstaller.hasPendingSession(context)){listener.onStatus("Ожидание завершения установки телефона");return false;}
        if("phone_installing".equals(state.getString("stage",""))){listener.onStatus("failed".equals(state.getString("local_install_state",""))?"Установка отменена или завершилась ошибкой. Подтвердите повторную попытку.":"Проверьте результат установки телефона");return false;}
        listener.onStatus("Обновление телефона");
        saveStage("phone_installing");
        try{UpdateInstaller.install(context,phoneApk);}
        catch(Exception e){saveStage("terminal_confirmed");throw e;}
        return false;
    }
    public synchronized void resetAttempts()throws IOException{
        if(UpdateInstaller.hasPendingSession(context))throw new IOException("Установка ещё выполняется");
        SharedPreferences.Editor edit=state.edit().remove("terminal_attempts").remove("terminal_attempt_time").remove("terminal_attempt_target");
        if("phone_installing".equals(state.getString("stage","")))edit.putString("stage","terminal_confirmed");
        if(!edit.commit())throw new IOException("Cannot reset update attempts");
    }
    private void saveStage(String stage)throws IOException{
        if(!state.edit().putString("stage",stage).commit())throw new IOException("Cannot save update state");
    }
}
