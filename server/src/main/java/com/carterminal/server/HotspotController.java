package com.carterminal.server;
import android.content.*;
import android.os.*;
import android.view.accessibility.AccessibilityNodeInfo;
import com.carterminal.common.CarLog;
public final class HotspotController implements AutoCloseable {
 private final Context context;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private int attempts;
 private boolean active;
 public HotspotController(Context c){context=c;}
 public void start(){close();active=true;attempts=0;check.run();}
 private final Runnable check=new Runnable(){public void run(){
  if(!active)return;
  Intent battery=context.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
  if(battery==null||battery.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)==0){close();return;}
  if(HotspotState.read(context)==HotspotState.State.ON){close();return;}
  if(attempts++>=3){CarLog.add(context,"Hotspot: manual recovery required");close();return;}
  Touch service=Touch.instance;
  if(service!=null){
   AccessibilityNodeInfo root=service.getRootInActiveWindow();
   if(root!=null){try{if("com.android.settings".contentEquals(root.getPackageName()))enable(root);}finally{root.recycle();}}
  }
  handler.postDelayed(this,3000L);
 }};
 private boolean enable(AccessibilityNodeInfo node){
  CharSequence label=node.getText();
  if(label==null)label=node.getContentDescription();
  if(label!=null&&node.isCheckable()&&!node.isChecked()&&node.isEnabled()&&node.isClickable()){
   String name=label.toString().trim().toLowerCase(java.util.Locale.ROOT);
   if(name.equals("portable hotspot")||name.equals("wi-fi hotspot")||name.equals("точка доступа wi-fi")||name.equals("портативная точка доступа")){
    boolean clicked=node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    if(clicked)CarLog.add(context,"Hotspot: enable requested");
    return clicked;
   }
  }
  for(int i=0;i<node.getChildCount();i++){AccessibilityNodeInfo child=node.getChild(i);if(child!=null){try{if(enable(child))return true;}finally{child.recycle();}}}
  return false;
 }
 public void close(){active=false;handler.removeCallbacks(check);}
}
