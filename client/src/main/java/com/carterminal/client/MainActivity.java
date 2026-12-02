package com.carterminal.client;
import android.app.*;
import android.content.Intent;import android.os.*;import android.view.*;import android.widget.*;import android.media.*;import android.graphics.RectF;import java.io.*;import java.net.*;import java.nio.*;import java.util.concurrent.*;import java.util.*;import javax.net.ssl.*;import com.carterminal.common.*;
public class MainActivity extends Activity {
 private TerminalUpdateWorker updateWorker;
 private volatile long lastPacketAt;
 private final Handler reconnectHandler=new Handler(Looper.getMainLooper());
 private boolean autoConnect=true;
 private final Runnable reconnect=new Runnable(){public void run(){if(isFinishing()||isDestroyed())return;if(autoConnect&&!videoMode&&!pairingBusy&&!installingUpdate&&pairingClient.isPaired()&&pairingClient.getPhoneAddress()!=null)connectSaved();reconnectHandler.postDelayed(this,3000);}};
 EditText pin; boolean pairingBusy; boolean videoMode; PairingClient pairingClient;TextView status;FrameLayout root,canvas;SurfaceView video;volatile java.net.Socket socket;volatile DataOutputStream out;volatile boolean running;volatile int generation;Thread worker;ScheduledExecutorService tx;int vw,vh;long gestureStart;boolean gesture;final LinkedHashMap<Integer,InputStroke> touchStrokes=new LinkedHashMap<>();
 private volatile ScrcpySession scrcpySession;private volatile ScrcpyRecorder scrcpyRecorder;private volatile File lastRecording;private Button scrcpyExitButton,qualityButton;private final LinkedHashMap<Integer,float[]> scrcpyPointers=new LinkedHashMap<>();private volatile int scrcpyInputWidth,scrcpyInputHeight;
 private static final class InputStroke{final long downAt;long upAt=-1;final ArrayList<Float> points=new ArrayList<>();InputStroke(long time,float x,float y){downAt=time;sample(x,y);}void sample(float x,float y){int n=points.size();if(n>=TouchGesture.MAX_SAMPLES*2){points.set(n-2,x);points.set(n-1,y);}else{points.add(x);points.add(y);}}}
 public void onCreate(Bundle b){super.onCreate(b);CarLog.installCrashHandler(this);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);root=new FrameLayout(this);setContentView(root);pairingClient=new PairingClient(this);updateWorker=new TerminalUpdateWorker(this);updateWorker.start();setup();if(pairingClient.isPaired())connectSaved();}
 private void immersive(boolean enabled){getWindow().getDecorView().setSystemUiVisibility(enabled?(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE):0);}
 @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused)immersive(videoMode);}
 private int displayMode(){return Math.min(1,Math.max(0,getSharedPreferences("display",0).getInt("mode",0)));}
 void fitVideo(){if(!videoMode||canvas==null||video==null||vw<=0||vh<=0||canvas.getWidth()<=0||canvas.getHeight()<=0)return;VideoLayout.Size size=VideoLayout.compute(vw,vh,canvas.getWidth(),canvas.getHeight(),displayMode()==1);cancelTouch();video.setLayoutParams(new FrameLayout.LayoutParams(size.width,size.height,Gravity.CENTER));video.post(()->{if(videoMode&&video!=null)CarLog.add(this,displayInfo());});}
 String displayInfo(){android.util.DisplayMetrics m=new android.util.DisplayMetrics();getWindowManager().getDefaultDisplay().getRealMetrics(m);return "TEYES: "+m.widthPixels+" × "+m.heightPixels+" px / "+m.densityDpi+" dpi\nПоток Redmi: "+vw+" × "+vh+" px\nОкно: "+root.getWidth()+" × "+root.getHeight()+"\nОбласть вывода: "+(canvas==null?"—":canvas.getWidth()+" × "+canvas.getHeight())+"\nВидео: "+(video==null?"—":video.getWidth()+" × "+video.getHeight());}
 void chooseDisplay(){String fit=(displayMode()==0?"✓ ":"")+"Показать целиком (поля)";String crop=(displayMode()==1?"✓ ":"")+"Заполнить экран (обрезка краёв)";String[] actions={fit,crop,"Назад","Домой","Недавние приложения","Уведомления","Быстрые настройки","Громкость +","Громкость −","Вкл/выкл звук телефона","Ввести текст (не пароль)","Размеры и диагностика","Запись MP4 / отправка последней","Scrcpy — виртуальный экран"};new android.app.AlertDialog.Builder(this).setTitle("Управление телефоном").setItems(actions,(dialog,which)->{if(which==0||which==1){getSharedPreferences("display",0).edit().putInt("mode",which).apply();fitVideo();}else if(which==2)sendRemoteAction(RemoteControl.BACK);else if(which==3)sendRemoteAction(RemoteControl.HOME);else if(which==4)sendRemoteAction(RemoteControl.RECENTS);else if(which==5)sendRemoteAction(RemoteControl.NOTIFICATIONS);else if(which==6)sendRemoteAction(RemoteControl.QUICK_SETTINGS);else if(which==7)sendRemoteAction(RemoteControl.VOLUME_UP);else if(which==8)sendRemoteAction(RemoteControl.VOLUME_DOWN);else if(which==9)sendRemoteAction(RemoteControl.MUTE);else if(which==10)requestText();else if(which==11)new android.app.AlertDialog.Builder(this).setTitle("Диагностика экрана").setMessage(displayInfo()).setPositiveButton("OK",null).show();else if(which==12)manageRecording();else chooseScrcpyOrientation();}).show();}
 private void sendRemoteAction(int action){try{sendRemotePacket(RemoteControl.encode(action));}catch(IOException ignored){}}
 private void sendRemoteText(String text){try{sendRemotePacket(RemoteControl.encodeText(text));}catch(IOException ignored){}}
 private void sendRemotePacket(byte[] data){DataOutputStream o=out;ScheduledExecutorService q=tx;if(o!=null&&q!=null&&!q.isShutdown())try{q.execute(()->{try{if(out==o)Wire.send(o,Wire.GESTURE,data);}catch(Exception ex){if(out==o)closeSocket();}});}catch(RejectedExecutionException ignored){}}
 private void requestText(){EditText input=new EditText(this);input.setSingleLine(true);input.setHint("Текст для активного поля телефона");input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(128)});new android.app.AlertDialog.Builder(this).setTitle("Ввод текста").setMessage("Не используйте для паролей. Защищённые поля отклоняются.").setView(input).setNegativeButton("Отмена",null).setPositiveButton("Отправить",(d,w)->sendRemoteText(input.getText().toString())).show();}

 void setup(){
 videoMode=false;immersive(false);video=null;root.removeAllViews();
 LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(16,12,16,12);
 ScrollView sc=new ScrollView(this);sc.addView(l);root.addView(sc);
 status=new TextView(this);status.setText(pairingClient.isPaired()?"Магнитола сопряжена":"Введите PIN с телефона");l.addView(status);TextView buildInfo=new TextView(this);buildInfo.setText("CarTerminal "+BuildConfig.VERSION_NAME+" · сборка "+BuildConfig.VERSION_CODE);l.addView(buildInfo);
 pin=new EditText(this);pin.setSingleLine();pin.setHint("Четыре цифры");
 pin.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
 pin.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4)});
 pin.setTextSize(28);pin.setGravity(Gravity.CENTER);l.addView(pin);
 pin.setVisibility(pairingClient.isPaired()?View.GONE:View.VISIBLE);
 Button update=new Button(this);update.setText("Установить обновление");l.addView(update);
 update.setOnClickListener(v->installTerminalUpdate());
 Button connect=new Button(this);connect.setText("Подключиться");l.addView(connect);
 Button adbCheck=new Button(this);adbCheck.setText("Проверить ADB-соединение");l.addView(adbCheck);adbCheck.setOnClickListener(v->checkAdb(adbCheck));TextView adbNote=new TextView(this);adbNote.setText("Scrcpy подключается через ADB: точка доступа Redmi не нужна. Подключите Redmi и TEYES к одной Wi‑Fi-сети (роутер или точка доступа TEYES), затем включите на Redmi «Беспроводную отладку» и выполните ADB-сопряжение ниже. Обычная кнопка «Подключиться» — старый PIN-режим.");l.addView(adbNote);Button adbPair=new Button(this);adbPair.setText("Сопрячь ADB по Wi‑Fi (Android 11+)");l.addView(adbPair);adbPair.setOnClickListener(v->AdbWifiPairingDialog.show(this,configuredAdbHost(),(host,port,guid)->getSharedPreferences("wireless_adb",0).edit().putString("host",host).putInt("port",port).putString("device_guid",guid).putBoolean("paired",true).apply()));Button diagnostics=new Button(this);diagnostics.setText("Диагностика подключения");l.addView(diagnostics);diagnostics.setOnClickListener(v->showConnectionDiagnostics());Button exportLog=new Button(this);exportLog.setText("Экспорт диагностического журнала");l.addView(exportLog);exportLog.setOnClickListener(v->shareDiagnosticLog());
 Button scrcpy=new Button(this);scrcpy.setText("Запустить Scrcpy — виртуальный экран");l.addView(scrcpy);scrcpy.setOnClickListener(v->chooseScrcpyOrientation());
 qualityButton=new Button(this);l.addView(qualityButton);updateScrcpyQualityLabel();qualityButton.setOnClickListener(v->chooseScrcpyQuality());
 Button reset=new Button(this);reset.setText("Сбросить сопряжение");l.addView(reset);
 reset.setOnClickListener(v->{if(pairingBusy)return;stop();pairingClient.reset();setup();});
 connect.setOnClickListener(v->{
 if(pairingBusy)return;
 if(pairingClient.isPaired()){autoConnect=true;connectSaved();return;}
 String code=pin.getText().toString();
 if(!code.matches("[0-9]{4}")){pin.setError("Введите четыре цифры");return;}
 pairingBusy=true;connect.setEnabled(false);reset.setEnabled(false);status.setText("Сопряжение...");
 new Thread(()->{
 String error=null;
 try{pairingClient.pair(code);}catch(Exception e){error=e.getMessage();}
 final String failure=error;
 runOnUiThread(()->{
 pairingBusy=false;if(isFinishing()||isDestroyed())return;
 if(pairingClient.isPaired()&&failure==null){connectSaved();}
 else{connect.setEnabled(true);reset.setEnabled(true);status.setText("Не удалось выполнить сопряжение: "+failure);}
 });
 }).start();
 });
 }
 private void shareDiagnosticLog(){try{android.net.Uri uri=DiagnosticLogProvider.getUri(this);Intent send=new Intent(Intent.ACTION_SEND);send.setType("text/plain");send.putExtra(Intent.EXTRA_SUBJECT,"CarTerminal diagnostics");send.putExtra(Intent.EXTRA_TEXT,"Ограниченный журнал CarTerminal; IP и отпечатки очищены.");send.putExtra(Intent.EXTRA_STREAM,uri);send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(send,"Отправить журнал"));}catch(Exception error){Toast.makeText(this,"Не удалось подготовить журнал: "+error.getMessage(),Toast.LENGTH_LONG).show();}}
 private void showConnectionDiagnostics(){
  android.content.SharedPreferences adb=getSharedPreferences("wireless_adb",0);
  android.net.wifi.WifiManager wifi=(android.net.wifi.WifiManager)getApplicationContext().getSystemService(WIFI_SERVICE);
  boolean wifiEnabled=wifi!=null&&wifi.isWifiEnabled();
  String ip="не получен";
  if(wifi!=null)try{int value=wifi.getConnectionInfo().getIpAddress();if(value!=0)ip=(value&255)+"."+((value>>>8)&255)+"."+((value>>>16)&255)+"."+((value>>>24)&255);}catch(Exception ignored){}
  String savedHost=adb.getString("host","—");
  int port=adb.getInt("port",0);
  StringBuilder report=new StringBuilder();
  report.append("Wi‑Fi TEYES: ").append(wifiEnabled?"включён":"выключен").append("\nIP магнитолы: ").append(ip);
  report.append("\nADB Wi‑Fi: ").append(adb.getBoolean("paired",false)?"сопряжён":"не сопряжён");
  report.append("\nТелефон: ").append(savedHost).append(port>0?":"+port:"");
  report.append("\n\nДля Scrcpy подключите оба устройства к одной локальной Wi‑Fi сети. Точка доступа Redmi не нужна. Если порт изменился, проверка ADB выполнит поиск через mDNS.");
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Диагностика подключения").setMessage(report.toString())
    .setPositiveButton("Проверить ADB",null).setNegativeButton("Закрыть",null).create();
  dialog.setOnShowListener(ignored->dialog.getButton(-1).setOnClickListener(v->{
    Button button=dialog.getButton(-1);button.setEnabled(false);dialog.setMessage(report+"\n\nПроверяю ADB…");
    new Thread(()->{
      String result;
      String host=configuredAdbHost();
      if(host==null)result="ADB ещё не сопряжён.";
      else try(AdbTransport adbConnection=connectConfiguredAdb(host,20000)){
        String version=new String(adbConnection.shell("getprop ro.build.version.release",256),java.nio.charset.StandardCharsets.UTF_8).trim();
        result="ADB подключён. Android "+(version.isEmpty()?"?":version);
      }catch(Exception e){CarLog.add(this,"ADB diagnostic failed: "+e);result="Ошибка ADB: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());}
      final String message=report+"\n\n"+result;
      runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()){dialog.setMessage(message);button.setEnabled(true);}});
    },"carterminal-connection-diagnostics").start();
  }));
  dialog.show();
 }
 private String configuredAdbHost(){return getSharedPreferences("wireless_adb",0).getString("host",pairingClient==null?null:pairingClient.getPhoneAddress());}
 private int configuredAdbPort(){return getSharedPreferences("wireless_adb",0).getInt("port",5555);}
 private AdbTransport connectConfiguredAdb(String host,int timeout)throws Exception{android.content.SharedPreferences p=getSharedPreferences("wireless_adb",0);java.nio.file.Path key=getNoBackupFilesDir().toPath().resolve("adbkey");if(p.getBoolean("paired",false))return AdbMdnsResolver.connect(this,host,p.getInt("port",0),p.getString("device_guid",null),key,AdbTlsIdentity.loadOrCreateCertificatePem(key),timeout);return AdbTransport.connect(host,5555,key,timeout);}
 private void checkAdb(Button button){if(pairingBusy)return;String host=configuredAdbHost();if(host==null){status.setText("Сначала подключите Redmi и TEYES к одной Wi‑Fi-сети и выполните ADB-сопряжение");return;}button.setEnabled(false);status.setText("Проверяю ADB-соединение…");new Thread(()->{String result;try(AdbTransport adb=connectConfiguredAdb(host,60000)){String release=new String(adb.shell("getprop ro.build.version.release",256),java.nio.charset.StandardCharsets.UTF_8).trim();if(release.isEmpty())throw new IOException("ADB не вернул версию Android");result="ADB подключён. Android "+release;}catch(Exception e){result="ADB недоступен: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());}final String message=result;runOnUiThread(()->{button.setEnabled(true);if(!isFinishing()&&!isDestroyed()&&status!=null)status.setText(message);});}).start();}
 private void chooseScrcpyOrientation(){String host=configuredAdbHost();if(host==null){status.setText("Сначала выполните «Сопрячь ADB по Wi‑Fi». Точка доступа телефона не нужна: Redmi и TEYES должны быть в одной Wi‑Fi-сети.");return;}android.util.DisplayMetrics metrics=new android.util.DisplayMetrics();getWindowManager().getDefaultDisplay().getRealMetrics(metrics);int w=Math.max(2,metrics.widthPixels),h=Math.max(2,metrics.heightPixels),dpi=Math.max(72,metrics.densityDpi);new AlertDialog.Builder(this).setTitle("Виртуальный экран Redmi").setItems(new String[]{"Вертикально ("+Math.min(w,h)+" × "+Math.max(w,h)+")","Горизонтально ("+Math.max(w,h)+" × "+Math.min(w,h)+")"},(d,which)->startScrcpy(host,which==0?Math.min(w,h):Math.max(w,h),which==0?Math.max(w,h):Math.min(w,h),dpi)).show();}
 private void updateScrcpyQualityLabel(){if(qualityButton==null)return;android.content.SharedPreferences p=getSharedPreferences("scrcpy",0);qualityButton.setText("Качество Scrcpy · "+(p.getInt("max_size",0)==0?"TEYES":p.getInt("max_size",0))+" px · "+p.getInt("fps",30)+" FPS · "+(p.getInt("bitrate",4000000)/1000000.0)+" Мбит/с");}
 private void chooseScrcpyQuality(){boolean sync=getSharedPreferences("scrcpy",0).getBoolean("clipboard_sync",false);String[] sections={"Максимальное разрешение видео","Частота кадров","Битрейт","Формат системного звука","Буфер телефона → TEYES · "+(sync?"включён":"выключен")};new AlertDialog.Builder(this).setTitle("Качество Scrcpy").setItems(sections,(d,which)->{if(which==0)chooseScrcpyValue("Максимальная сторона кадра",new String[]{"Без уменьшения (размер TEYES)","480 px","720 px","960 px","1280 px"},new int[]{0,480,720,960,1280},"max_size");else if(which==1)chooseScrcpyValue("Частота кадров",new String[]{"15 FPS","24 FPS","30 FPS","45 FPS","60 FPS"},new int[]{15,24,30,45,60},"fps");else if(which==2)chooseScrcpyValue("Битрейт",new String[]{"1 Мбит/с","2 Мбит/с","4 Мбит/с","6 Мбит/с","8 Мбит/с"},new int[]{1000000,2000000,4000000,6000000,8000000},"bitrate");else if(which==3)chooseScrcpyAudioCodec();else chooseClipboardSync();}).show();}
 private void chooseClipboardSync(){android.content.SharedPreferences prefs=getSharedPreferences("scrcpy",0);boolean enabled=prefs.getBoolean("clipboard_sync",false);new AlertDialog.Builder(this).setTitle("Буфер обмена телефона").setMessage("При включении текст, скопированный на Redmi, будет передаваться в буфер TEYES во время Scrcpy. Буфер может содержать личные данные. Передача работает только при активном Scrcpy и применяется при следующем запуске.").setNegativeButton("Оставить выключенным",null).setPositiveButton(enabled?"Выключить":"Включить",(d,w)->{prefs.edit().putBoolean("clipboard_sync",!enabled).apply();Toast.makeText(this,!enabled?"Синхронизация включится при следующем запуске Scrcpy":"Синхронизация выключена",Toast.LENGTH_LONG).show();}).show();}
 private void chooseScrcpyAudioCodec(){
  String[] labels={"AAC (совместимый режим)","Opus (меньше трафика)","PCM без сжатия (выше нагрузка на Wi‑Fi)"};
  String[] values={"aac","opus","raw"};
  android.content.SharedPreferences prefs=getSharedPreferences("scrcpy",0);
  String current=prefs.getString("audio_codec","aac");int selected=0;
  for(int i=0;i<values.length;i++)if(values[i].equals(current))selected=i;
  new AlertDialog.Builder(this).setTitle("Формат системного звука")
   .setSingleChoiceItems(labels,selected,(dialog,which)->{
    prefs.edit().putString("audio_codec",values[which]).apply();dialog.dismiss();
    Toast.makeText(this,"Формат применится при следующем запуске Scrcpy",Toast.LENGTH_LONG).show();
   }).setNegativeButton("Закрыть",null).show();
 }
 private void chooseScrcpyValue(String title,String[] names,int[] values,String key){android.content.SharedPreferences p=getSharedPreferences("scrcpy",0);int current=p.getInt(key,key.equals("fps")?30:key.equals("bitrate")?4000000:0),selected=0;for(int i=0;i<values.length;i++)if(values[i]==current)selected=i;new AlertDialog.Builder(this).setTitle(title).setSingleChoiceItems(names,selected,(d,which)->{p.edit().putInt(key,values[which]).apply();d.dismiss();updateScrcpyQualityLabel();}).setNegativeButton("Закрыть",null).show();}
 private void startScrcpy(String host,int width,int height,int dpi){stop();getSharedPreferences("scrcpy",0).edit().putString("preferred_mode","scrcpy").putInt("display_width",width).putInt("display_height",height).putInt("display_dpi",dpi).apply();scrcpyInputWidth=width;scrcpyInputHeight=height;videoMode=true;immersive(true);root.removeAllViews();canvas=new FrameLayout(this);canvas.setBackgroundColor(0xff000000);root.addView(canvas,new FrameLayout.LayoutParams(-1,-1));video=new SurfaceView(this);canvas.addView(video,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));status=new TextView(this);status.setText("Запуск Scrcpy. На телефоне подтвердите ключ ADB.");status.setTextColor(-1);canvas.addView(status,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));Button exit=new Button(this);scrcpyExitButton=exit;exit.setText("Выход");root.addView(exit,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.RIGHT));exit.setOnClickListener(v->{getSharedPreferences("scrcpy",0).edit().putString("preferred_mode","physical").apply();autoConnect=true;stop();setup();});exit.postDelayed(()->exit.setVisibility(View.GONE),4000);exit.setOnLongClickListener(v->{String[] actions={"Назад","Домой","Недавние приложения","Громкость +","Громкость −","Отключить звук","Ввести текст","Вставить буфер TEYES на Redmi","Выключить экран телефона","Включить экран телефона","Качество видео","Переподключить","Выход"};new AlertDialog.Builder(this).setTitle("Scrcpy — управление").setItems(actions,(d,which)->{if(which<3)sendScrcpyKey(which==0?4:which==1?3:187);else if(which<6)sendScrcpyKey(which==3?24:which==4?25:164);else if(which==6)requestScrcpyText();else if(which==7)requestScrcpyClipboardPaste();else if(which==8)setScrcpyScreenPower(false);else if(which==9)setScrcpyScreenPower(true);else if(which==10)chooseScrcpyQuality();else if(which==11)startScrcpy(host,width,height,dpi);else{getSharedPreferences("scrcpy",0).edit().putString("preferred_mode","physical").apply();autoConnect=true;stop();setup();}}).show();return true;});video.setOnTouchListener((v,e)->{if(e.getActionMasked()==MotionEvent.ACTION_DOWN&&e.getX()>video.getWidth()-48*getResources().getDisplayMetrics().density&&e.getY()<48*getResources().getDisplayMetrics().density){if(scrcpyExitButton!=null){scrcpyExitButton.setVisibility(View.VISIBLE);scrcpyExitButton.postDelayed(()->scrcpyExitButton.setVisibility(View.GONE),5000);}return true;}sendScrcpyTouch(e,true);return true;});canvas.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol||b-t!=ob-ot)fitVideo();});video.getHolder().addCallback(new SurfaceHolder.Callback(){public void surfaceCreated(SurfaceHolder holder){if(videoMode&&video!=null&&video.getHolder()==holder)startScrcpyTransport(host,width,height,dpi,holder.getSurface());}public void surfaceChanged(SurfaceHolder holder,int f,int w,int h){}public void surfaceDestroyed(SurfaceHolder holder){if(video!=null&&video.getHolder()==holder)stopScrcpy();}});}
 private void startScrcpyTransport(String host,int width,int height,int dpi,Surface surface){
  stopScrcpy();int g=++generation;
  Thread t=new Thread(()->{int retry=0;while(videoMode&&generation==g&&surface.isValid()){
   ScrcpySession session=null;MediaCodec decoder=null;Thread audioWorker=null;ScrcpyPlaybackClock playbackClock=new ScrcpyPlaybackClock();
   try{
    android.content.SharedPreferences profile=getSharedPreferences("scrcpy",0);session=new ScrcpySession(this,host,width,height,dpi,profile.getInt("bitrate",4000000),profile.getInt("fps",30),profile.getInt("max_size",0));session.setClipboardListener(text->runOnUiThread(()->applyPhoneClipboard(text)));scrcpySession=session;session.connect();DataInputStream input=session.videoInput();session.verifyVideoCodec();final ScrcpySession connected=session;audioWorker=new Thread(()->{try{ScrcpyAudioPlayer.play(connected.audioInput(),()->videoMode&&generation==g,playbackClock,(codec,item)->{ScrcpyRecorder recorder=scrcpyRecorder;if(recorder!=null)recorder.audio(codec,item);});}catch(Exception audioError){CarLog.add(this,"Scrcpy audio unavailable: "+audioError.getMessage());}},"carterminal-scrcpy-audio");audioWorker.setDaemon(true);audioWorker.start();retry=0;
    while(videoMode&&generation==g&&surface.isValid()){
     ScrcpyVideoProtocol.Item item=ScrcpyVideoProtocol.readItem(input);
     if(item.session){if(decoder!=null){decoder.stop();decoder.release();}vw=item.width;vh=item.height;scrcpyPointers.clear();MediaFormat format=MediaFormat.createVideoFormat("video/avc",vw,vh);format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,8*1024*1024);decoder=MediaCodec.createDecoderByType("video/avc");decoder.configure(format,surface,null,0);decoder.start();runOnUiThread(()->{if(generation==g)fitVideo();});continue;}
     ScrcpyRecorder recorder=scrcpyRecorder;if(recorder!=null)recorder.video(item,vw,vh);if(decoder==null)throw new IOException("Scrcpy не прислал параметры виртуального экрана");int index=decoder.dequeueInputBuffer(10000);if(index<0){drainScrcpy(decoder,false,playbackClock);index=decoder.dequeueInputBuffer(10000);}if(index<0)continue;ByteBuffer buffer=decoder.getInputBuffer(index);buffer.clear();if(item.data.length>buffer.remaining())throw new IOException("Кадр Scrcpy слишком большой");buffer.put(item.data);int flags=item.config?MediaCodec.BUFFER_FLAG_CODEC_CONFIG:(item.keyFrame?MediaCodec.BUFFER_FLAG_KEY_FRAME:0);decoder.queueInputBuffer(index,0,item.data.length,item.ptsUs,flags);drainScrcpy(decoder,true,playbackClock);runOnUiThread(()->{if(generation==g&&status!=null)status.setVisibility(View.GONE);});
    }
   }catch(Exception e){CarLog.add(this,"Scrcpy session failed: "+e);String msg=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();runOnUiThread(()->{if(generation==g&&status!=null){status.setText("Scrcpy: "+msg+" · переподключение");status.setVisibility(View.VISIBLE);}});}
   finally{if(decoder!=null)try{decoder.stop();decoder.release();}catch(Exception ignored){}if(session!=null)session.close();if(audioWorker!=null)audioWorker.interrupt();if(scrcpySession==session)scrcpySession=null;}
   if(videoMode&&generation==g&&surface.isValid())try{Thread.sleep(Math.min(5000,750L*(++retry)));}catch(InterruptedException e){Thread.currentThread().interrupt();break;}
  }} ,"carterminal-scrcpy");t.setDaemon(true);worker=t;t.start();
 }
 private void drainScrcpy(MediaCodec decoder,boolean render,ScrcpyPlaybackClock clock){MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();int index;while((index=decoder.dequeueOutputBuffer(info,0))>=0){if(render&&info.presentationTimeUs>0)decoder.releaseOutputBuffer(index,clock.toLocalNanoTime(info.presentationTimeUs));else decoder.releaseOutputBuffer(index,render);}}
 private void stopScrcpy(){ScrcpySession session=scrcpySession;scrcpySession=null;scrcpyPointers.clear();if(session!=null)session.close();if(scrcpyRecorder!=null)stopRecording(false);}
 private void sendScrcpyTouch(MotionEvent e,boolean local){ScrcpySession session=scrcpySession;if(session==null||vw<2||vh<2||video==null)return;int action=e.getActionMasked(),index=e.getActionIndex();if(action==MotionEvent.ACTION_CANCEL){for(Map.Entry<Integer,float[]> pointer:new ArrayList<>(scrcpyPointers.entrySet()))sendScrcpyPoint(pointer.getKey(),1,pointer.getValue()[0],pointer.getValue()[1]);scrcpyPointers.clear();return;}if(action==MotionEvent.ACTION_DOWN){scrcpyPointers.clear();sendScrcpyPointer(e,index,0,local);return;}if(action==MotionEvent.ACTION_POINTER_DOWN){sendScrcpyPointer(e,index,0,local);return;}if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_POINTER_UP){sendScrcpyPointer(e,index,1,local);return;}if(action==MotionEvent.ACTION_MOVE){for(int i=0;i<e.getPointerCount();i++)sendScrcpyPointer(e,i,2,local);}}
 private void sendScrcpyPointer(MotionEvent e,int index,int action,boolean local){float x=(e.getX(index)-(local?0:video.getLeft()))/Math.max(1f,video.getWidth()),y=(e.getY(index)-(local?0:video.getTop()))/Math.max(1f,video.getHeight());if(x<0||x>1||y<0||y>1)return;int id=e.getPointerId(index);if(action!=1)scrcpyPointers.put(id,new float[]{x,y});else scrcpyPointers.remove(id);sendScrcpyPoint(id,action,x,y);}
 private void sendScrcpyPoint(int id,int action,float x,float y){int tw=Math.max(2,scrcpyInputWidth),th=Math.max(2,scrcpyInputHeight);int px=Math.min(tw-1,Math.max(0,Math.round(x*(tw-1)))),py=Math.min(th-1,Math.max(0,Math.round(y*(th-1))));ScrcpySession session=scrcpySession;if(session!=null)try{session.sendControl(ScrcpyControlProtocol.touch(action,id,px,py,tw,th,action==ScrcpyControlProtocol.ACTION_UP?0:65535,0,0));}catch(IOException ignored){}}
 private void manageRecording(){
  if(scrcpyRecorder!=null){
   new AlertDialog.Builder(this).setTitle("Запись MP4 идёт").setMessage("Остановить фрагмент и открыть меню отправки?")
    .setNegativeButton("Продолжить",null).setPositiveButton("Остановить и поделиться",(d,w)->stopRecording(true)).show();return;
  }
  if(!videoMode||scrcpySession==null){Toast.makeText(this,"Сначала запустите Scrcpy",Toast.LENGTH_SHORT).show();return;}
  if(!"aac".equals(getSharedPreferences("scrcpy",0).getString("audio_codec","aac"))){
   new AlertDialog.Builder(this).setTitle("Для MP4 нужен AAC").setMessage("Установите AAC в настройках звука Scrcpy, выйдите из сеанса и запустите его снова. Запись ограничена 10 минутами или 256 МБ.")
    .setPositiveButton("Понятно",null).show();return;
  }
  AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("Запись Scrcpy в MP4")
   .setMessage("Будут записаны H.264-видео и AAC-звук. Каждый файл ограничен 10 минутами и 256 МБ; запись сохраняется в папке CarTerminal и не отправляется автоматически. Запись может расходовать память и заряд.")
   .setNegativeButton("Отмена",null).setPositiveButton("Начать",(d,w)->startRecording());
  if(lastRecording!=null&&lastRecording.isFile())dialog.setNeutralButton("Поделиться прошлой", (d,w)->shareRecording(lastRecording));
  dialog.show();
 }
 private void startRecording(){
  if(scrcpyRecorder!=null||scrcpySession==null)return;
  try{
   scrcpyRecorder=new ScrcpyRecorder(this,(file,error)->runOnUiThread(()->{
    if(file!=null)lastRecording=file;
    if(!isFinishing()&&!isDestroyed()){
     if(file==null)Toast.makeText(this,"Запись не сохранена: "+error,Toast.LENGTH_LONG).show();
     else{Toast.makeText(this,error==null?"MP4 сохранён":"Запись остановлена: "+error,Toast.LENGTH_LONG).show();if(recordingShareRequested)shareRecording(file);}
    }
    recordingShareRequested=false;
   }));
   recordingShareRequested=false;
   Toast.makeText(this,"Запись началась; остановить можно в меню Scrcpy",Toast.LENGTH_LONG).show();
  }catch(Exception error){Toast.makeText(this,"Не удалось начать запись: "+error.getMessage(),Toast.LENGTH_LONG).show();}
 }
 private volatile boolean recordingShareRequested;
 private void stopRecording(boolean share){
  ScrcpyRecorder recorder=scrcpyRecorder;if(recorder==null){if(share&&lastRecording!=null)shareRecording(lastRecording);return;}
  recordingShareRequested=share;scrcpyRecorder=null;recorder.stop();
 }
 private void shareRecording(File file){
  if(file==null||!file.isFile())return;
  try{
   android.net.Uri uri=RecordingProvider.getUri(this,file);
   Intent send=new Intent(Intent.ACTION_SEND);send.setType("video/mp4");send.putExtra(Intent.EXTRA_SUBJECT,"CarTerminal recording");
   send.putExtra(Intent.EXTRA_STREAM,uri);send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
   startActivity(Intent.createChooser(send,"Поделиться записью"));
  }catch(Exception error){Toast.makeText(this,"Не удалось открыть запись: "+error.getMessage(),Toast.LENGTH_LONG).show();}
 }
 private void applyPhoneClipboard(String text){if(text==null||text.isEmpty()||!getSharedPreferences("scrcpy",0).getBoolean("clipboard_sync",false))return;try{android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(clipboard==null)return;clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Redmi",text));Toast.makeText(this,"Буфер Redmi получен",Toast.LENGTH_SHORT).show();}catch(Exception error){CarLog.add(this,"Phone clipboard sync failed: "+error.getClass().getSimpleName());}}
 private void requestScrcpyClipboardPaste(){
  ScrcpySession session=scrcpySession;
  if(session==null)return;
  android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
  if(clipboard==null||!clipboard.hasPrimaryClip()){Toast.makeText(this,"Буфер TEYES пуст",Toast.LENGTH_SHORT).show();return;}
  CharSequence value=clipboard.getPrimaryClip().getItemAt(0).coerceToText(this);
  if(value==null||value.length()==0){Toast.makeText(this,"В буфере TEYES нет текста",Toast.LENGTH_SHORT).show();return;}
  try{
   session.sendControl(ScrcpyControlProtocol.setClipboard(Math.max(1,SystemClock.elapsedRealtimeNanos()),value.toString(),true));
   Toast.makeText(this,"Текст отправлен и вставлен на Redmi",Toast.LENGTH_SHORT).show();
  }catch(IOException error){Toast.makeText(this,"Не удалось передать буфер: "+error.getMessage(),Toast.LENGTH_LONG).show();}
 }
 private void setScrcpyScreenPower(boolean on){
  ScrcpySession session=scrcpySession;
  if(session==null)return;
  session.sendControl(ScrcpyControlProtocol.setDisplayPower(on));
  Toast.makeText(this,on?"Команда включения экрана отправлена":"Команда выключения экрана отправлена",Toast.LENGTH_SHORT).show();
 }
 private void sendScrcpyKey(int keycode){ScrcpySession session=scrcpySession;if(session==null)return;for(int action:new int[]{ScrcpyControlProtocol.ACTION_DOWN,ScrcpyControlProtocol.ACTION_UP})try{session.sendControl(ScrcpyControlProtocol.keycode(action,keycode,0,0));}catch(IOException ignored){}}
 private void requestScrcpyText(){EditText input=new EditText(this);input.setSingleLine(true);input.setHint("Текст для активного поля телефона");input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(128)});new AlertDialog.Builder(this).setTitle("Ввод текста").setMessage("Не вводите пароли: Scrcpy передаёт текст напрямую активному приложению.").setView(input).setNegativeButton("Отмена",null).setPositiveButton("Отправить",(d,w)->{ScrcpySession session=scrcpySession;if(session!=null)try{session.sendControl(ScrcpyControlProtocol.text(input.getText().toString()));}catch(IOException ignored){}}).show();}
 private boolean installingUpdate;
 private void installTerminalUpdate(){
 if(videoMode)return;
 if(installingUpdate&&!UpdateInstaller.hasPendingSession(this))installingUpdate=false;
 if(installingUpdate)return;
 File apk=new File(getFilesDir(),"updates/client.apk");
 if(!apk.isFile()){status.setText("Обновление ещё не получено");return;}
 new AlertDialog.Builder(this).setTitle("Обновление CarTerminal")
 .setMessage("Устанавливайте обновление только на припаркованном автомобиле.")
 .setNegativeButton("Отмена",null).setPositiveButton("Установить",(dialog,which)->{
 if(installingUpdate||videoMode)return;
 stop();
 if(!UpdateInstaller.canInstall(this)){
 startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,android.net.Uri.parse("package:"+getPackageName())));return;
 }
 installingUpdate=true;
 new Thread(()->{
 try{
 new UpdateEndpoint(this).installPrepared();
 runOnUiThread(()->{if(!isDestroyed())status.setText("Запущена установка обновления");});
 }catch(Exception e){
 runOnUiThread(()->{installingUpdate=false;if(!isDestroyed())status.setText("Ошибка обновления: "+e.getMessage());});
 }
 }).start();
 }).show();
 }
 void connectSaved(){
 CarLog.add(this,"Connect requested");
 String h=pairingClient.getPhoneAddress();
 if(h==null){status.setText("Старый PIN-режим не видит Redmi. Для Scrcpy выполните «Сопрячь ADB по Wi‑Fi»; точка доступа телефона не требуется.");return;}
 android.content.SharedPreferences profile=getSharedPreferences("scrcpy",0);if("scrcpy".equals(profile.getString("preferred_mode","physical"))){int w=profile.getInt("display_width",0),height=profile.getInt("display_height",0),dpi=profile.getInt("display_dpi",0);if(w>1&&height>1&&dpi>0){startScrcpy(h,w,height,dpi);return;}}
 showVideo(h,pairingClient.getFingerprint());
 }
 void showVideo(String h,String p){videoMode=true;immersive(true);root.removeAllViews();canvas=new FrameLayout(this);canvas.setBackgroundColor(0xff000000);root.addView(canvas,new FrameLayout.LayoutParams(-1,-1));video=new SurfaceView(this);canvas.addView(video,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));status=new TextView(this);status.setText("Подключение");status.setTextColor(-1);canvas.addView(status,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));Button exit=new Button(this);exit.setText("Выход");exit.setOnLongClickListener(v->{chooseDisplay();return true;});root.addView(exit,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.RIGHT));exit.setOnClickListener(v->{autoConnect=false;stop();setup();});exit.postDelayed(()->exit.setVisibility(View.GONE),4000);canvas.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol||b-t!=ob-ot)fitVideo();});canvas.setOnTouchListener((v,e)->{if(e.getActionMasked()==MotionEvent.ACTION_DOWN&&e.getPointerCount()==1&&e.getX()>canvas.getWidth()-48*getResources().getDisplayMetrics().density&&e.getY()<48*getResources().getDisplayMetrics().density){cancelTouch();exit.setVisibility(View.VISIBLE);exit.postDelayed(()->exit.setVisibility(View.GONE),5000);return true;}return touch(e);});video.getHolder().addCallback(new SurfaceHolder.Callback(){public void surfaceCreated(SurfaceHolder holder){if(videoMode&&video!=null&&video.getHolder()==holder)start(h,p,holder.getSurface());}public void surfaceChanged(SurfaceHolder holder,int f,int w,int h){}public void surfaceDestroyed(SurfaceHolder holder){if(video!=null&&video.getHolder()==holder)stop();}});}
 void start(String h,String p,Surface surface){stop();int g=++generation;running=true;tx=Executors.newSingleThreadScheduledExecutor();tx.scheduleAtFixedRate(()->{try{DataOutputStream o=out;if(generation==g&&o!=null){if(SystemClock.elapsedRealtime()-lastPacketAt>20000L){CarLog.add(this,"Watchdog: connection timeout");closeSocket();}else Wire.send(o,Wire.PING,new byte[0]);}}catch(Exception e){if(generation==g)closeSocket();}},1,2,TimeUnit.SECONDS);worker=new Thread(()->{while(running&&generation==g&&surface.isValid()){try{java.net.Socket s=new java.net.Socket();s.setReceiveBufferSize(65536);if(generation!=g||!running){s.close();break;}socket=s;String gateway=Discovery.findPhone(this);if(gateway==null)throw new IOException("Wi-Fi unavailable");s.connect(new InetSocketAddress(gateway,8765),5000);s.setSoTimeout(7000);s.setTcpNoDelay(true);TcpAuth.authenticate(s,p,false,8765);if(generation!=g||!running){s.close();break;}CarLog.add(this,"TCP authenticated");lastPacketAt=SystemClock.elapsedRealtime();out=new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));receive(s,surface,g);}catch(Exception e){message(g,"Нет связи: "+e.getClass().getSimpleName());}finally{if(generation==g){out=null;closeSocket();}}try{Thread.sleep(1500);}catch(InterruptedException e){break;}}});worker.start();}
 void message(int g,String s){runOnUiThread(()->{if(generation==g&&status!=null){status.setText(s);status.setVisibility(s.isEmpty()?View.GONE:View.VISIBLE);}});}
 void receive(java.net.Socket s,Surface surface,int g)throws Exception{MediaCodec dec=null;boolean key=false;try{DataInputStream in=new DataInputStream(new BufferedInputStream(s.getInputStream()));while(running&&generation==g){Wire.Packet p=Wire.read(in);lastPacketAt=SystemClock.elapsedRealtime();if(p.type==Wire.PONG)continue;if(p.type==Wire.CONFIG){if(dec!=null){dec.release();dec=null;}DataInputStream d=new DataInputStream(new ByteArrayInputStream(p.data));int w=d.readInt(),h=d.readInt();if(w<2||h<2||w>4096||h>4096)throw new IOException("size");MediaFormat fmt=MediaFormat.createVideoFormat("video/avc",w,h);for(String k:new String[]{"csd-0","csd-1"}){int n=d.readInt();if(n<=0||n>65536)throw new IOException("csd");byte[] a=new byte[n];d.readFully(a);fmt.setByteBuffer(k,ByteBuffer.wrap(a));}dec=MediaCodec.createDecoderByType("video/avc");dec.configure(fmt,surface,null,0);dec.start();dec.setVideoScalingMode(MediaCodec.VIDEO_SCALING_MODE_SCALE_TO_FIT);key=false;runOnUiThread(()->{if(generation!=g)return;vw=w;vh=h;cancelTouch();fitVideo();});}else if(p.type==Wire.FRAME&&dec!=null){ByteBuffer b=ByteBuffer.wrap(p.data);if(b.remaining()<12)throw new IOException("frame");long pts=b.getLong();int flags=b.getInt();if(!key&&(flags&MediaCodec.BUFFER_FLAG_KEY_FRAME)==0)continue;key=true;int n=dec.dequeueInputBuffer(100000);if(n<0){MediaCodec.BufferInfo pending=new MediaCodec.BufferInfo();int ready;while((ready=dec.dequeueOutputBuffer(pending,0))>=0)dec.releaseOutputBuffer(ready,true);n=dec.dequeueInputBuffer(100000);if(n<0)throw new IOException("decoder busy");}ByteBuffer dst=dec.getInputBuffer(n);dst.clear();if(dst.remaining()<b.remaining())throw new IOException("frame too large");int len=b.remaining();dst.put(b);dec.queueInputBuffer(n,0,len,pts,0);MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();while((n=dec.dequeueOutputBuffer(info,0))>=0)dec.releaseOutputBuffer(n,true);lastPacketAt=SystemClock.elapsedRealtime();message(g,"");}else throw new IOException("packet order");}}finally{if(dec!=null)dec.release();}}
 boolean touch(MotionEvent e){
  if(out==null||vw<=0||vh<=0||video==null)return true;
  int action=e.getActionMasked(),index=e.getActionIndex();long now=e.getEventTime();
  if(action==MotionEvent.ACTION_DOWN){touchStrokes.clear();gestureStart=now;gesture=true;float[] p=touchPoint(e,0);if(p==null){gesture=false;return true;}touchStrokes.put(e.getPointerId(0),new InputStroke(now,p[0],p[1]));return true;}
  if(!gesture)return true;
  if(action==MotionEvent.ACTION_CANCEL){cancelTouch();return true;}
  if(action==MotionEvent.ACTION_MOVE||action==MotionEvent.ACTION_POINTER_DOWN||action==MotionEvent.ACTION_POINTER_UP||action==MotionEvent.ACTION_UP){
   for(int i=0;i<e.getPointerCount();i++){int id=e.getPointerId(i);InputStroke stroke=touchStrokes.get(id);float[] p=touchPoint(e,i);if(p==null){cancelTouch();return true;}if(stroke==null){if(action!=MotionEvent.ACTION_POINTER_DOWN||i!=index){cancelTouch();return true;}stroke=new InputStroke(now,p[0],p[1]);touchStrokes.put(id,stroke);}else if(!ended(stroke))stroke.sample(p[0],p[1]);}
   if(action==MotionEvent.ACTION_POINTER_UP){InputStroke stroke=touchStrokes.get(e.getPointerId(index));if(stroke!=null)stroke.upAt=now;return true;}
   if(action==MotionEvent.ACTION_UP){InputStroke stroke=touchStrokes.get(e.getPointerId(index));if(stroke!=null)stroke.upAt=now;sendTouchGesture(now);cancelTouch();}
  }
  return true;
 }
 private boolean ended(InputStroke stroke){return stroke.upAt>=0;}
 private float[] touchPoint(MotionEvent e,int index){float w=video.getWidth(),h=video.getHeight();if(w<=0||h<=0)return null;float x=(e.getX(index)-video.getLeft())/w,y=(e.getY(index)-video.getTop())/h;if(!Float.isFinite(x)||!Float.isFinite(y)||x<0||x>1||y<0||y>1)return null;return new float[]{x,y};}
 private void sendTouchGesture(long now){if(touchStrokes.isEmpty())return;try{ArrayList<TouchGesture.Stroke> paths=new ArrayList<>();int total=40;for(InputStroke input:touchStrokes.values()){long end=input.upAt>=0?input.upAt:now;int start=(int)Math.max(0,Math.min(TouchGesture.MAX_DURATION_MS-1,input.downAt-gestureStart));int duration=(int)Math.max(40,Math.min(TouchGesture.MAX_DURATION_MS,end-input.downAt));duration=Math.min(duration,TouchGesture.MAX_DURATION_MS-start);if(duration<1)continue;total=Math.max(total,start+duration);float[] points=new float[input.points.size()];for(int i=0;i<points.length;i++)points[i]=input.points.get(i);paths.add(new TouchGesture.Stroke(start,duration,points));}if(paths.isEmpty())return;byte[] data=TouchGesture.encode(total,paths);DataOutputStream o=out;ScheduledExecutorService q=tx;if(o!=null&&q!=null&&!q.isShutdown())q.execute(()->{try{if(out==o)Wire.send(o,Wire.GESTURE,data);}catch(Exception ex){if(out==o)closeSocket();}});}catch(Exception ignored){}}
 private void cancelTouch(){gesture=false;touchStrokes.clear();}
 void closeSocket(){java.net.Socket s=socket;if(s!=null)try{s.close();}catch(Exception ignored){}}
 void stop(){running=false;generation++;cancelTouch();out=null;closeSocket();if(tx!=null)tx.shutdownNow();if(worker!=null)worker.interrupt();stopScrcpy();vw=vh=0;}
 public void onBackPressed(){autoConnect=false;stop();setup();}protected void onStop(){reconnectHandler.removeCallbacks(reconnect);stop();super.onStop();}protected void onRestart(){super.onRestart();if(videoMode&&pairingClient.isPaired()){setup();connectSaved();}}protected void onResume(){super.onResume();reconnectHandler.removeCallbacks(reconnect);reconnectHandler.postDelayed(reconnect,3000);new Thread(()->{String message=UpdateStatus.describe(this,"client.apk");runOnUiThread(()->{if(!isDestroyed()&&!videoMode&&!pairingBusy&&pairingClient.isPaired()&&status!=null)status.setText(message);});}).start();}
 protected void onDestroy(){reconnectHandler.removeCallbacks(reconnect);if(updateWorker!=null)updateWorker.close();stop();super.onDestroy();}
}
