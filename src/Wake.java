package local.wecall;

import android.content.*;

public final class Wake extends BroadcastReceiver {
    public void onReceive(Context context, Intent intent) {
        BluetoothPlan plan = BluetoothPlan.live;
        if (plan != null) plan.run();
    }
}
