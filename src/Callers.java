package local.wecall;

import java.util.Set;

final class Callers {
    static final class Batch {
        static final int LIMIT=500;
        final java.util.LinkedHashSet<String> names=new java.util.LinkedHashSet<>();
        boolean toggle(String name){
            if(names.remove(name))return true;
            return names.size()<LIMIT && names.add(name);
        }
    }
    private static final String[] SUFFIX = {"邀请你进行语音通话","邀请你进行视频通话","邀请你语音通话","邀请你视频通话"};
    static String embedded(String s) {
        if (s==null) return "";
        String text=s.trim().replaceFirst("[.。…]+$","").trim();
        for (String tail:SUFFIX)
            if (text.endsWith(tail)) return text.substring(0,text.length()-tail.length()).trim();
        return "";
    }
    static boolean matches(Set<String> allowed, String name) {
        if(name==null)return false;
        String clean=name.trim();
        if(clean.isEmpty() || clean.endsWith("…") || clean.endsWith("...") || clean.equals("微信")
                || clean.equals("微信用户") || clean.equals("未知联系人")) return false;
        return allowed.contains(clean);
    }
    static boolean notice(Set<String> allowed,String title,String text,String big) {
        String name=title==null?"":title.trim();
        String fromText=embedded(text), fromBig=embedded(big), fromTitle=embedded(name);
        if(!fromTitle.isEmpty()) name=fromTitle;
        else if(name.equals("微信") || name.equals("微信语音通话") || name.equals("微信视频通话")
                || name.equals("语音通话") || name.equals("视频通话")) name="";
        for(String candidate:new String[]{fromText,fromBig}) {
            if(candidate.isEmpty())continue;
            if(!name.isEmpty() && !name.equals(candidate))return false;
            name=candidate;
        }
        return matches(allowed,name);
    }
}
