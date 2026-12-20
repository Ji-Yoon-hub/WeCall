package local.wecall;
import android.service.quicksettings.*;
import android.content.*;
import android.os.Build;

public class Quick extends TileService {
    static boolean connected;
    static Quick visible;
    static void refresh() {
        if (visible != null) visible.update();
    }
    public void onStartListening() { visible=this; update(); }
    public void onStopListening() { if (visible==this) visible=null; }
    static String state(SharedPreferences p) {
        if (!connected) return "服务未连接";
        boolean a=p.getBoolean("语音",false), v=p.getBoolean("视频",false);
        if (!a && !v) return "未选择通话类型";
        if (p.getBoolean("paused",false)) return "已暂停";
        return a && v ? "语音和视频" : a ? "仅语音" : "仅视频";
    }
    void update() {
        Tile t=getQsTile();
        if (t==null) return;
        SharedPreferences p=getSharedPreferences("options",0);
        boolean ready=connected;
        t.setState(!ready ? Tile.STATE_UNAVAILABLE :
                Monitor.enabled(p) ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        if (Build.VERSION.SDK_INT>=29) t.setSubtitle(state(p));
        t.updateTile();
    }
    public void onClick() {
        if (isLocked()) { unlockAndRun(this::toggle); return; }
        toggle();
    }
    void toggle() {
        SharedPreferences p=getSharedPreferences("options",0);
        if (connected) Options.toggle(p);
        update();
    }
}
