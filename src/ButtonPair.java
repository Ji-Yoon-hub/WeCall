package local.wecall;

/** Detect a red/green pair of circular controls with white glyphs in a bottom crop. */
final class ButtonPair {
    static final class Target {
        final int x, y, diameter;
        Target(int x, int y, int d) { this.x=x; this.y=y; diameter=d; }
    }
    static int colour(int rgb) {
        int r=(rgb>>16)&255, g=(rgb>>8)&255, b=rgb&255;
        if (r>165 && r-g>85 && r-b>80 && g<130 && b<130) return 1;
        if (g>135 && g-r>90 && g-b>25 && b<170 && r<85) return 2;
        if (r>212 && g>212 && b>212) return 3;
        return 0;
    }
    static Target find(int[] rgb, int w, int h) {
        if (w<100 || h<1 || rgb.length!=w*h) return null;
        byte[] map=new byte[rgb.length];
        for(int i=0;i<rgb.length;i++) map[i]=(byte)colour(rgb[i]);
        int[] queue=new int[rgb.length];
        Target[] pair=new Target[2];
        for(int i=0;i<map.length;i++) {
            int c=map[i];
            if (c!=1 && c!=2) continue;
            int left=w, right=0, top=h, bottom=0, size=1;
            queue[0]=i;
            map[i]=0;
            for (int k=0;k<size;k++) {
                int p=queue[k], x=p%w, y=p/w;
                left=Math.min(left,x); right=Math.max(right,x);
                top=Math.min(top,y); bottom=Math.max(bottom,y);
                if(x>0 && map[p-1]==c) { map[p-1]=0; queue[size++]=p-1; }
                if(x+1<w && map[p+1]==c) { map[p+1]=0; queue[size++]=p+1; }
                if(y>0 && map[p-w]==c) { map[p-w]=0; queue[size++]=p-w; }
                if(y+1<h && map[p+w]==c) { map[p+w]=0; queue[size++]=p+w; }
            }
            int d=right-left+1, height=bottom-top+1;
            if (d<w*.115 || d>w*.235 || Math.abs(height-d)>d*.14) continue;
            int x=(left+right)/2, y=(top+bottom)/2;
            if (c==1 ? x<w*.11 || x>w*.34 : x<w*.66 || x>w*.89) continue;
            int area=d*height;
            if(size<area*.50 || size>area*.80) continue;
            int white=0;
            for(int yy=y-height/3; yy<=y+height/3; yy++)
                for(int xx=x-d/3; xx<=x+d/3; xx++)
                    if(map[yy*w+xx]==3) white++;
            if(white<area*.02 || white>area*.23) continue;
            int ring=0;
            for(int j=0;j<24;j++) {
                double a=j*Math.PI/12;
                int px=x+(int)Math.round(.39*d*Math.cos(a));
                int py=y+(int)Math.round(.39*height*Math.sin(a));
                if(colour(rgb[py*w+px])==c) ring++;
            }
            if(ring<21) continue;
            if(pair[c-1]!=null) return null;
            pair[c-1]=new Target(x,y,d);
        }
        Target red=pair[0], green=pair[1];
        if(red==null || green==null || Math.abs(green.y-red.y)>w*.035
                || Math.abs(green.diameter-red.diameter)>w*.035
                || Math.abs(green.x+red.x-w)>w*.08) return null;
        return green;
    }
}
