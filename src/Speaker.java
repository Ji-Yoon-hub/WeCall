package local.wecall;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.SharedPreferences;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.media.*;
import android.os.*;
import android.view.accessibility.AccessibilityNodeInfo;

final class Speaker {
    private final Listener service;
    private final SharedPreferences prefs;
    private final AudioManager audio;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private long deadline;
    private int generation,attempt,checks;
    private boolean requested,verifyToolbar;
    private static final int EAR=1, LOUD=2, EXTERNAL=3, WAIT=0;

    Speaker(Listener s,SharedPreferences p) {
        service=s;prefs=p;audio=s.getSystemService(AudioManager.class);
    }
    private boolean enabled(){return Monitor.enabled(prefs) && Options.voice(prefs) && prefs.getBoolean("speaker",false);}
    void afterAnswer(boolean voice){afterAnswer(voice,false);}
    void afterAnswer(boolean voice,boolean unknown) {
        stop();
        verifyToolbar=unknown && !voice;
        if(!enabled() || (!verifyToolbar && !Modes.speaker(prefs.getBoolean("speaker",false),
                Options.selected(prefs),voice,false))){
            Listener.trace("speaker skipped confirmedVoice="+voice);return;
        }
        if(BluetoothPlan.externalAudio(service)){
            Listener.trace("external audio connected at answer");return;
        }
        deadline=SystemClock.elapsedRealtime()+15000;
        attempt=checks=0;
        Listener.trace("speaker waiting for communication");
        handler.postDelayed(this::trySpeaker,400);
    }
    private int route() {
        if(audio.getMode()!=AudioManager.MODE_IN_COMMUNICATION)return WAIT;
        if(BluetoothPlan.externalAudio(service))return EXTERNAL;
        if(Build.VERSION.SDK_INT>=31) {
            AudioDeviceInfo current=audio.getCommunicationDevice();
            if(current==null)return WAIT;
            switch(current.getType()){
                case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER: return LOUD;
                case AudioDeviceInfo.TYPE_BUILTIN_EARPIECE: return EAR;
                default:return EXTERNAL;
            }
        }
        if(audio.isBluetoothScoOn() || audio.isWiredHeadsetOn())return EXTERNAL;
        return audio.isSpeakerphoneOn()?LOUD:EAR;
    }
    private boolean fresh(){return enabled() && SystemClock.elapsedRealtime()<deadline;}
    private void later(int delay){handler.postDelayed(this::trySpeaker,delay);}
    private void trySpeaker(){
        if(!fresh()){Listener.trace("speaker window expired");stop();return;}
        try {
            int current=route();
            if(current==WAIT){later(260);return;}
            if(current==LOUD){
                Listener.trace("speaker already on");
                if(++checks<3)later(500);
                else if(requested)handler.postDelayed(this::checkEnd,900);
                return;
            }
            checks=0;
            if(current==EXTERNAL){Listener.trace("external audio preserved");stop();return;}
            AccessibilityNodeInfo root=service.getRootInActiveWindow();
            if(root==null || !Listener.WX.equals(root.getPackageName())
                    || !service.isCallWindow(root.getWindowId())){later(250);return;}
            int id=root.getWindowId();
            AccessibilityNodeInfo control=verifyToolbar?null:control(root,0,new int[]{240});
            if(control!=null && control.refresh() && control.isVisibleToUser() && route()==EAR
                    && control.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                Listener.trace("speaker off control clicked");
                handler.postDelayed(this::verify,800);
                return;
            }
            if(Build.VERSION.SDK_INT>=34 && attempt<(verifyToolbar?8:4)){
                attempt++;
                inspect(id,generation);
            } else if(verifyToolbar){
                Listener.trace("speaker skipped: voice toolbar unconfirmed");stop();
            } else requestRoute();
        } catch(RuntimeException e){Listener.trace("speaker unavailable "+e.getClass().getSimpleName());stop();}
    }
    private AccessibilityNodeInfo control(AccessibilityNodeInfo n,int depth,int[] remaining) {
        if(n==null || depth>32 || --remaining[0]<0 || !Listener.WX.equals(n.getPackageName())) return null;
        if(n.isVisibleToUser() && n.isEnabled() && !n.isEditable()
                && (Rules.speakerOff(n.getText()) || Rules.speakerOff(n.getContentDescription()))) {
            AccessibilityNodeInfo button=n;
            for(int i=0;i<3 && button!=null;i++,button=button.getParent()){
                if(!button.isVisibleToUser() || !button.isEnabled() || !Listener.WX.equals(button.getPackageName()))break;
                Rect bounds=new Rect();
                button.getBoundsInScreen(bounds);
                if(button.isClickable() && bounds.width()<service.getResources().getDisplayMetrics().widthPixels*.55)
                    return button;
            }
        }
        for(int i=0;i<n.getChildCount() && remaining[0]>0;i++){
            AccessibilityNodeInfo match=control(n.getChild(i),depth+1,remaining);
            if(match!=null)return match;
        }
        return null;
    }
    private boolean ready(int id,int token){
        if(token!=generation || !fresh() || route()!=EAR || !service.isCallWindow(id))return false;
        AccessibilityNodeInfo active=service.getRootInActiveWindow();
        return active!=null && active.getWindowId()==id && Listener.WX.equals(active.getPackageName());
    }
    private void inspect(int id,int token){
        if(!ready(id,token)){later(400);return;}
        final long start=SystemClock.elapsedRealtime();
        service.takeScreenshotOfWindow(id,service.getMainExecutor(),new AccessibilityService.TakeScreenshotCallback(){
            public void onFailure(int code){
                if(token!=generation)return;
                Listener.trace("speaker frame unavailable "+code);
                later(470);
            }
            public void onSuccess(AccessibilityService.ScreenshotResult frame){
                Bitmap hw=null,cpu=null;
                try(HardwareBuffer buffer=frame.getHardwareBuffer()){
                    if(!ready(id,token)){if(token==generation)later(400);return;}
                    hw=Bitmap.wrapHardwareBuffer(buffer,frame.getColorSpace());
                    if(hw==null){later(450);return;}
                    Rect screen=service.getSystemService(android.view.WindowManager.class)
                            .getMaximumWindowMetrics().getBounds();
                    if(hw.getWidth()!=screen.width() || hw.getHeight()!=screen.height()) {
                        Listener.trace("speaker non-fullscreen");later(400);return;
                    }
                    cpu=hw.copy(Bitmap.Config.ARGB_8888,false);
                    if(cpu==null){later(450);return;}
                    SpeakerLabel.Match m=SpeakerLabel.find(cpu);
                    Listener.trace("speaker off label="+m.found()+" score="+m.score);
                    if(verifyToolbar){
                        boolean match=m.voiceToolbar(cpu);
                        Listener.trace("speaker voice toolbar="+match+" mic="+(m.micY!=0));
                        if(!match){later(480);return;}
                        if(!ready(id,token)){if(token==generation)later(400);return;}
                        verifyToolbar=false;
                    }
                    if(!m.found() || SystemClock.elapsedRealtime()-start>950){later(470);return;}
                    if(!ready(id,token)){if(token==generation)later(400);return;}
                    Path path=new Path();path.moveTo(m.x,m.y);
                    GestureDescription gesture=new GestureDescription.Builder()
                            .addStroke(new GestureDescription.StrokeDescription(path,0,55)).build();
                    boolean sent=service.dispatchGesture(gesture,new AccessibilityService.GestureResultCallback(){
                        public void onCompleted(GestureDescription g){
                            if(token!=generation)return;
                            Listener.trace("speaker off label tap completed");
                            handler.postDelayed(Speaker.this::verify,800);
                        }
                        public void onCancelled(GestureDescription g){
                            if(token==generation){Listener.trace("speaker tap cancelled");later(450);}
                        }
                    },null);
                    if(!sent){Listener.trace("speaker tap not dispatched");later(450);}
                } catch(RuntimeException e){Listener.trace("speaker frame "+e.getClass().getSimpleName());if(token==generation)later(450);}
                finally {if(cpu!=null)cpu.recycle();if(hw!=null)hw.recycle();}
            }
        });
    }
    private void requestRoute(){
        if(!fresh()){stop();return;}
        if(route()!=EAR){later(350);return;}
        if(Build.VERSION.SDK_INT>=31) {
            for(AudioDeviceInfo device:audio.getAvailableCommunicationDevices()) {
                if(device.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) {
                    if(route()!=EAR){stop();return;}
                    requested=audio.setCommunicationDevice(device);break;
                }
            }
        } else {audio.setSpeakerphoneOn(true);requested=true;}
        Listener.trace("speaker fallback request="+requested);
        if(requested)handler.postDelayed(this::verify,900);else later(800);
    }
    private void verify(){
        try {
            boolean active=route()==LOUD;
            Listener.trace("speaker active="+active);
            if(!active){
                if(!fresh() || route()==EXTERNAL){stop();return;}
                attempt=0;later(500);return;
            }
            checks=1;later(450);
        } catch(RuntimeException e){stop();}
    }
    private void checkEnd(){
        if(!enabled() || route()!=LOUD){stop();return;}
        handler.postDelayed(this::checkEnd,900);
    }
    void stop(){
        generation++;
        handler.removeCallbacksAndMessages(null);
        if(!requested)return;
        try {
            if(Build.VERSION.SDK_INT>=31)audio.clearCommunicationDevice();
            else audio.setSpeakerphoneOn(false);
        } catch(RuntimeException ignored) {}
        requested=false;
    }
}
