package local.wecall;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.accessibility.*;
import android.widget.*;

public class Demo extends Activity {
    static Demo active;
    TextView result;
    LinearLayout box;
    boolean clicked, received, popupClicked;
    public static class Result extends BroadcastReceiver {
        public void onReceive(Context c, Intent i) {
            if (active != null) {
                android.util.Log.i("WeCallSelf","callback="+i.getAction());
                active.received=true;
                active.report();
            }
        }
    }
    void report() {
        String s="模拟界面点击"+(clicked?"成功":"未收到")+" · 模拟通知回调"+(received?"成功":"未收到");
        s+=" · 悬浮窗"+(popupClicked?"成功":"未收到"); result.setText(s);
        android.util.Log.i("WeCallSelf",s+" service="+Quick.connected+" mode="+Quick.state(getSharedPreferences("options",0)));
    }
    protected void onResume() { super.onResume(); active=this; }
    protected void onPause() { active=null; super.onPause(); }
    public void onCreate(Bundle b) {
        super.onCreate(b);
        box=new LinearLayout(this);
        box.setPadding(48,160,48,48);
        box.setOrientation(1);
        setContentView(box);
        result=new TextView(this);
        box.addView(result);
        TextView title=new TextView(this);
        title.setText("自检（不拨号）· 请先开启语音自动接听");
        box.addView(title);
        TextView invite=new TextView(this);
        invite.setText("邀请你语音通话...");
        box.addView(invite);
        for(String s:new String[]{"拒绝","接听"}) {
            Button v=new Button(this);
            v.setText(s);
            box.addView(v);
            v.setOnClickListener(x -> {
                clicked=s.equals("接听");
                v.setEnabled(false);
                report();
            });
        }
        box.postDelayed(()->{
            if (active!=this) return;
            report();
            Notification n=new Notification.Builder(this,"simulation")
                .setCategory(Notification.CATEGORY_CALL).setContentText("邀请你语音通话...")
                .addAction(0,"接听",PendingIntent.getBroadcast(this,0,new Intent(this,Result.class),
                    PendingIntent.FLAG_IMMUTABLE)).build();
            int route = getIntent().getIntExtra("variant",0);
            if (route>=5 && route<=8) {
                PendingIntent body=PendingIntent.getBroadcast(this,5,
                        new Intent(this,Result.class).setAction("body"),PendingIntent.FLAG_IMMUTABLE);
                PendingIntent full=PendingIntent.getBroadcast(this,6,
                        new Intent(this,Result.class).setAction("full"),PendingIntent.FLAG_IMMUTABLE);
                n.actions=null;
                n.contentIntent=route==7?null:body;
                n.fullScreenIntent=route==5?body:full;
                if(route==6) body.cancel();
                if(route==8) n.category=Notification.CATEGORY_MESSAGE;
            }
            AccessibilityEvent event=AccessibilityEvent.obtain(AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED);
            event.setPackageName(getPackageName());
            event.setClassName(Notification.class.getName());
            event.setParcelableData(n);
            AccessibilityManager m=getSystemService(AccessibilityManager.class);
            if(m.isEnabled()) m.sendAccessibilityEvent(event);
        },1800);
        box.postDelayed(()->{
            if(active!=this) return;
            LinearLayout panel=new LinearLayout(this);
            panel.setOrientation(1);
            panel.setBackgroundColor(0xffffffff);
            TextView text=new TextView(this);
            int variant=getIntent().getIntExtra("variant",0);
            text.setText(variant==1?"邀请你视频通话...":variant==2?"邀请你多人通话...":"邀请你语音通话...");
            text.setId(getResources().getIdentifier("kg6","id",getPackageName()));
            panel.addView(text);
            PopupWindow popup=new PopupWindow(panel,-1,-2,false);
            for(String name:new String[]{"拒绝","接听"}) {
                LinearLayout group=new LinearLayout(this);
                ImageButton image=new ImageButton(this);
                image.setId(getResources().getIdentifier(name.equals("接听")?"kfp":"kg4","id",getPackageName()));
                image.setImageResource(android.R.drawable.sym_action_call);
                image.setOnClickListener(v->{
                    popupClicked=name.equals("接听");
                    android.util.Log.i("WeCallSelf","card callback="+name);
                    popup.dismiss();
                    report();
                });
                group.addView(image);


                // Icon-only card mirrors the WeChat 8.0.70 controls.
                panel.addView(group);
            }
            if(variant==3 || variant==4) {
                LinearLayout small=new LinearLayout(this);
                small.setBackgroundColor(0xffffffff);
                ImageView icon=new ImageView(this);
                icon.setId(getResources().getIdentifier("kfq","id",getPackageName()));
                icon.setImageResource(android.R.drawable.sym_action_call);
                small.addView(icon);
                TextView hint=new TextView(this);
                hint.setText("邀请你语音通话...");
                hint.setId(getResources().getIdentifier("kg7","id",getPackageName()));
                small.addView(hint);
                PopupWindow compact=new PopupWindow(small,-1,-2,false);
                small.setOnClickListener(v->{
                    compact.dismiss();
                    android.util.Log.i("WeCallSelf","compact expanded "+variant);
                    if(variant==3) popup.showAtLocation(box,android.view.Gravity.TOP,0,120);
                    else {
                        box.removeAllViews();
                        box.addView(panel);
                        for(String name:new String[]{"拒绝","接听"}) {
                            Button button=new Button(this);
                            button.setText(name);
                            button.setOnClickListener(x->{
                                popupClicked=name.equals("接听");
                                box.removeAllViews();
                                box.addView(result);
                                report();
                            });
                            box.addView(button);
                        }
                        panel.removeViews(1,2);
                    }
                });
                compact.showAtLocation(box,android.view.Gravity.TOP,0,120);
                box.postDelayed(compact::dismiss,1900);
            } else popup.showAtLocation(box,android.view.Gravity.TOP,0,120);
            box.postDelayed(()->{popup.dismiss();report();android.util.Log.i("WeCallSelf","variant="+variant+" answered="+popupClicked);},2000);
        },2800);
    }
}
