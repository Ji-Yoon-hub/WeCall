package local.wecall;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.*;

final class HomeViews {
    static final int PINK=0xff99506c, INK=0xff272d3e, GRAY=0xff62697a;
    static final class Toggle extends CompoundButton {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean hero;
        Toggle(Context c,boolean large){
            super(c);
            hero=large;
            setButtonDrawable(null);
            setBackground(null);
            setSaveEnabled(false);
            setClickable(true);
        }
        @Override public CharSequence getAccessibilityClassName(){return Switch.class.getName();}
        @Override protected void onDraw(Canvas canvas) {
            float d=getResources().getDisplayMetrics().density;
            float w=getWidth(),h=(hero?36:29)*d,cy=getHeight()/2f,r=h/2;
            boolean on=isChecked();
            paint.setColor(on?(hero?0xfff2dce5:PINK):(hero?0x66ffffff:0xffe2e5ec));
            canvas.drawRoundRect(0,cy-r,w,cy+r,r,r,paint);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(on?w-r:r,cy,r-3*d,paint);
            paint.setColor(hero?(on?0xff6f344e:0xffffffff):(on?Color.WHITE:0xff555f71));
            paint.setTextSize(d*(hero?15:12));
            paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(on?"开":"关",on?(w-h)/2+d:(w+h)/2-d,cy-(paint.ascent()+paint.descent())/2,paint);
        }
        @Override public void setChecked(boolean v){
            super.setChecked(v);
            if(android.os.Build.VERSION.SDK_INT>=30)setStateDescription(v?"已开启":"已关闭");
            invalidate();
        }
    }
    static final class Hero extends LinearLayout {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean active;
        Hero(Context context){
            super(context);setWillNotDraw(false);
            setOrientation(VERTICAL);
        }
        void active(boolean on){
            if(active==on && getBackground()!=null)return;
            active=on;
            GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                on?new int[]{0xff424b68,0xff76617a}:new int[]{0xff555d70,0xff70788b});
            d.setCornerRadius(24*getResources().getDisplayMetrics().density);
            setBackground(d);setClipToOutline(true);invalidate();
        }
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(getResources().getDisplayMetrics().density);
            p.setColor(0x1affffff);
            for(int i=0;i<6;i++)c.drawCircle(getWidth()*.96f,getHeight()*.14f,
                    getHeight()*(.29f+.12f*i),p);
        }
    }
    static final class Icon extends View {
        final int kind;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Icon(Context c,int k){super(c);kind=k;}
        private void line(Canvas c,float a,float b,float x,float y){c.drawLine(a,b,x,y,p);}
        @Override protected void onDraw(Canvas c){
            c.scale(getWidth()/36f,getHeight()/36f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(kind==1?0xffe9edf8:kind==3?0xfff4ede6:0xfff3eaf0);
            c.drawRoundRect(0,0,36,36,12,12,p);
            p.setColor(kind==1?0xff99506c:kind==3?0xff946342:PINK);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.9f);
            p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
            Path path=new Path();
            switch(kind) {
                case 0:
                    for(int i=0;i<5;i++){int half=new int[]{2,5,9,6,3}[i];line(c,10+4*i,18-half,10+4*i,18+half);}
                    break;
                case 1:
                    c.drawRoundRect(8,11,21,25,3,3,p);
                    path.moveTo(21,16);path.lineTo(28,12);path.lineTo(28,24);path.lineTo(21,20);c.drawPath(path,p);
                    break;
                case 2:
                    path.moveTo(9,15);path.lineTo(13,15);path.lineTo(18,10);path.lineTo(18,26);
                    path.lineTo(13,21);path.lineTo(9,21);path.close();c.drawPath(path,p);
                    c.drawArc(12,12,24,24,-40,80,false,p);c.drawArc(9,9,28,27,-42,84,false,p);
                    break;
                case 3:
                    c.drawCircle(16,14,4,p);c.drawArc(8,21,24,31,180,180,false,p);
                    line(c,22,16,24,18);line(c,24,18,28,13);break;
                case 4:
                    c.drawRoundRect(9,8,24,28,4,4,p);line(c,15,25,18,25);
                    p.setStyle(Paint.Style.FILL);c.drawCircle(25,15,4,p);break;
                case 5:
                    path.moveTo(11,12);path.lineTo(24,23);path.lineTo(17,28);path.lineTo(17,8);
                    path.lineTo(24,13);path.lineTo(11,24);c.drawPath(path,p);break;
                default:
                    path.moveTo(18,8);path.lineTo(26,11);path.lineTo(26,17);path.quadTo(26,24,18,28);
                    path.quadTo(10,24,10,17);path.lineTo(10,11);path.close();c.drawPath(path,p);
                    line(c,14,17,17,20);line(c,17,20,22,15);
            }
        }
    }
}
