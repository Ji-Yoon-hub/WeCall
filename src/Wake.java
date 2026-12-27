package local.wecall;

import android.content.*;

public final class Wake extends BroadcastReceiver {
    public void onReceive(Context context, Intent intent) {
        if(AutoAnswerPlan.ACTION.equals(intent.getAction())){AutoAnswerPlan.run(context);return;}
        BluetoothPlan plan = BluetoothPlan.live;
        if (plan != null) plan.run();
    }
}
