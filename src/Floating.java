package local.wecall;

import android.app.KeyguardManager;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.TextView;

final class Floating {
    private final Context c;
    private final SharedPreferences p;
    private final WindowManager wm;
    private final WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
    private TextView view;
    private TextView progress;
    private final Runnable clearProgress=this::hideProgress;
    void hideProgress(){
        if(progress==null)return;
        progress.removeCallbacks(clearProgress);
        wm.removeViewImmediate(progress);
        progress=null;
    }
    void showProgress(String label,int duration){
        if(!Quick.connected || p.getBoolean("float",true) || !Monitor.enabled(p))return;
        if(progress==null){
            TextView text=new TextView(c);
            text.setText(label);
            text.setTextSize(14);
            text.setTextColor(Color.WHITE);
            text.setPadding(dp(16),dp(8),dp(16),dp(8));
            text.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            GradientDrawable bg=new GradientDrawable();
            bg.setColor(0xee55394a);bg.setCornerRadius(dp(22));text.setBackground(bg);
            WindowManager.LayoutParams params=new WindowManager.LayoutParams(-2,-2,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    PixelFormat.TRANSLUCENT);
            params.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;
            params.y=dp(14);
            params.setTitle("自动接听提示");
            try{wm.addView(text,params);}
            catch(WindowManager.BadTokenException | SecurityException e){return;}
            progress=text;
        }
        progress.setText(label);
        progress.removeCallbacks(clearProgress);
        progress.postDelayed(clearProgress,duration);
    }
    private float downX,downY;
    private int oldX,oldY;
    private final FloatPress press=new FloatPress();
    private final Runnable hold=()->{
        if(press.timeout(android.os.SystemClock.uptimeMillis())==FloatPress.Result.HOLD
                && view!=null && view.isAttachedToWindow() && !locked())view.performLongClick();
    };
    private static Floating current;
    private boolean home;
    static void homeVisible(boolean visible) {
        if(current!=null){current.home=visible;current.update();}
    }
    Floating(Context context, SharedPreferences prefs) {
        c=context; p=prefs;
        current=this;
        home=Main.visible;
        wm=c.getSystemService(WindowManager.class);
        lp.type=WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
        lp.flags=WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        lp.format=PixelFormat.TRANSLUCENT;
        lp.gravity=Gravity.TOP|Gravity.LEFT;
        resize();
        lp.setTitle("微信来电助手开关");
    }
    private int dp(int d){return Math.round(c.getResources().getDisplayMetrics().density*d);}
    private int width(){return c.getResources().getDisplayMetrics().widthPixels;}
    private int height(){return c.getResources().getDisplayMetrics().heightPixels;}
    private void resize(){
        lp.width=dp(66);lp.height=dp(48);
    }
    void configurationChanged(){
        remove();resize();update();
    }
    private int savedY(){
        float prior=p.getInt("floatY",height()/3)/(float)Math.max(1,height());
        return y(Math.round(p.getFloat("floatFraction",prior)*height()));
    }
    private int end(){return Math.max(dp(5),width()-lp.width-dp(5));}
    private int y(int value){return LayoutSpec.position(value/(float)Math.max(1,height()),height(),dp(12),lp.height+dp(106));}
    private boolean locked(){return c.getSystemService(KeyguardManager.class).isKeyguardLocked();}
    void remove(){
        if(view!=null){
            view.removeCallbacks(hold);
            press.cancel();
            wm.removeViewImmediate(view);view=null;
        }
        if(!Quick.connected){
            hideProgress();
            if(current==this)current=null;
        }
    }
    void update(){
        if(!p.getBoolean("float",true) || !Quick.connected){remove();return;}
        hideProgress();
        if(view==null){
            view=new TextView(c);
            view.setGravity(Gravity.CENTER);
            view.setMaxLines(1);
            view.setAutoSizeTextTypeUniformWithConfiguration(13,17,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            view.setPadding(dp(4),0,dp(4),0);
            view.setTypeface(Typeface.DEFAULT_BOLD);
            view.setElevation(dp(4));
            lp.x=p.getBoolean("floatLeft",false)?dp(5):end();
            lp.y=savedY();
            view.setOnClickListener(v->{
                if(!locked()) Options.toggle(p);
            });
            view.setOnLongClickListener(v->{
                if(!locked()){
                    c.startActivity(new Intent(c,Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                            | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                }
                return true;
            });
            view.setOnTouchListener((v,e)->{
                float dx=e.getRawX()-downX,dy=e.getRawY()-downY;
                boolean moved=Math.hypot(dx,dy)>ViewConfiguration.get(c).getScaledTouchSlop();
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        v.removeCallbacks(hold);
                        downX=e.getRawX();downY=e.getRawY();oldX=lp.x;oldY=lp.y;
                        int timeout=ViewConfiguration.getLongPressTimeout();
                        press.down(e.getDownTime(),timeout);
                        v.postDelayed(hold,Math.max(0L,e.getDownTime()+timeout-android.os.SystemClock.uptimeMillis()));
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if(press.move(moved)){
                            v.removeCallbacks(hold);
                            lp.x=Math.max(dp(5),Math.min(end(),oldX+(int)dx));
                            lp.y=y(oldY+(int)dy);
                            wm.updateViewLayout(v,lp);
                        }
                        return true;
                    case MotionEvent.ACTION_POINTER_DOWN:
                    case MotionEvent.ACTION_CANCEL:
                        v.removeCallbacks(hold);
                        if(press.dragging()){
                            lp.x=oldX;lp.y=oldY;
                            wm.updateViewLayout(v,lp);
                        }
                        press.cancel();
                        return true;
                    case MotionEvent.ACTION_UP:
                        v.removeCallbacks(hold);
                        FloatPress.Result result=press.up(e.getEventTime(),moved);
                        if(result==FloatPress.Result.TAP)v.performClick();
                        if(result==FloatPress.Result.HOLD)v.performLongClick();
                        if(result!=FloatPress.Result.DRAG)return true;
                        lp.x=oldX+Math.round(dx);
                        lp.y=oldY+Math.round(dy);
                        boolean left=lp.x+lp.width/2<width()/2;
                        lp.x=left?dp(5):end();lp.y=y(lp.y);
                        wm.updateViewLayout(v,lp);
                        p.edit().putBoolean("floatLeft",left).putFloat("floatFraction",lp.y/(float)Math.max(1,height())).apply();
                        return true;
                }
                return true;
            });
            try {wm.addView(view,lp);}
            catch(WindowManager.BadTokenException | SecurityException e){view=null;return;}
        }
        if(!press.dragging()) {
            lp.x=p.getBoolean("floatLeft",false)?dp(5):end();
            lp.y=home && !p.contains("floatFraction") && !p.contains("floatY")?y(height()):savedY();
            wm.updateViewLayout(view,lp);
        }
        boolean enabled=Monitor.enabled(p);
        GradientDrawable shape=new GradientDrawable();
        shape.setCornerRadius(lp.height/2f);
        shape.setStroke(dp(2),0xf0ffffff);
        shape.setColor(enabled?0xf0985572:0xf0555d70);
        view.setBackground(shape);
        view.setTextColor(Color.WHITE);
        view.setText(enabled?"● 开":"○ 关");
        view.setContentDescription((enabled?"暂停自动接听":"开启自动接听")+"，长按返回主页");
    }
}
