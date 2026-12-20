package local.wecall;
import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.media.*;
import android.os.*;
import android.provider.Settings;
import android.view.accessibility.*;
import java.util.*;

final class BluetoothPlan extends BroadcastReceiver implements BluetoothProfile.ServiceListener {
 static BluetoothPlan live;
 long alarmAt;
 void arm(long when){
  if(when==alarmAt)return;
  AlarmManager manager=c.getSystemService(AlarmManager.class);
  PendingIntent pi=PendingIntent.getBroadcast(c,42,new Intent(c,Wake.class),PendingIntent.FLAG_IMMUTABLE);
  if(when==0)manager.cancel(pi);
  else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,pi);
  alarmAt=when;
 }
 final Listener c;
 final SharedPreferences p;
 final Handler h=new Handler(Looper.getMainLooper());
 final Map<Integer,BluetoothProfile> profiles=new HashMap<>();
 BluetoothAdapter adapter;
 final Runnable tick=this::run;
 boolean bound,closed;
 long last,until;
 String target;
 boolean disconnect;
 static boolean granted(Context c){return Build.VERSION.SDK_INT<31||c.checkSelfPermission("android.permission.BLUETOOTH_CONNECT")==0;}
 static String name(BluetoothDevice d){
  String n=Build.VERSION.SDK_INT>=30?d.getAlias():null;
  return n==null?d.getName():n;
 }
 static boolean externalAudio(Context c){
  for(AudioDeviceInfo d:c.getSystemService(AudioManager.class).getDevices(AudioManager.GET_DEVICES_OUTPUTS)){
   switch(d.getType()){
    case AudioDeviceInfo.TYPE_WIRED_HEADSET:
    case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
    case AudioDeviceInfo.TYPE_USB_HEADSET:
    case AudioDeviceInfo.TYPE_USB_DEVICE:
    case AudioDeviceInfo.TYPE_USB_ACCESSORY:
    case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:
    case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
    case AudioDeviceInfo.TYPE_HEARING_AID:
    case AudioDeviceInfo.TYPE_BLE_HEADSET:
    case AudioDeviceInfo.TYPE_BLE_SPEAKER:
    case AudioDeviceInfo.TYPE_BLE_BROADCAST:return true;
   }
  }
  if(granted(c))try{
   BluetoothAdapter a=c.getSystemService(BluetoothManager.class).getAdapter();
   if(a!=null)for(int i:new int[]{1,2,22})if((i!=22||Build.VERSION.SDK_INT>=33)&&a.getProfileConnectionState(i)==2)return true;
  }catch(RuntimeException ignored){}
  return false;
 }
 BluetoothPlan(Listener l,SharedPreferences prefs){
  live=this;
  for(Class<?> type:new Class[]{BluetoothHeadset.class,BluetoothA2dp.class})
   for(String method:new String[]{"connect","disconnect"}){
    boolean visible=true;
    try{type.getMethod(method,BluetoothDevice.class);}catch(Exception unavailable){visible=false;}
    Listener.trace("BT API "+type.getSimpleName()+" "+method+" visible="+visible);
   }
  c=l;p=prefs;adapter=c.getSystemService(BluetoothManager.class).getAdapter();
  IntentFilter filter=new IntentFilter(Intent.ACTION_TIME_TICK);
  for(String a:new String[]{Intent.ACTION_TIME_CHANGED,Intent.ACTION_TIMEZONE_CHANGED,Intent.ACTION_USER_PRESENT,BluetoothAdapter.ACTION_STATE_CHANGED,BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED})filter.addAction(a);
  if(Build.VERSION.SDK_INT>=33)c.registerReceiver(this,filter,Context.RECEIVER_EXPORTED);else c.registerReceiver(this,filter);
  schedule();
 }
 void close(){closed=true;if(live==this){live=null;arm(0);}c.unregisterReceiver(this);h.removeCallbacksAndMessages(null);
  for(int i:new ArrayList<>(profiles.keySet()))adapter.closeProfileProxy(i,profiles.get(i));profiles.clear();}
 public void onReceive(Context x,Intent i){schedule();}
 public void onServiceConnected(int i,BluetoothProfile proxy){if(closed){adapter.closeProfileProxy(i,proxy);return;}profiles.put(i,proxy);schedule();}
 public void onServiceDisconnected(int i){profiles.remove(i);}
 void schedule(){h.removeCallbacks(tick);h.postDelayed(tick,350);}
 void status(String s){if(!s.equals(p.getString("bt_status","")))p.edit().putString("bt_status",s).apply();}
 void run(){
  if(closed)return;
  h.removeCallbacks(tick);
  boolean saved=p.contains("bt_restore"),enabled=p.getBoolean("bt_on",false);
  if(!enabled&&!saved){arm(0);return;}
  Set<String> slots=p.getStringSet("bt_slots",Collections.emptySet());
  Calendar clock=Calendar.getInstance();
  long next=Long.MAX_VALUE;
  if(enabled)for(String slot:slots)for(String edge:slot.split("-")){
   int minute=Integer.parseInt(edge);
   Calendar at=(Calendar)clock.clone();
   at.set(Calendar.HOUR_OF_DAY,minute/60);at.set(Calendar.MINUTE,minute%60);
   at.set(Calendar.SECOND,0);at.set(Calendar.MILLISECOND,0);
   if(!at.after(clock))at.add(Calendar.DATE,1);
   next=Math.min(next,at.getTimeInMillis());
  }
  arm(next==Long.MAX_VALUE?0:next);
  if(!granted(c)||adapter==null){status("等待附近设备授权");return;}
  Calendar cal=Calendar.getInstance();
  boolean active=enabled&&Times.active(p.getStringSet("bt_slots",Collections.emptySet()),cal.get(11)*60+cal.get(12));
  if(!active&&!saved){until=0;status("等待下个时段");return;}
  h.postDelayed(tick,30000);
  try{
   if(!adapter.isEnabled()){until=0;status("请先打开系统蓝牙");return;}
   if(!bound){
    bound=true;
    for(int i:new int[]{1,2})adapter.getProfileProxy(c,this,i);
    if(Build.VERSION.SDK_INT>=33)adapter.getProfileProxy(c,this,22);
    return;
   }
   if(!profiles.containsKey(1)||!profiles.containsKey(2)){status("等待蓝牙服务");return;}
   String selected=p.getString("bt_mac","");
   String addr=p.getString("bt_restore",selected);
   boolean restoring=!active||!selected.equals(addr);
   BluetoothDevice device=adapter.getRemoteDevice(addr);
   if(device.getBondState()!=BluetoothDevice.BOND_BONDED){status("设备未配对");return;}
   Set<String> live=new HashSet<>();
   for(BluetoothProfile profile:profiles.values())for(BluetoothDevice d:profile.getConnectedDevices())live.add(d.getAddress());
   boolean connected=live.contains(addr);
   if(!saved){
    p.edit().putString("bt_restore",addr).putBoolean("bt_was",connected).apply();
    last=0;
   }
   boolean want=!restoring||p.getBoolean("bt_was",false);
   if(connected==want){
    until=0;
    if(restoring){p.edit().remove("bt_restore").remove("bt_was").apply();status("已恢复原状态");if(active)schedule();}
    else status("已连接");
    return;
   }
   if(c.getSystemService(AudioManager.class).getMode()!=AudioManager.MODE_NORMAL){status("通话结束后执行");return;}
   if(want&&!live.isEmpty()){status("其他蓝牙音频设备正在使用");return;}
   long now=SystemClock.elapsedRealtime();
   if(last!=0&&now-last<24000&&disconnect==!want)return;
   last=now;disconnect=!want;
   boolean sent=false;
   for(BluetoothProfile profile:profiles.values()){
    try{
     if(profile.getConnectionState(device)==(want?0:2))
      sent|=Boolean.TRUE.equals(profile.getClass().getMethod(want?"connect":"disconnect",BluetoothDevice.class).invoke(profile,device));
    }catch(ReflectiveOperationException|RuntimeException ignored){}
   }
   if(sent){status(want?"正在连接":"正在恢复");return;}
   if(c.getSystemService(KeyguardManager.class).isDeviceLocked()){status("系统限制，解锁后重试");last=0;return;}
   target=name(device);
   if(target==null||target.trim().isEmpty())return;
   int matches=0;
   for(BluetoothDevice d:adapter.getBondedDevices())if(target.equals(name(d)))matches++;
   if(matches!=1){status("设备重名，请修改蓝牙名称");return;}
   String key=addr+want;
   if(key.equals(lastPanel)&&now-panelAt<300000){status("等待设备连接状态更新");return;}
   lastPanel=key;panelAt=now;
   until=now+5500;
   status("正在通过蓝牙设置操作");
   c.startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS).setPackage("com.android.settings").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  }catch(RuntimeException error){status("设备不可用，请检查授权");}
 }
 String lastPanel="";
 long panelAt;
 void event(AccessibilityEvent e){
  if(SystemClock.elapsedRealtime()>until||target==null||c.getSystemService(KeyguardManager.class).isDeviceLocked())return;
  AccessibilityNodeInfo root=c.getRootInActiveWindow();
  if(root==null||!"com.android.settings".equals(root.getPackageName())||root.findAccessibilityNodeInfosByText("蓝牙").isEmpty())return;
  AccessibilityNodeInfo row=null;
  for(AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByText(target)){
   if(!target.equals(Listener.label(n))||!n.isVisibleToUser())continue;
   if(row!=null)return;
   row=n;
  }
  for(int i=0;i<4&&row!=null;i++,row=row.getParent()){
   if(!row.isClickable()||!row.isEnabled())continue;
   if(!row.findAccessibilityNodeInfosByText("正在连接").isEmpty()||!row.findAccessibilityNodeInfosByText("配对请求").isEmpty())return;
   boolean live=!row.findAccessibilityNodeInfosByText("已连接").isEmpty();
   if(disconnect!=live)return;
   if(!live&&row.findAccessibilityNodeInfosByText("已配对").isEmpty()&&root.findAccessibilityNodeInfosByText("已配对").isEmpty())return;
   until=0;
   row.performAction(AccessibilityNodeInfo.ACTION_CLICK);return;
  }
 }
}
