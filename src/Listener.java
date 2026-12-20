package local.wecall;
import android.accessibilityservice.AccessibilityService;
import android.os.SystemClock;
import android.app.Notification;
import android.app.PendingIntent;
import android.view.accessibility.*;

public class Listener extends AccessibilityService {
    static final String WX = "com.tencent.mm";
    long next, opened, lastSystem, lastWx;
    long waitForWindowUntil;
    private long inviteAt, lastFrame, firstWindowAt;
    private int videoWindow=-1;
    private long voipSeen;
    private String phase="idle";
    @Override protected void dump(java.io.FileDescriptor fd,java.io.PrintWriter out,String[] args){
        out.println("WeCall phase="+phase+" button="+(prefs!=null && prefs.getBoolean("float",true))
                +" foreground="+Monitor.running);
    }
    private boolean takingFrame;
    private long lockSignal;
    private boolean lockAudio, lockVideo, lockMatch, hiddenMedia;
    private boolean locked() {
        return getSystemService(android.app.KeyguardManager.class).isDeviceLocked();
    }
    private void lockNotice(AccessibilityEvent event, long now, long age, boolean audio, boolean video) {
        if (!locked() || !Notification.class.getName().contentEquals(
                event.getClassName()==null?"":event.getClassName())) return;
        Rules r=new Rules();
        boolean match=false;
        for(CharSequence text:event.getText()) {
            if(text==null)continue;
            String value=text.toString();
            r.notice(value);
            if(restricted() && Callers.matches(allowedNames(),Callers.embedded(value))) match=true;
        }
        if(lockSignal>0 && Rules.fresh(now-lockSignal) && !r.voice && !r.video)return;
        lockSignal=now-age;
        lockAudio=r.voice;
        lockVideo=r.video;
        lockMatch=match;
        trace("locked notification typeKnown="+(r.voice!=r.video));
        matchExistingWindow(now,audio,video);
    }
    private void matchExistingWindow(long now,boolean audio,boolean video){
        if(!Rules.recentWindow(videoWindow,windowSeen,now))return;
        confirmLockedWindow(videoWindow,now,audio,video);
        if(validCall(videoWindow,inviteAt)){
            follow();
            retrySurface(10);
        }
    }
    private void confirmLockedWindow(int id, long now, boolean audio, boolean video) {
        if(!locked() || lockSignal==0 || now-lockSignal>3000 || inviteAt>0 && now-inviteAt<6500) return;
        boolean permit=Rules.lockedAllowed(audio,video,restricted(),lockMatch,lockAudio,lockVideo,
                now-lockSignal);
        long signal=lockSignal;
        lockSignal=0;
        boolean hidden=!lockAudio && !lockVideo;
        if(!permit && !(hidden && Rules.inspectHidden(Options.selected(prefs),restricted(),lockMatch,now-signal))){
            trace(restricted()&&!lockMatch?"locked skipped: caller unverified":"locked skipped: media disabled or ambiguous");
            return;
        }
        hiddenMedia=hidden;
        pendingVoice=lockAudio;
        confirmedVoice=lockAudio && !lockVideo;
        inviteAt=signal;
        trace("locked incoming window verified");
    }
    // Keep synchronous node traversals off the activity launch path.
    boolean launching(long now) {
        return inviteAt>0 && videoWindow<0 && now<waitForWindowUntil;
    }
    long windowSeen, sentAt, validUntil;
    boolean pendingVoice, confirmedVoice;
    private android.content.SharedPreferences prefs;
    private Floating floating;
    private BluetoothPlan plan;
    private Speaker speaker;

