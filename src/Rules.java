package local.wecall;
class Rules {
    static boolean speakerOff(CharSequence value) {
        if(value==null)return false;
        String text=value.toString().replaceAll("[\\s，,。]+","");
        return text.equals("扬声器已关") || text.equals("扬声器已关闭")
                || text.equals("打开扬声器") || text.equals("开启扬声器")
                || text.equals("打开免提") || text.equals("免提已关闭") || text.equals("免提已关");
    }
    static boolean fresh(long ageMs) { return ageMs >= 0 && ageMs <= 3000; }
    static boolean recentWindow(int id,long seen,long now) {
        return id>=0 && seen>0 && fresh(now-seen);
    }
    // An unknown call type may proceed only when both media types were enabled.
    static boolean lockedAllowed(boolean audioOn, boolean videoOn, boolean restricted,
                                 boolean matchedName, boolean voice, boolean video, long age) {
        if (!fresh(age) || (restricted && !matchedName) || (voice && video)) return false;
        return voice ? audioOn : video ? videoOn : audioOn && videoOn;
    }
    static boolean inspectHidden(int selected,boolean restricted,boolean matched,long age){
        return fresh(age) && selected!=0 && (!restricted || matched);
    }
    static boolean mediaAllowed(int selected,int detected){
        if(detected==0)return selected==Modes.BOTH;
        return (detected==Modes.VOICE || detected==Modes.VIDEO) && (selected&detected)!=0;
    }
    boolean voice, video, reject;
    int answers;
    boolean inspect(String label, boolean button) {
        String s = label.trim().replaceFirst("[.。…]+$", "").trim();
        voice |= s.endsWith("邀请你语音通话") || s.endsWith("邀请你进行语音通话");
        video |= s.endsWith("邀请你视频通话") || s.endsWith("邀请你进行视频通话");
        reject |= button && (s.equals("拒绝") || s.equals("挂断") || s.equals("拒接"));
        if (button && s.equals("接听")) {
            answers++;
            return true;
        }
        return false;
    }
    void notice(String text) {
        String s = text.trim().replaceFirst("[.。…]+$", "").trim();
        inspect(s,false);
        voice |= s.equals("语音来电") || s.equals("微信语音来电") || s.equals("语音通话") || s.equals("微信语音通话") || s.equals("语音通话邀请");
        video |= s.equals("视频来电") || s.equals("微信视频来电") || s.equals("视频通话") || s.equals("微信视频通话") || s.equals("视频通话邀请");
    }
    boolean action(String title) {
        String s = title.trim();
        if (s.equals("接听语音通话")) { voice=true; s="接听"; }
        if (s.equals("接听视频通话")) { video=true; s="接听"; }
        if (s.equals("接听") || s.equals("接通")) {
            answers++;
            return true;
        }
        reject |= s.equals("拒接") || s.equals("拒绝") || s.equals("拒绝接听");
        return false;
    }
    boolean allowNotice(boolean audioOn, boolean videoOn, boolean callCategory) {
        return (callCategory || reject) && answers==1 && voice!=video && (voice ? audioOn : videoOn);
    }
    boolean allow(boolean audioOn, boolean videoOn) {
        return answers == 1 && reject && voice != video && (voice ? audioOn : videoOn);
    }
}
