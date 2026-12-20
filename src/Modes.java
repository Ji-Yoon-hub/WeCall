package local.wecall;

/** Persistent configuration uses two independent channels, with a common pause. */
final class Modes {
    static final int VOICE=1, VIDEO=2, BOTH=VOICE|VIDEO;
    static final int CLEAR_PLAN=0, ENABLE_PLAN=1, NEED_DEVICE=2;
    static int scheduleSave(int slots,boolean hasDevice){
        if(slots==0)return CLEAR_PLAN;
        return hasDevice?ENABLE_PLAN:NEED_DEVICE;
    }
    static boolean pauseAfterListSave(boolean restricted,int count){
        return restricted && count==0;
    }
    static int selected(boolean paused,boolean voice,boolean video) {
        return paused ? 0 : (voice?VOICE:0) | (video?VIDEO:0);
    }
    static int change(int current,int previous,int channel,boolean enable){
        if(channel==BOTH) return enable ? (previous>=1 && previous<=BOTH ? previous : VOICE) : 0;
        return enable ? current|channel : current & ~channel;
    }
    static boolean speaker(boolean requested, int selected, boolean voice, boolean video) {
        return requested && (selected & VOICE)!=0 && voice && !video;
    }
}
