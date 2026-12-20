package local.wecall;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import static local.wecall.HomeViews.*;

public final class About extends PrivateActivity {
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String value,int size,int color){
        TextView v=new TextView(this);
        v.setText(value);v.setTextColor(color);v.setTextSize(size);
        v.setGravity(Gravity.CENTER);v.setMinHeight(dp(48));
        return v;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        ScrollView scroll=new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        LinearLayout page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(18),dp(16),dp(18),dp(36));
        scroll.addView(page,-1,-2);
        TextView back=text("‹  返回",16,PINK);
        back.setOnClickListener(v->finish());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(80),dp(48));
        lp.gravity=Gravity.START;page.addView(back,lp);
        TextView title=text("关于我们",23,INK);
        title.setTypeface(Typeface.DEFAULT_BOLD);page.addView(title);
        ImageView icon=new ImageView(this);icon.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager()));
        LinearLayout.LayoutParams logo=new LinearLayout.LayoutParams(dp(96),dp(96));
        logo.topMargin=dp(32);page.addView(icon,logo);
        TextView studio=text("Ji-Yoon 工作室",21,INK);
        studio.setTypeface(Typeface.DEFAULT_BOLD);page.addView(studio);
        try {
            PackageInfo info=getPackageManager().getPackageInfo(getPackageName(),0);
            long code=android.os.Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;
            TextView version=text("版本 "+info.versionName+" ("+code+")",15,GRAY);
            version.setTextIsSelectable(true);
            page.addView(version);
        } catch(PackageManager.NameNotFoundException ignored) {
            page.addView(text("版本信息暂不可用",15,GRAY));
        }
        String address="jerome.deng77@gmail.com";
        TextView contact=text("联系我们："+address,15,PINK);
        contact.setTextIsSelectable(true);
        contact.setOnClickListener(v->{
            try{startActivity(new Intent(Intent.ACTION_SENDTO,Uri.parse("mailto:"+address)));}
            catch(ActivityNotFoundException absent){
                Toast.makeText(this,"未找到邮件应用，可长按复制邮箱",Toast.LENGTH_SHORT).show();
            }
        });
        page.addView(contact);
        setContentView(scroll);
    }
}
