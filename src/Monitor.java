package local.wecall;

import android.app.*;
import android.content.*;
import android.os.*;

public final class Monitor extends Service {
    private static final String CHANNEL = "call_monitor";
    static boolean running, notifiedCalls;
    static boolean enabled(SharedPreferences p) {
        return Quick.connected && Options.selected(p)!=0
                && (!p.getBoolean("restricted",false) || !p.getStringSet("names",java.util.Collections.emptySet()).isEmpty());
    }

    private static boolean needed(SharedPreferences p){
        return enabled(p)|| Quick.connected && (p.getBoolean("bt_on",false)||p.contains("bt_restore"));
    }
    static void sync(Context c) {
        Intent service = new Intent(c, Monitor.class);
        if (!needed(c.getSharedPreferences("options", MODE_PRIVATE))) {
            c.stopService(service);
        } else if (!running || notifiedCalls!=enabled(c.getSharedPreferences("options",0))) {
            try {
                c.startForegroundService(service);
            } catch (IllegalStateException | SecurityException e) {
                Listener.trace("monitor start denied " + e.getClass().getSimpleName());
            }
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel channel = new NotificationChannel(
                CHANNEL, "自动接听运行状态", NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        nm.createNotificationChannel(channel);
        PendingIntent settings = PendingIntent.getActivity(this, 0, new Intent(this, Main.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS),
                PendingIntent.FLAG_IMMUTABLE);
        PendingIntent pause = PendingIntent.getService(this, 1,
                new Intent(this, Monitor.class).setAction("local.wecall.PAUSE"),
                PendingIntent.FLAG_IMMUTABLE);
        if (intent != null && "local.wecall.PAUSE".equals(intent.getAction())) {
            Options.change(getSharedPreferences("options", MODE_PRIVATE),Modes.BOTH,false);
        }
        boolean calls=enabled(getSharedPreferences("options",0));
        Notification.Builder b = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.sym_action_call)
                .setContentTitle(calls?"微信自动接听已开启":"蓝牙定时任务运行中")
                .setContentText("点此管理接听和蓝牙时段")
                .setContentIntent(settings).setOngoing(true).setOnlyAlertOnce(true);
        if(calls)b.addAction(new Notification.Action.Builder(null, "暂停接听", pause).build());
        if (Build.VERSION.SDK_INT >= 31)
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        try {
            startForeground(19, b.build());
            running = true; notifiedCalls=calls;
            Listener.trace("foreground active");
        } catch (SecurityException | IllegalStateException e) {
            Listener.trace("foreground denied " + e.getClass().getSimpleName());
            stopSelf();
            return START_NOT_STICKY;
        }
        if (needed(getSharedPreferences("options", MODE_PRIVATE))) return START_STICKY;
        stopSelf();
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        running = false;
        stopForeground(STOP_FOREGROUND_REMOVE);
        Listener.trace("foreground stopped");
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
