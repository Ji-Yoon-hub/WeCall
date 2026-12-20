package local.wecall;

import android.app.*;
import android.os.Bundle;

public abstract class PrivateActivity extends Activity {
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        for(ActivityManager.AppTask task:getSystemService(ActivityManager.class).getAppTasks()){
            try { task.setExcludeFromRecents(true); }
            catch(IllegalArgumentException ignored){}
        }
    }

    protected final void askPermission(String permission,int code){
        requestPermissions(new String[]{permission},code);
    }
}
