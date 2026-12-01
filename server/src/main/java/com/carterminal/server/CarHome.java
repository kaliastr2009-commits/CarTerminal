package com.carterminal.server;
import android.app.Activity;
import android.os.Bundle;
import android.content.*;
import android.content.pm.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import android.graphics.Color;
import java.util.*;

public class CarHome extends Activity {
 private LinearLayout root;
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 @Override public void onCreate(Bundle b){super.onCreate(b);}
 @Override public void onResume(){super.onResume();immersive();render();}
 private void immersive(){getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);}
 @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused)immersive();}
 private void open(Intent i){try{startActivity(i);}catch(Exception e){Toast.makeText(this,"Не удалось открыть приложение",Toast.LENGTH_SHORT).show();}}
 private Button button(String label,Runnable action){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setMinHeight(dp(52));b.setOnClickListener(v->action.run());return b;}
 private void render(){
  root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(12),dp(8),dp(12),dp(8));root.setBackgroundColor(Color.rgb(20,27,38));setContentView(root);
  LinearLayout bar=new LinearLayout(this);root.addView(bar);
  bar.addView(button("CarTerminal",()->open(new Intent(this,MainActivity.class))),new LinearLayout.LayoutParams(0,-2,1));
  bar.addView(button("Настройки",()->open(new Intent(Settings.ACTION_SETTINGS))),new LinearLayout.LayoutParams(0,-2,1));
  bar.addView(button("Рабочий стол",()->open(new Intent(Settings.ACTION_HOME_SETTINGS))),new LinearLayout.LayoutParams(0,-2,1));
  TextView title=new TextView(this);title.setText("Приложения");title.setTextColor(Color.WHITE);title.setTextSize(20);root.addView(title);
  ScrollView scroll=new ScrollView(this);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);scroll.setClipToPadding(true);scroll.setFillViewport(false);scroll.addView(rows);scroll.post(()->scroll.scrollTo(0,0));
  PackageManager pm=getPackageManager();Intent q=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
  List<ResolveInfo> apps=new ArrayList<>(pm.queryIntentActivities(q,0));apps.sort(new ResolveInfo.DisplayNameComparator(pm));
  int columns=Math.max(3,Math.min(6,getResources().getConfiguration().screenWidthDp/130));int count=0;LinearLayout row=null;
  for(ResolveInfo a:apps){if(a.activityInfo.packageName.equals(getPackageName()))continue;
   if(count%columns==0){row=new LinearLayout(this);rows.addView(row);}
   final Intent launch=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(new ComponentName(a.activityInfo.packageName,a.activityInfo.name)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
   Button b=button(a.loadLabel(pm).toString(),()->open(launch));b.setTextSize(14);b.setMaxLines(2);b.setEllipsize(android.text.TextUtils.TruncateAt.END);
   android.graphics.drawable.Drawable icon=a.loadIcon(pm);icon.setBounds(0,0,dp(42),dp(42));b.setCompoundDrawables(null,icon,null,null);b.setCompoundDrawablePadding(dp(5));
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(100),1);lp.setMargins(dp(3),dp(3),dp(3),dp(3));row.addView(b,lp);count++;
  }
  if(row!=null)while(count%columns!=0){row.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));count++;}
 }
}
