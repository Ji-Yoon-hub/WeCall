package local.wecall;

import android.app.Dialog;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import static local.wecall.HomeViews.*;

/** Scrollable body with fixed actions, also used in landscape. */
final class Sheet extends Dialog {
    final LinearLayout body, footer;
    private final Context c;
    int dp(int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    GradientDrawable shape(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    LinearLayout group(boolean vertical) {
        LinearLayout v=new LinearLayout(c);v.setOrientation(vertical?1:0);
        if(!vertical)v.setGravity(Gravity.CENTER_VERTICAL);return v;
    }
    TextView text(String s,int size,int color,boolean bold){
        TextView v=new TextView(c);v.setText(s);v.setTextSize(size);v.setTextColor(color);
        if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setIncludeFontPadding(false);v.setLineSpacing(dp(3),1);return v;
    }
    Sheet(Context context,String title,String intro){
        super(context);c=context;requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout base=group(true);base.setBackground(shape(Color.WHITE,23));
        base.setPadding(dp(18),dp(19),dp(18),dp(16));
        base.addView(text(title,21,INK,true));
        ScrollView scroller=new ScrollView(c);scroller.setVerticalScrollBarEnabled(true);
        body=group(true);scroller.addView(body);
        base.addView(scroller,new LinearLayout.LayoutParams(-1,-2,1));
        TextView sub=text(intro,13,GRAY,false);
        sub.setPadding(0,dp(8),0,dp(10));body.addView(sub);
        footer=group(false);footer.setPadding(0,dp(14),0,0);base.addView(footer);
        setContentView(base);
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }
    void useList(View header,ListView rows){
        View scroll=(View)body.getParent();
        LinearLayout root=(LinearLayout)scroll.getParent();
        root.removeView(scroll);
        root.addView(header,1);
        root.addView(rows,2,new LinearLayout.LayoutParams(-1,dp(380),1));
    }
    @Override public void show(){
        super.show();
        int available=c.getResources().getDisplayMetrics().widthPixels;
        if(android.os.Build.VERSION.SDK_INT>=30){
            WindowMetrics metrics=c.getSystemService(WindowManager.class).getCurrentWindowMetrics();
            Insets edges=metrics.getWindowInsets().getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            available=metrics.getBounds().width()-edges.left-edges.right;
        }
        int width=Math.min(dp(476),available-dp(available<dp(360)?12:30));
        getWindow().setLayout(width,WindowManager.LayoutParams.WRAP_CONTENT);
    }
    TextView button(String title,int fg,int bg,Runnable click) {
        TextView v=text(title,14,fg,true);v.setGravity(Gravity.CENTER);
        v.setPadding(dp(10),dp(7),dp(10),dp(7));v.setMinHeight(dp(40));
        v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x22000000),
                shape(bg,12),null));
        v.setOnClickListener(z->click.run());return v;
    }
    TextView action(String s,boolean primary,Runnable click) {
        TextView v=button(s,primary?Color.WHITE:INK,primary?PINK:0xffeff1f5,click);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
        if(footer.getChildCount()>0)lp.leftMargin=dp(9);
        v.setMinHeight(dp(46));footer.addView(v,lp);return v;
    }
    LinearLayout item(LinearLayout parent) {
        LinearLayout r=group(false);r.setBackground(shape(0xfff6f7fa,13));
        r.setPadding(dp(10),dp(9),dp(8),dp(9));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(7);parent.addView(r,lp);return r;
    }
    TextView itemLabel(LinearLayout r,String value) {
        TextView v=text(value,15,INK,true);v.setPadding(0,0,dp(4),0);
        r.addView(v,new LinearLayout.LayoutParams(0,-2,1));return v;
    }
    void gap(LinearLayout r){r.addView(new View(c),dp(6),1);}
    void warn(String s){Toast.makeText(c,s,Toast.LENGTH_SHORT).show();}
}