    private java.util.Set<String> allowedNames() {
        return prefs.getStringSet("names",java.util.Collections.emptySet());
    }
    private boolean restricted() {return prefs.getBoolean("restricted",false);}
    private boolean allowsNode(AccessibilityNodeInfo name) {
        return !restricted() || (name!=null && name.isVisibleToUser()
                && Callers.matches(allowedNames(),label(name)));
    }
    private static String extra(Notification n,String key) {
        CharSequence value=n.extras.getCharSequence(key);
        return value==null ? "" : value.toString();
    }
    private void accepted(boolean voice) {
        phase="answer-action";
        if(floating!=null)floating.hideProgress();
        inviteAt=0;
        next=SystemClock.elapsedRealtime()+5000;
        if(speaker!=null)speaker.afterAnswer(voice);
    }
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener onSetting =
            (p, key) -> {
                if(key!=null && key.startsWith("bt_")){
                    if(!key.equals("bt_status") && plan!=null){
                        if(key.equals("bt_on")||key.equals("bt_mac")||key.equals("bt_slots")){
                            plan.until=plan.last=0;plan.lastPanel="";
                        }
                        plan.schedule();
                    }
                    if(key.equals("bt_on")||key.equals("bt_restore"))Monitor.sync(this);
                    return;
                }
                if("float".equals(key)){
                    // Restore the foreground monitor before removing the visible window.
                    // Do not cancel an in-progress answer or speaker check.
                    Monitor.sync(this);
                    if(floating!=null)floating.update();
                    Quick.refresh();
                    return;
                }
                if(key!=null && (key.startsWith("float") || key.endsWith("Hint")
                        || key.equals("intro") || key.equals("askedPost"))) {
                    if(floating!=null)floating.update();
                    return;
                }
                cancelFollow();
                if(floating!=null)floating.update();
                if(speaker!=null && (!Monitor.enabled(p) || !Options.voice(p) || !p.getBoolean("speaker",false)))speaker.stop();
                Monitor.sync(this);
                Quick.refresh();
            };
    void cancelFollow() {
        if(floating!=null)floating.hideProgress();
        handler.removeCallbacksAndMessages(null);
        validUntil = 0;
        lockSignal=0;
        inviteAt=0;
        videoWindow=-1;
        opened = 0;
    }

