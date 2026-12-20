package local.wecall;

final class LayoutSpec {
    final boolean wide;
    final int inset;
    LayoutSpec(int width, float density, float fontScale) {
        int dp=Math.round(width/density);
        wide=dp>=Math.round(720*Math.max(1f,Math.min(1.35f,fontScale)));
        int limit=wide?1060:640;
        int margin=dp<360?10:dp<600?18:28;
        inset=Math.max(Math.round(margin*density),(width-Math.round(limit*density))/2);
    }
    static int position(float fraction,int height,int min,int bottom) {
        return Math.max(min,Math.min(height-bottom,Math.round(fraction*height)));
    }
}
