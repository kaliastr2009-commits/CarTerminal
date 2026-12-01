package com.carterminal.client;
import android.app.*;
import android.content.Intent;import android.os.*;import android.view.*;import android.widget.*;import android.media.*;import android.graphics.RectF;import java.io.*;import java.net.*;import java.nio.*;import java.util.concurrent.*;import javax.net.ssl.*;import com.carterminal.common.*;
public class MainActivity extends Activity {
 private TerminalUpdateWorker updateWorker;
 private volatile long lastPacketAt;
 private final Handler reconnectHandler=new Handler(Looper.getMainLooper());
 private boolean autoConnect=true;
 private final Runnable reconnect=new Runnable(){public void run(){if(isFinishing()||isDestroyed())return;if(autoConnect&&!videoMode&&!pairingBusy&&!installingUpdate&&pairingClient.isPaired()&&pairingClient.getPhoneAddress()!=null)connectSaved();reconnectHandler.postDelayed(this,3000);}};
 EditText pin; boolean pairingBusy; boolean videoMode; PairingClient pairingClient;TextView status;FrameLayout root,canvas;SurfaceView video;volatile java.net.Socket socket;volatile DataOutputStream out;volatile boolean running;volatile int generation;Thread worker;ScheduledExecutorService tx;int vw,vh;float x,y;long down;boolean gesture;
 public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);root=new FrameLayout(this);setContentView(root);pairingClient=new PairingClient(this);updateWorker=new TerminalUpdateWorker(this);updateWorker.start();setup();if(pairingClient.isPaired())connectSaved();}
 private void immersive(boolean enabled){getWindow().getDecorView().setSystemUiVisibility(enabled?(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE):0);}
 @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused)immersive(videoMode);}
 private int displayMode(){return getSharedPreferences("display",0).getInt("mode",1);}
 void fitVideo(){if(!videoMode||canvas==null||video==null||vw<=0||vh<=0||canvas.getWidth()<=0||canvas.getHeight()<=0)return;int cw=canvas.getWidth(),ch=canvas.getHeight();int mode=displayMode();float scale=Math.min((float)cw/vw,(float)ch/vh);if(mode==2)scale=Math.max((float)cw/vw,(float)ch/vh);int w=mode==1&&vw>vh?cw:Math.max(1,(int)(vw*scale));int h=mode==1&&vw>vh?ch:Math.max(1,(int)(vh*scale));gesture=false;video.setLayoutParams(new FrameLayout.LayoutParams(w,h,Gravity.CENTER));video.post(()->{if(videoMode&&video!=null)CarLog.add(this,displayInfo());});}
 String displayInfo(){android.util.DisplayMetrics m=new android.util.DisplayMetrics();getWindowManager().getDefaultDisplay().getRealMetrics(m);return "TEYES: "+m.widthPixels+" × "+m.heightPixels+"\nПоток Redmi: "+vw+" × "+vh+"\nОкно: "+root.getWidth()+" × "+root.getHeight()+"\nОбласть вывода: "+(canvas==null?"—":canvas.getWidth()+" × "+canvas.getHeight())+"\nВидео: "+(video==null?"—":video.getWidth()+" × "+video.getHeight());}
 void chooseDisplay(){new android.app.AlertDialog.Builder(this).setTitle("Масштаб изображения").setNeutralButton("Размеры",(d,n)->new android.app.AlertDialog.Builder(this).setTitle("Диагностика экрана").setMessage(displayInfo()).setPositiveButton("OK",null).show()).setSingleChoiceItems(new String[]{"Пропорционально","На весь экран","С увеличением"},displayMode(),(d,n)->{getSharedPreferences("display",0).edit().putInt("mode",n).apply();fitVideo();d.dismiss();}).setNegativeButton("Отмена",null).show();}
 void setup(){
 videoMode=false;immersive(false);video=null;root.removeAllViews();
 LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(16,12,16,12);
 ScrollView sc=new ScrollView(this);sc.addView(l);root.addView(sc);
 status=new TextView(this);status.setText(pairingClient.isPaired()?"Магнитола сопряжена":"Введите PIN с телефона");l.addView(status);
 pin=new EditText(this);pin.setSingleLine();pin.setHint("Четыре цифры");
 pin.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
 pin.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4)});
 pin.setTextSize(28);pin.setGravity(Gravity.CENTER);l.addView(pin);
 pin.setVisibility(pairingClient.isPaired()?View.GONE:View.VISIBLE);
 Button update=new Button(this);update.setText("Установить обновление");l.addView(update);
 update.setOnClickListener(v->installTerminalUpdate());
 Button connect=new Button(this);connect.setText("Подключиться");l.addView(connect);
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
 if(h==null){status.setText("Подключитесь к точке доступа Redmi");return;}
 showVideo(h,pairingClient.getFingerprint());
 }
 void showVideo(String h,String p){videoMode=true;immersive(true);root.removeAllViews();canvas=new FrameLayout(this);canvas.setBackgroundColor(0xff000000);root.addView(canvas,new FrameLayout.LayoutParams(-1,-1));video=new SurfaceView(this);canvas.addView(video,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));status=new TextView(this);status.setText("Подключение");status.setTextColor(-1);canvas.addView(status,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));Button exit=new Button(this);exit.setText("Выход");exit.setOnLongClickListener(v->{chooseDisplay();return true;});root.addView(exit,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.RIGHT));exit.setOnClickListener(v->{autoConnect=false;stop();setup();});exit.postDelayed(()->exit.setVisibility(View.GONE),4000);canvas.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol||b-t!=ob-ot)fitVideo();});canvas.setOnTouchListener((v,e)->{if(e.getActionMasked()==MotionEvent.ACTION_DOWN&&e.getPointerCount()==1&&e.getX()>canvas.getWidth()-48*getResources().getDisplayMetrics().density&&e.getY()<48*getResources().getDisplayMetrics().density){gesture=false;exit.setVisibility(View.VISIBLE);exit.postDelayed(()->exit.setVisibility(View.GONE),5000);return true;}return touch(e);});video.getHolder().addCallback(new SurfaceHolder.Callback(){public void surfaceCreated(SurfaceHolder holder){if(videoMode&&video!=null&&video.getHolder()==holder)start(h,p,holder.getSurface());}public void surfaceChanged(SurfaceHolder holder,int f,int w,int h){}public void surfaceDestroyed(SurfaceHolder holder){if(video!=null&&video.getHolder()==holder)stop();}});}
 void start(String h,String p,Surface surface){stop();int g=++generation;running=true;tx=Executors.newSingleThreadScheduledExecutor();tx.scheduleAtFixedRate(()->{try{DataOutputStream o=out;if(generation==g&&o!=null){if(SystemClock.elapsedRealtime()-lastPacketAt>20000L){CarLog.add(this,"Watchdog: connection timeout");closeSocket();}else Wire.send(o,Wire.PING,new byte[0]);}}catch(Exception e){if(generation==g)closeSocket();}},1,2,TimeUnit.SECONDS);worker=new Thread(()->{while(running&&generation==g&&surface.isValid()){try{java.net.Socket s=new java.net.Socket();if(generation!=g||!running){s.close();break;}socket=s;String gateway=Discovery.findPhone(this);if(gateway==null)throw new IOException("Wi-Fi unavailable");s.connect(new InetSocketAddress(gateway,8765),5000);s.setSoTimeout(7000);s.setTcpNoDelay(true);TcpAuth.authenticate(s,p,false,8765);if(generation!=g||!running){s.close();break;}CarLog.add(this,"TCP authenticated");lastPacketAt=SystemClock.elapsedRealtime();out=new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));receive(s,surface,g);}catch(Exception e){message(g,"Нет связи: "+e.getClass().getSimpleName());}finally{if(generation==g){out=null;closeSocket();}}try{Thread.sleep(1500);}catch(InterruptedException e){break;}}});worker.start();}
 void message(int g,String s){runOnUiThread(()->{if(generation==g&&status!=null){status.setText(s);status.setVisibility(s.isEmpty()?View.GONE:View.VISIBLE);}});}
 void receive(java.net.Socket s,Surface surface,int g)throws Exception{MediaCodec dec=null;boolean key=false;try{DataInputStream in=new DataInputStream(new BufferedInputStream(s.getInputStream()));while(running&&generation==g){Wire.Packet p=Wire.read(in);lastPacketAt=SystemClock.elapsedRealtime();if(p.type==Wire.PONG)continue;if(p.type==Wire.CONFIG){if(dec!=null){dec.release();dec=null;}DataInputStream d=new DataInputStream(new ByteArrayInputStream(p.data));int w=d.readInt(),h=d.readInt();if(w<2||h<2||w>4096||h>4096)throw new IOException("size");MediaFormat fmt=MediaFormat.createVideoFormat("video/avc",w,h);for(String k:new String[]{"csd-0","csd-1"}){int n=d.readInt();if(n<=0||n>65536)throw new IOException("csd");byte[] a=new byte[n];d.readFully(a);fmt.setByteBuffer(k,ByteBuffer.wrap(a));}dec=MediaCodec.createDecoderByType("video/avc");dec.configure(fmt,surface,null,0);dec.start();dec.setVideoScalingMode(MediaCodec.VIDEO_SCALING_MODE_SCALE_TO_FIT);key=false;runOnUiThread(()->{if(generation!=g)return;vw=w;vh=h;gesture=false;fitVideo();});}else if(p.type==Wire.FRAME&&dec!=null){ByteBuffer b=ByteBuffer.wrap(p.data);if(b.remaining()<12)throw new IOException("frame");long pts=b.getLong();int flags=b.getInt();if(!key&&(flags&MediaCodec.BUFFER_FLAG_KEY_FRAME)==0)continue;key=true;int n=dec.dequeueInputBuffer(100000);if(n<0){MediaCodec.BufferInfo pending=new MediaCodec.BufferInfo();int ready;while((ready=dec.dequeueOutputBuffer(pending,0))>=0)dec.releaseOutputBuffer(ready,true);n=dec.dequeueInputBuffer(100000);if(n<0)throw new IOException("decoder busy");}ByteBuffer dst=dec.getInputBuffer(n);dst.clear();if(dst.remaining()<b.remaining())throw new IOException("frame too large");int len=b.remaining();dst.put(b);dec.queueInputBuffer(n,0,len,pts,0);MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();while((n=dec.dequeueOutputBuffer(info,0))>=0)dec.releaseOutputBuffer(n,true);lastPacketAt=SystemClock.elapsedRealtime();message(g,"");}else throw new IOException("packet order");}}finally{if(dec!=null)dec.release();}}
 boolean touch(MotionEvent e){if(out==null||vw<=0||vh<=0)return true;float l=video.getLeft(),t=video.getTop(),w=video.getWidth(),h=video.getHeight();if(w<=0||h<=0)return true;float a=(e.getX()-l)/w,b=(e.getY()-t)/h;boolean inside=a>=0&&a<=1&&b>=0&&b<=1;switch(e.getActionMasked()){case MotionEvent.ACTION_DOWN:gesture=inside;x=a;y=b;down=SystemClock.uptimeMillis();break;case MotionEvent.ACTION_POINTER_DOWN:case MotionEvent.ACTION_CANCEL:gesture=false;break;case MotionEvent.ACTION_UP:if(gesture&&inside){byte[] data=ByteBuffer.allocate(20).putFloat(x).putFloat(y).putFloat(a).putFloat(b).putInt((int)Math.min(1500,SystemClock.uptimeMillis()-down)).array();DataOutputStream o=out;ScheduledExecutorService q=tx;if(o!=null&&q!=null&&!q.isShutdown())try{q.execute(()->{try{if(out==o)Wire.send(o,Wire.GESTURE,data);}catch(Exception ex){if(out==o)closeSocket();}});}catch(RejectedExecutionException ignored){}}gesture=false;break;}return true;}
 void closeSocket(){java.net.Socket s=socket;if(s!=null)try{s.close();}catch(Exception ignored){}}
 void stop(){running=false;generation++;gesture=false;out=null;closeSocket();if(tx!=null)tx.shutdownNow();if(worker!=null)worker.interrupt();vw=vh=0;}
 public void onBackPressed(){autoConnect=false;stop();setup();}protected void onStop(){reconnectHandler.removeCallbacks(reconnect);stop();super.onStop();}protected void onRestart(){super.onRestart();if(videoMode&&pairingClient.isPaired()){setup();connectSaved();}}protected void onResume(){super.onResume();reconnectHandler.removeCallbacks(reconnect);reconnectHandler.postDelayed(reconnect,3000);new Thread(()->{String message=UpdateStatus.describe(this,"client.apk");runOnUiThread(()->{if(!isDestroyed()&&!videoMode&&!pairingBusy&&pairingClient.isPaired()&&status!=null)status.setText(message);});}).start();}
 protected void onDestroy(){reconnectHandler.removeCallbacks(reconnect);if(updateWorker!=null)updateWorker.close();stop();super.onDestroy();}
}