    static final String SYSTEM="com.android.systemui";
    final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
    final Runnable retry=()->{
        long now=SystemClock.elapsedRealtime();
        if (now > validUntil || launching(now) || takingFrame) return;
        if (validCall(videoWindow,inviteAt) && now-firstWindowAt<1300) {
            inspectCallSurface(videoWindow);
            return;
        }
        android.content.SharedPreferences p=getSharedPreferences("options",MODE_PRIVATE);
        boolean a=p.getBoolean("语音",false), v=p.getBoolean("视频",false);
        if (!Quick.connected || p.getBoolean("paused",false) || (!a && !v)
                || SystemClock.elapsedRealtime()<next) return;
        for (AccessibilityWindowInfo w:getWindows()) {
            if (w.getType()==AccessibilityWindowInfo.TYPE_SYSTEM) {
                if (sentAt!=0 && SystemClock.elapsedRealtime()-sentAt<3200
                        && windowSeen<sentAt && SystemClock.elapsedRealtime()>=opened) {
                    AccessibilityNodeInfo sys=w.getRoot();
                    if(sys!=null && SYSTEM.equals(sys.getPackageName())) inspectBanner(sys,WX,a,v);
                }
                continue;
            }
            if(w.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION) continue;
            AccessibilityNodeInfo r=w.getRoot();
            if(r!=null && WX.equals(r.getPackageName())) scanWindow(w.getId(),WX,a,v);
            if(SystemClock.elapsedRealtime()<next) break;
        }
    };
    void follow() {
        validUntil=SystemClock.elapsedRealtime()+3600;
        handler.removeCallbacks(retry);
        int[] delays=launching(SystemClock.elapsedRealtime())
                ? new int[]{1020,1500,2800} : new int[]{240,720,1500,2800};
        for (int delay:delays) handler.postDelayed(retry,delay);
    }
    static void trace(String s) { Diagnostics.trace(s); }
    protected void onServiceConnected() {
        Quick.connected=true; trace("bound");
        try {
            trace("wechat package visible=" + (getPackageManager().getPackageUid(WX,0) >= 0));
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            trace("wechat package visible=false");
        }
        prefs=getSharedPreferences("options",MODE_PRIVATE);
        prefs.registerOnSharedPreferenceChangeListener(onSetting);
        plan=new BluetoothPlan(this,prefs);
        speaker=new Speaker(this,prefs);
        floating=new Floating(this,prefs);
        floating.update();
        Monitor.sync(this);
        Quick.refresh();
    }
    public boolean onUnbind(android.content.Intent intent) {
        handler.removeCallbacksAndMessages(null);
        Quick.connected=false;
        if(plan!=null)plan.close();
        if(speaker!=null)speaker.stop();
        if(floating!=null)floating.remove();
        if(prefs!=null) prefs.unregisterOnSharedPreferenceChangeListener(onSetting);
        Monitor.sync(this);
        Quick.refresh();
        return super.onUnbind(intent);
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);
        if(floating!=null)floating.configurationChanged();
    }
    public void onInterrupt() {}
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if("com.android.settings".equals(event.getPackageName())){
            if(plan!=null)plan.event(event);
            return;
        }
        // A card may open the call activity during the duplicate-answer suppression period.
        if(WX.equals(event.getPackageName()) && SystemClock.elapsedRealtime()<next
                && event.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && "com.tencent.mm.plugin.voip.ui.VideoActivity".equals(event.getClassName())
                && Rules.fresh(SystemClock.uptimeMillis()-event.getEventTime())) {
            videoWindow=event.getWindowId();
        }
        boolean demo = Diagnostics.demoActive() && getPackageName().equals(event.getPackageName());
        boolean system=SYSTEM.equals(event.getPackageName());
        if (!demo && ((!system && !WX.equals(event.getPackageName())) || SystemClock.elapsedRealtime() < next)) return;
        String pkg = demo ? getPackageName() : WX;
        android.content.SharedPreferences p = getSharedPreferences("options", MODE_PRIVATE);
        boolean audio = p.getBoolean("语音",false), video = p.getBoolean("视频",false);
        if (p.getBoolean("paused",false) || (!audio && !video)) return;
        long now=SystemClock.elapsedRealtime();
        long age=SystemClock.uptimeMillis()-event.getEventTime();
        if (!Rules.fresh(age)) {
            if(!system && event.getEventType()!=AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
                trace("discarded stale event ageMs="+age);
            return;
        }
        if (system) {
            if (launching(now) || validCall(videoWindow,inviteAt) || now<opened
                    || event.getEventType()==AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED
                    || now-lastSystem<150) return;
            lastSystem=now;
            for(AccessibilityWindowInfo w:getWindows()) {
                if(w.getId()!=event.getWindowId()) continue;
                AccessibilityNodeInfo root=w.getRoot();
                if(root!=null && SYSTEM.equals(root.getPackageName())) inspectBanner(root,WX,audio,video);
            }
            return;
        }
        if (event.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
            if(!demo && (!(event.getParcelableData() instanceof Notification) ||
                    !Notification.CATEGORY_CALL.equals(((Notification)event.getParcelableData()).category)))
                lockNotice(event,now,age,audio,video);
            trace("notice ageMs="+age+" object="+(event.getParcelableData() instanceof Notification));
            if (event.getParcelableData() instanceof Notification) {
                handleNotice((Notification) event.getParcelableData(),audio,video,pkg);
            }
            return;
        }
        if (!demo) {
            int windowId=event.getWindowId();
            boolean state=event.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
            boolean voip=state && "com.tencent.mm.plugin.voip.ui.VideoActivity".equals(event.getClassName());
            if(voip && windowId>=0) {
                voipSeen=windowSeen=now;
                boolean first=videoWindow!=windowId;
                videoWindow=windowId;
                if(first || (lockSignal>0 && locked())) {
                    confirmLockedWindow(windowId,now,audio,video);
                    firstWindowAt=now;
                    trace("voip window ageMs="+age+" id="+windowId+" fromNoticeMs="+
                            (inviteAt>0 ? now-inviteAt : -1));
                    follow();
                    if(validCall(windowId,inviteAt)) {
                        handler.removeCallbacks(surfaceRetry);
                        inspectCallSurface(windowId);
                        return;
                    }
                }
            }
            if(launching(now)) return;
            if(validCall(windowId,inviteAt) && (takingFrame || now-firstWindowAt<1300)) {
                inspectCallSurface(windowId);
                return;
            }
            if(takingFrame) return;
            if(state) {
                follow();
            } else if(now-lastWx<100) return;
            lastWx=now;
        }
        int id = event.getWindowId();
        scanWindow(id,pkg,audio,video);
    }
    // Search only for IDs from the WeChat RemoteViews layout, never for global button text.
    void inspectBanner(AccessibilityNodeInfo root,String pkg,boolean audio,boolean video) {
        if(SystemClock.elapsedRealtime()<opened) return;
        for(AccessibilityNodeInfo hint:root.findAccessibilityNodeInfosByViewId(pkg+":id/kg7")) {
            if(!hint.isVisibleToUser()) continue;
            Rules r=new Rules();
            r.notice(label(hint));
            if(r.voice==r.video || !(r.voice?audio:video)) continue;
            AccessibilityNodeInfo row=hint;
            for(int i=0;i<8 && row!=null;i++,row=row.getParent()) {
                if(!row.isClickable() || !row.isEnabled() || !row.isVisibleToUser()) continue;
                if(row.findAccessibilityNodeInfosByViewId(pkg+":id/kfq").size()!=1 ||
                   row.findAccessibilityNodeInfosByViewId(pkg+":id/kg7").size()!=1) continue;
                if(restricted()) {
                    java.util.List<AccessibilityNodeInfo> names=row.findAccessibilityNodeInfosByViewId(pkg+":id/kg0");
                    if(names.size()!=1 || !allowsNode(names.get(0)))continue;
                }
                if(row.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    trace("compact card opened");
                    opened=SystemClock.elapsedRealtime()+4000;
                    windowSeen=SystemClock.elapsedRealtime();
                    if(WX.equals(pkg)) follow();
                }
                return;
            }
        }
    }
    private void scanWindow(int id,String pkg,boolean audio,boolean video) {
        AccessibilityNodeInfo root = null;
        for (AccessibilityWindowInfo w : getWindows()) {
            if (w.getId()==id) { root=w.getRoot(); break; }
        }
        if (root==null) root=getRootInActiveWindow();
        if (root == null || !pkg.equals(root.getPackageName())
                || root.getWindowId() != id) return;
        inspectBanner(root,pkg,audio,video);
        Scan scan = new Scan(pkg);
        scan.visit(root,0,null);
        if (scan.rules.voice || scan.rules.video || scan.cardCount>0 || scan.rules.answers>0
                || (WX.equals(pkg) && SystemClock.elapsedRealtime()-windowSeen < 3500)) {
            trace("window="+id+" voice="+scan.rules.voice+" video="+scan.rules.video+
                " accept="+scan.rules.answers+" reject="+scan.rules.reject+" card="+scan.cardCount+
                " controls="+scan.controls);
        }
        if (WX.equals(pkg) && (scan.cardCount==3 || scan.rules.answers>0 && scan.rules.reject))
            windowSeen=SystemClock.elapsedRealtime();
        if(WX.equals(pkg) && scan.rules.answers==0 && scan.cardCount==0 && !scan.rules.reject
                && !scan.rules.video && !scan.rules.voice) inspectCallSurface(id);
        if (WX.equals(pkg) && restricted() && !allowsNode(scan.caller))return;
        if (scan.remaining > 0 && scan.cardReady(audio,video)) {
            if (scan.cardAnswer.performAction(AccessibilityNodeInfo.ACTION_CLICK) && WX.equals(pkg)) {
                trace("card clicked"); accepted(scan.cardVoice);
            }
            return;
        }
        if (scan.remaining > 0 && scan.rules.allow(audio,video)
                && scan.answer.refresh() && scan.answer.isVisibleToUser()
                && scan.answer.isClickable() && pkg.equals(scan.answer.getPackageName())
                && scan.answer.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            if (WX.equals(pkg)) { trace("answer dispatched"); accepted(scan.rules.voice && !scan.rules.video); }
        }
    }
    private void handleNotice(Notification n, boolean audio, boolean video, String pkg) {
        if (n.extras == null || Notification.CATEGORY_MESSAGE.equals(n.category)
                || Notification.CATEGORY_MISSED_CALL.equals(n.category)) return;
        Rules rules = new Rules();
        PendingIntent answer = null;
        if (n.actions != null) for (Notification.Action a : n.actions) {
            if (a == null || a.title == null || a.actionIntent == null
                    || !pkg.equals(a.actionIntent.getCreatorPackage()) || a.getRemoteInputs()!=null) continue;
            if (rules.action(a.title.toString())) answer = a.actionIntent;
        }

        for (String key : new String[]{Notification.EXTRA_TITLE, Notification.EXTRA_TEXT,
                Notification.EXTRA_BIG_TEXT, Notification.EXTRA_SUB_TEXT}) {
            CharSequence value = n.extras.getCharSequence(key);
            if (value != null) rules.notice(value.toString());
        }
        trace("notification call="+Notification.CATEGORY_CALL.equals(n.category)+" actions="+rules.answers+
              " voice="+rules.voice+" video="+rules.video+" fullscreen="+(n.fullScreenIntent!=null)+
              " body="+(n.contentIntent!=null));
        if(WX.equals(pkg) && restricted() && !Callers.notice(allowedNames(),
                extra(n,Notification.EXTRA_TITLE),extra(n,Notification.EXTRA_TEXT),extra(n,Notification.EXTRA_BIG_TEXT))) {
            if(Notification.CATEGORY_CALL.equals(n.category)) {
                cancelFollow();
                trace("caller filter skipped");
            }
            return;
        }
        if(WX.equals(pkg) && locked() && Notification.CATEGORY_CALL.equals(n.category)
                && rules.voice==rules.video && !rules.voice){
            // A redacted call may proceed only with both types enabled and a verified window.
            long t=SystemClock.elapsedRealtime();
            lockSignal=t;lockMatch=true;lockAudio=lockVideo=false;
            matchExistingWindow(t,audio,video);
            return;
        }
        if (answer == null) {
            long now=SystemClock.elapsedRealtime();
            if (!Notification.CATEGORY_CALL.equals(n.category) || rules.voice==rules.video
                    || !(rules.voice ? audio : video) || now<opened) return;
            // A tap on the compact banner uses contentIntent. Defend against duplicate updates.
            sentAt=now;
            hiddenMedia=false;
            pendingVoice=rules.voice;
            confirmedVoice=rules.voice && !rules.video;
            inviteAt=WX.equals(pkg) && ((n.contentIntent!=null && WX.equals(n.contentIntent.getCreatorPackage()))
                    || (n.fullScreenIntent!=null && WX.equals(n.fullScreenIntent.getCreatorPackage()))) ? now : 0;
            phase="notice";
            if(inviteAt>0 && floating!=null && android.os.Build.VERSION.SDK_INT>=34)
                floating.showProgress("正在打开微信来电",3000);
            // An updated notification can arrive after the full-screen activity.
            // Keep its verified id, even when the phone is unlocked.
            if(inviteAt>0 && Rules.recentWindow(videoWindow,voipSeen,now)
                    && android.os.Build.VERSION.SDK_INT>=34 && focusedCall(videoWindow)){
                trace("call notification after focused window");
                follow();retrySurface(10);return;
            }
            videoWindow=-1;
            handler.removeCallbacks(surfaceRetry);
            opened=now+650;
            boolean sent=sendCall(n.contentIntent,pkg,"body");
            PendingIntent alternate=n.fullScreenIntent;
            if(!sent) {
                sent=sendCall(alternate,pkg,"fullscreen");
            } else if(alternate!=null && !alternate.equals(n.contentIntent)) {
                handler.postDelayed(()->{
                    long t=SystemClock.elapsedRealtime();
                    if(sentAt!=now || windowSeen>=now || t-now>1900 || t<next
                            || !Monitor.enabled(prefs) || !prefs.getBoolean(pendingVoice?"语音":"视频",false)
                            || (!WX.equals(pkg) && !Diagnostics.demoActive())) return;
                    sendCall(alternate,pkg,"fullscreen fallback");
                },1100);
            }
            // The notification normally opens a Flutter activity. Let its state event
            // arrive before inspecting other processes. A large card still gets a retry.
            waitForWindowUntil=sent ? now+1000 : 0;
            if(!sent) opened=0;
            if(WX.equals(pkg)) follow();
            return;
        }
        if (!rules.allowNotice(audio,video,Notification.CATEGORY_CALL.equals(n.category))) return;
        if(sendCall(answer,pkg,"answer") && WX.equals(pkg)) accepted(rules.voice && !rules.video);
    }
    // No capture outside a recent, verified, personal incoming call on the default display.

    private final Runnable surfaceRetry=()->inspectCallSurface(videoWindow);
    private void retrySurface(long delay) {
        handler.removeCallbacks(surfaceRetry);
        handler.postDelayed(surfaceRetry,delay);
    }


    private boolean validCall(int id,long token) {
        long now=SystemClock.elapsedRealtime();
        return token>0 && token==inviteAt && now-token<6500 && now>=next
                && id>=0 && videoWindow==id && Monitor.enabled(prefs)
                && (hiddenMedia || prefs.getBoolean(pendingVoice?"语音":"视频",false));
    }
    boolean isCallWindow(int id) {
        return id>=0 && id==videoWindow && (android.os.Build.VERSION.SDK_INT<34 || focusedCall(id));
    }
    private boolean focusedCall(int id) {
        // The window ID was provided by the verified WeChat VideoActivity event.
        // Do not synchronously fetch its Flutter tree while the first frame is drawing.
        AccessibilityWindowInfo window=null;
        for (AccessibilityWindowInfo candidate:getWindows()) {
            if(candidate.getId()==id) { window=candidate; break; }
        }
        if(window==null || !window.isActive() || !window.isFocused()
                || window.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION
                || window.getDisplayId()!=android.view.Display.DEFAULT_DISPLAY) return false;
        android.graphics.Rect bounds=new android.graphics.Rect();
        window.getBoundsInScreen(bounds);
        android.graphics.Rect screen=getSystemService(android.view.WindowManager.class)
                .getMaximumWindowMetrics().getBounds();
        return bounds.equals(screen) && bounds.height()>bounds.width();
    }
    private void inspectCallSurface(int id) {
        if(android.os.Build.VERSION.SDK_INT<34 || takingFrame) return;
        long token=inviteAt, now=SystemClock.elapsedRealtime();
        if(!validCall(id,token)) return;
        // Android throttles per-window captures for 333 ms.
        if(now-lastFrame<355){retrySurface(360-(now-lastFrame));return;}
        if(!focusedCall(id)) {
            phase="waiting-focus";
            if(now-firstWindowAt<100)trace("waiting for focused call window");
            if(now-token<6000) retrySurface(now-firstWindowAt<800?100:350);
            return;
        }
        if(floating!=null && !hiddenMedia)
            floating.showProgress("正在自动接听", (int)Math.max(300,6500-(now-token)));
        phase="capture";
        handler.removeCallbacks(surfaceRetry);
        takingFrame=true;
        lastFrame=now;
        try {
            takeScreenshotOfWindow(id,getMainExecutor(),new TakeScreenshotCallback() {
                public void onFailure(int code) {
                    takingFrame=false;
                    phase="capture-failed-"+code;
                    trace("call window capture failed code="+code);
                    if(validCall(id,token) && SystemClock.elapsedRealtime()-token<6000)
                        retrySurface(360);
                }
                public void onSuccess(ScreenshotResult frame) {
                    takingFrame=false;
                    android.graphics.Bitmap hw=null, cpu=null;
                    try(android.hardware.HardwareBuffer buffer=frame.getHardwareBuffer()) {
                        if(!validCall(id,token))return;
                        if(!focusedCall(id)){retrySurface(360);return;}
                        hw=android.graphics.Bitmap.wrapHardwareBuffer(buffer,frame.getColorSpace());
                        if(hw==null) return;
                        android.graphics.Rect screen=getSystemService(android.view.WindowManager.class)
                                .getMaximumWindowMetrics().getBounds();
                        int width=hw.getWidth(), height=hw.getHeight();
                        if(width!=screen.width() || height!=screen.height()) {
                            phase="dimensions";
                            if(SystemClock.elapsedRealtime()-token<6000)retrySurface(360);
                            trace("call window dimensions differ");
                            return;
                        }
                        cpu=hw.copy(android.graphics.Bitmap.Config.ARGB_8888,false);
                        if(cpu==null) return;
                        int top=height*61/100, bottom=height*96/100;
                        int w=270, h=Math.round((bottom-top)*(float)w/width);
                        android.graphics.Bitmap sample=android.graphics.Bitmap.createBitmap(
                                w,h,android.graphics.Bitmap.Config.ARGB_8888);
                        int[] pixels=new int[w*h];
                        try {
                            new android.graphics.Canvas(sample).drawBitmap(cpu,
                                new android.graphics.Rect(0,top,width,bottom),
                                new android.graphics.Rect(0,0,w,h),null);
                            sample.getPixels(pixels,0,w,0,0,w,h);
                        } finally { sample.recycle(); }
                        ButtonPair.Target target=ButtonPair.find(pixels,w,h);
                        java.util.Arrays.fill(pixels,0);
                        if(target==null) {
                            phase="waiting-buttons";
                            trace("no matching call controls");
                            if(SystemClock.elapsedRealtime()-token<6000)
                                retrySurface(Math.max(10,360-(SystemClock.elapsedRealtime()-now)));
                            return;
                        }
                        boolean unresolved=hiddenMedia;
                        if(hiddenMedia){
                            int selected=Options.selected(prefs);
                            int media=selected==Modes.BOTH && !prefs.getBoolean("speaker",false)
                                    ?0:SpeakerLabel.inviteMedia(cpu);
                            trace("locked caption media="+media+" selected="+selected);
                            if(!Rules.mediaAllowed(selected,media)){
                                if(media==0 && SystemClock.elapsedRealtime()-token<6000)retrySurface(420);
                                else inviteAt=0;
                                return;
                            }
                            confirmedVoice=media==Modes.VOICE;
                            unresolved=media==0;
                        }
                        phase="buttons-found";
                        AccessibilityNodeInfo active=getRootInActiveWindow();
                        if(active==null || active.getWindowId()!=id || !WX.equals(active.getPackageName())){retrySurface(360);return;}
                        if(!validCall(id,token) || !focusedCall(id)
                                || SystemClock.elapsedRealtime()-now>900){retrySurface(360);return;}
                        android.graphics.Path path=new android.graphics.Path();
                        path.moveTo((target.x+.5f)*width/w,top+(target.y+.5f)*(bottom-top)/h);
                        android.accessibilityservice.GestureDescription tap=
                            new android.accessibilityservice.GestureDescription.Builder()
                            .addStroke(new android.accessibilityservice.GestureDescription
                                    .StrokeDescription(path,0,45)).build();
                        final boolean voiceForThisCall=confirmedVoice;
                        final boolean verifyToolbar=unresolved;
                        phase="dispatch";
                        if(dispatchGesture(tap,new GestureResultCallback(){
                            public void onCompleted(android.accessibilityservice.GestureDescription g) {
                                phase="tap-completed";
                                if(floating!=null)floating.hideProgress();
                                if(speaker!=null)speaker.afterAnswer(voiceForThisCall,verifyToolbar);
                                long done=SystemClock.elapsedRealtime();
                                trace("green control tap completed fromNoticeMs="+(done-token)
                                        +" fromWindowMs="+(done-firstWindowAt)+" captureAndTapMs="+(done-now));
                            }
                            public void onCancelled(android.accessibilityservice.GestureDescription g) {
                                phase="tap-cancelled";
                                trace("green control tap cancelled");
                                if(inviteAt==0 && videoWindow==id && SystemClock.elapsedRealtime()-token<6000){
                                    next=0;inviteAt=token;retrySurface(370);
                                }
                            }
                        },null)) {
                            inviteAt=0;
                            next=SystemClock.elapsedRealtime()+5000;
                        } else retrySurface(380);
                    } catch (RuntimeException e) {
                        phase="processing-error";
                        if(validCall(id,token) && SystemClock.elapsedRealtime()-token<6000)retrySurface(370);
                        trace("call window processing failed "+e.getClass().getSimpleName());
                    } finally {
                        if(cpu!=null) cpu.recycle();
                        if(hw!=null) hw.recycle();
                    }
                }
            });
        } catch (RuntimeException e) {
            takingFrame=false;
            trace("capture unavailable "+e.getClass().getSimpleName());
        }
    }
    private boolean sendCall(PendingIntent intent,String pkg,String route) {
        if(intent==null || !pkg.equals(intent.getCreatorPackage())) {
            trace(route + (intent==null ? " missing" :
                    intent.getCreatorPackage()==null ? " creator hidden" : " creator mismatch"));
            return false;
        }
        try {
            android.os.Bundle options=null;
            if(android.os.Build.VERSION.SDK_INT>=34) {
                android.app.ActivityOptions o=android.app.ActivityOptions.makeBasic();
                o.setPendingIntentBackgroundActivityStartMode(
                        android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                options=o.toBundle();
            }
            intent.send(this,0,null,null,null,null,options);
            trace("sent "+route);
            return true;
        } catch (PendingIntent.CanceledException | SecurityException e) {
            trace(route+" failed "+e.getClass().getSimpleName());
            return false;
        }
    }
    static String label(AccessibilityNodeInfo node) {
        CharSequence text = node.getText();
        if (text == null || text.length() == 0) text = node.getContentDescription();
        return text == null ? "" : text.toString();
    }
    static class Scan {
        final String pkg;
        Scan(String pkg) { this.pkg=pkg; }
        Rules rules = new Rules();
        AccessibilityNodeInfo answer;
        // WeChat 8.0.70 float card. Require all three IDs in one window.
        AccessibilityNodeInfo cardAnswer,cardReject,cardType,caller;
        int callerCount;
        int cardCount;
        boolean cardVoice;
        String controls="";
        boolean cardReady(boolean audio, boolean video) {
            if (cardCount!=3 || cardAnswer==null || cardReject==null || cardType==null) return false;
            if (!valid(cardAnswer,"kfp") || !valid(cardReject,"kg4") || !valid(cardType,"kg6")
                    || !cardAnswer.isClickable() || !cardReject.isClickable()
                    || !cardAnswer.isEnabled() || !cardReject.isEnabled()) return false;
            String hint=label(cardType).trim().replaceFirst("[.。…]+$", "").trim();
            cardVoice=hint.equals("邀请你语音通话");
            return (audio && cardVoice) ||
                   (video && hint.equals("邀请你视频通话"));
        }
        boolean valid(AccessibilityNodeInfo n,String id) {
            return n.refresh() && n.isVisibleToUser() && pkg.equals(n.getPackageName())
                    && (pkg+":id/"+id).equals(n.getViewIdResourceName());
        }
        int remaining = 500;
        void visit(AccessibilityNodeInfo node, int depth, AccessibilityNodeInfo button) {
            if (node == null || !pkg.equals(node.getPackageName())) return;
            if (--remaining <= 0 || depth > 40) { remaining = 0; return; }
            String id=node.getViewIdResourceName();
            if (id!=null && node.isVisibleToUser()) {
                if(node.isClickable() && controls.length()<160 && id.matches("com[.]tencent[.]mm:id/[a-zA-Z0-9_]{1,8}"))
                    controls+=id.substring(id.indexOf("/")+1)+",";
                if (id.equals(pkg+":id/kg8")) caller=++callerCount==1?node:null;
                if (id.equals(pkg+":id/kfp")) { cardAnswer=node; cardCount++; }
                if (id.equals(pkg+":id/kg4")) { cardReject=node; cardCount++; }
                if (id.equals(pkg+":id/kg6")) { cardType=node; cardCount++; }
            }
            if (node.isClickable() || depth == 0) button = node.isClickable() && node.isEnabled() ? node : null;
            if (button == null && node.isVisibleToUser() && !node.isEditable()) {
                String text=label(node).trim();
                if (text.equals("接听") || text.equals("拒绝") || text.equals("拒接")) {
                    AccessibilityNodeInfo parent=node.getParent();
                    if (parent!=null && parent.getChildCount()==2) {
                        for (int i=0;i<2;i++) {
                            AccessibilityNodeInfo icon=parent.getChild(i);
                            if (icon!=null && icon.isVisibleToUser() && icon.isEnabled()
                                    && icon.isClickable() && pkg.equals(icon.getPackageName())
                                    && label(icon).isEmpty() && icon.getChildCount()==0
                                    && String.valueOf(icon.getClassName()).contains("Image")) button=icon;
                        }
                    }
                }
            }
            if (node.isVisibleToUser() && !node.isEditable()
                    && rules.inspect(label(node), button != null && !(button == answer && "接听".equals(label(node).trim())))) {
                answer = button;
            }
            for (int i=0; i<node.getChildCount() && remaining>0; i++) visit(node.getChild(i),depth+1,button);
        }
    }
}
