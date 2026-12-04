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
    private UpdateDiscovery.Publisher updateDiscoveryPublisher;
    private UpdateCoordinator updateCoordinator;
    private TextView updateStatus;
    private ProgressBar updateProgress;
    private volatile boolean updateApproved,retryRequested;
    private void refresh() {
        status.setText(store.isPaired()?"Магнитола сопряжена":"Магнитола не сопряжена");
        start.setEnabled(store.isPaired()&&!updateApproved);
        if (store.isPaired()) {
            if (updateDiscoveryPublisher == null) updateDiscoveryPublisher = new UpdateDiscovery.Publisher(this);
            updateDiscoveryPublisher.start(store.getFingerprint());
        } else if (updateDiscoveryPublisher != null) {
            updateDiscoveryPublisher.close(); updateDiscoveryPublisher = null;
        }
    }
    public void onCreate(Bundle b) {
        super.onCreate(b);CarLog.installCrashHandler(this);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        store=new PairingStore(this);
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(1); l.setPadding(20,12,20,12);
        ScrollView sc=new ScrollView(this); sc.addView(l); setContentView(sc);
        status=new TextView(this); status.setTextSize(24); l.addView(status);
        TextView buildInfo=new TextView(this); buildInfo.setText("CarTerminal "+BuildConfig.VERSION_NAME+" · сборка "+BuildConfig.VERSION_CODE); l.addView(buildInfo);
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
        TextView orientation=new TextView(this);orientation.setText("Ориентация телефона управляется Android. Включите автоповорот, чтобы штатный рабочий стол и приложения поворачивались вместе с экраном.");l.addView(orientation);
        Button quality=new Button(this);quality.setText("Качество трансляции");l.addView(quality);
        quality.setOnClickListener(v->{VideoSettings settings=new VideoSettings(this);new AlertDialog.Builder(this).setTitle("Качество изображения").setSingleChoiceItems(VideoSettings.LABELS,settings.preset(),(dialog,which)->{settings.save(which);dialog.dismiss();Toast.makeText(this,"Применится при следующем подключении",Toast.LENGTH_LONG).show();}).setNegativeButton("Отмена",null).show();});
        Button batteryPolicy=new Button(this);batteryPolicy.setText("Защита от энергосбережения");l.addView(batteryPolicy);
        batteryPolicy.setOnClickListener(v->{
            PowerManager pm=getSystemService(PowerManager.class);
            new AlertDialog.Builder(this).setTitle("Работа без сна").setMessage((pm.isIgnoringBatteryOptimizations(getPackageName())?"Исключение Android включено.":"Исключение Android не включено.")+" В MIUI дополнительно выберите для CarTerminal режим Без ограничений.").setPositiveButton("Настройки",(d,w)->{
                try{startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));}catch(ActivityNotFoundException e){startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName())));}
            }).setNegativeButton("Закрыть",null).show();
        });
        initCarMode(l);
        initUpdates(l);
        refresh();
    }
    private PowerMonitor carMonitor;
    private volatile boolean carParked;
    private void initCarMode(LinearLayout layout){
        CarSettings settings=new CarSettings(this);
        Switch enabled=new Switch(this);enabled.setText("Автомобильный режим ACC");enabled.setChecked(settings.enabled());layout.addView(enabled);
        EditText delay=new EditText(this);delay.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);delay.setText(""+settings.delay());delay.setHint("Задержка сна, секунды");layout.addView(delay);
        TextView battery=new TextView(this);layout.addView(battery);
        Button save=new Button(this);save.setText("Сохранить настройки ACC");layout.addView(save);
        save.setOnClickListener(v->{try{int n=Integer.parseInt(delay.getText().toString());if(n<10||n>300){delay.setError("10–300 секунд");return;}settings.save(enabled.isChecked(),n);startCarMonitor(battery);Toast.makeText(this,"Настройки сохранены. Перезапустите трансляцию.",Toast.LENGTH_LONG).show();}catch(NumberFormatException e){delay.setError("Введите число");}});
        Button wifi=new Button(this);wifi.setText("Настроить точку доступа Wi-Fi");layout.addView(wifi);
        wifi.setOnClickListener(v->{try{startActivity(new Intent("android.settings.TETHER_SETTINGS"));}catch(ActivityNotFoundException e){startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS));}});
        Button log=new Button(this);log.setText("Диагностический журнал");layout.addView(log);
        log.setOnClickListener(v->{TextView t=new TextView(this);t.setText(CarLog.read(this));ScrollView sc=new ScrollView(this);sc.addView(t);new AlertDialog.Builder(this).setTitle("События CarTerminal").setView(sc).setPositiveButton("Закрыть",null).show();});
        Button exportLog=new Button(this);exportLog.setText("Экспорт диагностического журнала");layout.addView(exportLog);exportLog.setOnClickListener(v->shareDiagnosticLog());
        startCarMonitor(battery);
    }
    private void shareDiagnosticLog(){try{android.net.Uri uri=DiagnosticLogProvider.getUri(this);Intent send=new Intent(Intent.ACTION_SEND);send.setType("text/plain");send.putExtra(Intent.EXTRA_SUBJECT,"CarTerminal diagnostics");send.putExtra(Intent.EXTRA_TEXT,"Ограниченный журнал CarTerminal; IP и отпечатки очищены.");send.putExtra(Intent.EXTRA_STREAM,uri);send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(send,"Отправить журнал"));}catch(Exception error){Toast.makeText(this,"Не удалось подготовить журнал: "+error.getMessage(),Toast.LENGTH_LONG).show();}}
    private void startCarMonitor(TextView battery){
        if(carMonitor!=null)carMonitor.close();
        CarSettings settings=new CarSettings(this);carParked=false;
        Intent carService=new Intent(this,CarModeService.class);
        if(settings.enabled())startForegroundService(carService);else stopService(carService);
        carMonitor=new PowerMonitor(this,settings.delay(),new PowerMonitor.Listener(){
            public void onBattery(boolean powered,int percent,float temperature){battery.setText((powered?"ACC: питание есть":"ACC: питание отсутствует")+" / "+percent+"% / "+temperature+" °C");}
            public void onAccChanged(boolean active){carParked=settings.enabled()&&!active;CarLog.add(MainActivity.this,active?"Power connected":"Power disconnected");if(active&&updateScheduler!=null)updateScheduler.checkNow();}
        });carMonitor.start();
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
        if(!store.isPaired()||carParked)return;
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
        protected void onDestroy(){
        if(updateDiscoveryPublisher!=null){updateDiscoveryPublisher.close();updateDiscoveryPublisher=null;}if(carMonitor!=null)carMonitor.close();if(updateScheduler!=null)updateScheduler.close();stopPairing();super.onDestroy();}
}
