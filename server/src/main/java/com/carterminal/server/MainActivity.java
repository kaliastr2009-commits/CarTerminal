package com.carterminal.server;
import android.app.*;
import android.os.*;
import android.content.*;
import android.media.projection.*;
import android.widget.*;
import android.provider.Settings;
import com.carterminal.common.*;
public class MainActivity extends Activity {
    private PairingServer pairing;
    private PairingStore store;
    private TextView status;
    private Button start;
    private UpdateScheduler updateScheduler;
    private UpdateCoordinator updateCoordinator;
    private TextView updateStatus;
    private ProgressBar updateProgress;
    private volatile boolean updateApproved,retryRequested;
    private void refresh() {
        status.setText(store.isPaired()?"Магнитола сопряжена":"Магнитола не сопряжена");
        start.setEnabled(store.isPaired()&&!updateApproved);
    }
    public void onCreate(Bundle b) {
        super.onCreate(b);
        store=new PairingStore(this);
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(1); l.setPadding(20,12,20,12);
        ScrollView sc=new ScrollView(this); sc.addView(l); setContentView(sc);
        status=new TextView(this); status.setTextSize(24); l.addView(status);
        Button pair=new Button(this); pair.setText("Сопряжение"); l.addView(pair);
        pair.setOnClickListener(v->startPairing());
        Button reset=new Button(this); reset.setText("Сбросить сопряжение"); l.addView(reset);
        reset.setOnClickListener(v->{if(updateApproved)return;stopPairing();stopService(new Intent(this,Capture.class));store.reset();refresh();});
        Button a=new Button(this); a.setText("Разрешить управление"); l.addView(a);
        a.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        start=new Button(this); start.setText("Начать трансляцию"); l.addView(start);
        start.setOnClickListener(v->{if(store.isPaired()&&pairing==null&&!updateApproved)startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),1);});
        Button stop=new Button(this); stop.setText("Остановить трансляцию"); l.addView(stop);
        stop.setOnClickListener(v->stopService(new Intent(this,Capture.class)));
        Button resume=new Button(this);resume.setText("Восстановить трансляцию");l.addView(resume);
        resume.setOnClickListener(v->{if(store.isPaired()&&!updateApproved&&pairing==null)startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),1);});
        initUpdates(l);
        refresh();
    }
    private void initUpdates(LinearLayout layout){
        updateCoordinator=new UpdateCoordinator(this);
        updateStatus=new TextView(this);updateStatus.setText("Автообновление");layout.addView(updateStatus);
        updateProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        updateProgress.setMax(100);layout.addView(updateProgress);
        UpdateCoordinator.Listener listener=new UpdateCoordinator.Listener(){
            public void onStatus(String message){runOnUiThread(()->{if(!isDestroyed())updateStatus.setText(message);});}
            public void onProgress(int percent){runOnUiThread(()->{if(!isDestroyed())updateProgress.setProgress(percent);});}
        };
        updateScheduler=new UpdateScheduler(()->{
            runUpdateCycle(listener);
        },error->listener.onStatus("Обновление отложено: "+error.getMessage()));
        Button check=new Button(this);check.setText("Проверить обновления");layout.addView(check);
        check.setOnClickListener(v->updateScheduler.checkNow());
        Button install=new Button(this);install.setText("Обновить устройства / повторить");layout.addView(install);
        install.setOnClickListener(v->{
            if(!store.isPaired()||pairing!=null||updateApproved||updateScheduler.isRunning())return;
            if(getSharedPreferences("update_state",MODE_PRIVATE).getLong("target_version",0)<=0){updateStatus.setText("Сначала проверьте обновления");return;}
            if(!UpdateInstaller.canInstall(this)){
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,android.net.Uri.parse("package:"+getPackageName())));return;
            }
            new AlertDialog.Builder(this).setTitle("Обновление устройств")
                .setMessage("Убедитесь, что автомобиль припаркован. Трансляция будет остановлена.")
                .setNegativeButton("Отмена",null).setPositiveButton("Обновить",(dialog,which)->{
                    if(!store.isPaired()||pairing!=null)return;
                    getSharedPreferences("update_state",MODE_PRIVATE).edit().putBoolean("resume_capture",true).apply();
                    stopService(new Intent(this,Capture.class));updateApproved=true;retryRequested=true;start.setEnabled(false);updateScheduler.setFastMode(true);
                }).show();
        });
        Button cancel=new Button(this);cancel.setText("Отменить дальнейшее обновление");layout.addView(cancel);
        cancel.setOnClickListener(v->{updateApproved=false;retryRequested=false;updateScheduler.setFastMode(false);updateStatus.setText("Дальнейшее обновление отменено; текущая операция может завершиться");refresh();});
        updateScheduler.start();
    }
    private void runUpdateCycle(UpdateCoordinator.Listener listener)throws Exception{
        if(!store.isPaired())return;
        String fingerprint=store.getFingerprint();
        if(updateApproved){
            if(retryRequested){updateCoordinator.resetAttempts();retryRequested=false;}
            if(updateCoordinator.update(fingerprint,true,listener)){
                updateApproved=false;updateScheduler.setFastMode(false);runOnUiThread(()->{if(!isDestroyed())refresh();});
            }
        }else updateCoordinator.prepare(fingerprint,listener);
    }
    private void startPairing() {
        if(updateApproved)return;
        stopPairing();
        stopService(new Intent(this,Capture.class));
        start.setEnabled(false);
        try {
            PairingServer server=new PairingServer(this); pairing=server;
            status.setText("Введите код на магнитоле:\n\n"+server.getPin()+"\n\nКод действует 2 минуты");
            new Thread(()->{
                boolean success;
                try{success=server.awaitPairing();}catch(Exception e){success=false;}
                final boolean paired=success;
                runOnUiThread(()->{
                    if(pairing!=server)return;
                    pairing=null; refresh();
                    if(!paired)status.setText("Сопряжение не выполнено");
                });
            }).start();
        }catch(Exception e){refresh();status.setText("Ошибка: "+e.getMessage());}
    }
    private void stopPairing(){if(pairing!=null){pairing.close();pairing=null;}}
    protected void onActivityResult(int r,int c,Intent d){
        super.onActivityResult(r,c,d);
        if(r==1&&c==RESULT_OK&&d!=null&&store.isPaired()&&!updateApproved){
            getSharedPreferences("update_state",MODE_PRIVATE).edit().remove("resume_capture").apply();
            startForegroundService(new Intent(this,Capture.class).putExtra("result",d).putExtra("pin",store.getFingerprint()));}
    }
protected void onResume(){super.onResume();new Thread(()->{String message=UpdateStatus.describe(this,"server.apk");runOnUiThread(()->{if(!isDestroyed()&&updateStatus!=null&&!updateApproved&&(updateScheduler==null||!updateScheduler.isRunning()))updateStatus.setText(message);});}).start();}
        protected void onDestroy(){if(updateScheduler!=null)updateScheduler.close();stopPairing();super.onDestroy();}
}
