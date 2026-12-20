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
    private float downX,downY;
    private int oldX,oldY;
    private boolean moving;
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
        moving=false;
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
            moving=false;
            wm.removeViewImmediate(view);view=null;
        }
        if(!Quick.connected && current==this)current=null;
    }
    void update(){
        if(!p.getBoolean("float",true) || !Quick.connected){remove();return;}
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
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        downX=e.getRawX();downY=e.getRawY();oldX=lp.x;oldY=lp.y;
                        moving=false;

                        return true;
                    case MotionEvent.ACTION_MOVE:

                        if(!moving && Math.hypot(dx,dy)>ViewConfiguration.get(c).getScaledTouchSlop()){
                            moving=true;
                        }
                        if(moving) {
                            lp.x=Math.max(dp(5),Math.min(end(),oldX+(int)dx));
                            lp.y=y(oldY+(int)dy);
                            wm.updateViewLayout(v,lp);
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        moving=false;
                        lp.x=oldX;lp.y=oldY;
                        wm.updateViewLayout(v,lp);
                        return true;
                    case MotionEvent.ACTION_UP:
                        if(!moving && Math.hypot(dx,dy)<=ViewConfiguration.get(c).getScaledTouchSlop()){
                            if(e.getEventTime()-e.getDownTime()>=ViewConfiguration.getLongPressTimeout())
                                v.performLongClick();
                            else v.performClick();
                            return true;
                        }
                        moving=false;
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
        if(!moving) {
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
