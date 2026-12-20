package local.wecall;

import android.content.SharedPreferences;

final class Options {
    static int selected(SharedPreferences p) {
        return Modes.selected(p.getBoolean("paused",false),p.getBoolean("语音",false),p.getBoolean("视频",false));
    }
    static boolean voice(SharedPreferences p) {return (selected(p)&Modes.VOICE)!=0;}
    static void change(SharedPreferences p,int channel,boolean enable) {
        int before=selected(p);
        int saved=Modes.selected(false,p.getBoolean("语音",false),p.getBoolean("视频",false));
        int after=Modes.change(before,saved,channel,enable);
        SharedPreferences.Editor e=p.edit().putBoolean("paused",after==0);
        // Preserve the last explicit choice, including video-only, across a pause.
        if(after!=0) e.putBoolean("语音",(after&Modes.VOICE)!=0)
                .putBoolean("视频",(after&Modes.VIDEO)!=0);
        e.apply();
        Quick.refresh();
    }
    static void toggle(SharedPreferences p) {change(p,Modes.BOTH,selected(p)==0);}
}
