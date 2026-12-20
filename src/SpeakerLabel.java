package local.wecall;

import android.graphics.*;
import java.util.Arrays;

/** Looks only for the five-character speaker-off control in the lower call toolbar. */
final class SpeakerLabel {
    static final class Match {
        int x,y,score,margin,micY,labelY;
        boolean voiceToolbar(Bitmap frame){
            int w=frame.getWidth(),h=frame.getHeight();
            if(!found() || x<w*.64 || x>w*.91 || y<h*.68 || micY==0 || Math.abs(micY-labelY)>w*.04)return false;
            int red=0, samples=0;
            int radius=w/12, step=Math.max(1,w/150);
            for(int dy=-radius;dy<=radius;dy+=step){
                if(y+dy<0 || y+dy>=h)continue;
                for(int dx=-radius;dx<=radius;dx+=step){
                    int p=frame.getPixel(w/2+dx,y+dy);
                    int r=(p>>>16)&255,g=(p>>>8)&255,b=p&255;
                    samples++;
                    if(r>165 && r-g>75 && r-b>60)red++;
                }
            }
            return red>samples*.20;
        }
        boolean ambiguous;
        boolean found(){return x>0 && !ambiguous;}
    }

    private static final int N=18;
    private static final String KEYS="扬声器已关开麦克风邀请你进行语音视频通话接听";
    private static final float[][] models=templates();

    private static float[][] templates(){
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextSize(60); paint.setColor(Color.WHITE);
        float[][] result=new float[KEYS.length()][];
        Bitmap image=Bitmap.createBitmap(80,80,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(image);
        int[] pixels=new int[80*80];
        for(int i=0;i<result.length;i++) {
            image.eraseColor(Color.BLACK);
            canvas.drawText(KEYS.substring(i,i+1),8,61,paint);
            image.getPixels(pixels,0,80,0,0,80,80);
            for(int j=0;j<pixels.length;j++)pixels[j]=(pixels[j]&255)>115?1:0;
            result[i]=glyph(pixels,80,0,80,0,80);
        }
        image.recycle();
        return result;
    }
    // Rebox each character independently so that system font scale and tracking do not matter.
    private static float[] glyph(int[] mask,int stride,int l,int r,int t,int b){
        int x0=r,x1=l,y0=b,y1=t;
        for(int y=t;y<b;y++) for(int x=l;x<r;x++)if(mask[y*stride+x]!=0){
            x0=Math.min(x0,x);x1=Math.max(x1,x);y0=Math.min(y0,y);y1=Math.max(y1,y);
        }
        if(x1-x0<6 || y1-y0<6)return null;
        float[] bins=new float[N*N];
        int w=x1-x0+1,h=y1-y0+1;
        for(int y=y0;y<=y1;y++)for(int x=x0;x<=x1;x++)if(mask[y*stride+x]!=0){
            int cx=(x-x0)*N/w,cy=(y-y0)*N/h;
            bins[cy*N+cx]++;
        }
        float[] smoothed=new float[N*N];
        float len=0;
        for(int y=0;y<N;y++)for(int x=0;x<N;x++){
            int i=y*N+x;
            float v=bins[i]*4;
            if(x>0)v+=bins[i-1];
            if(x+1<N)v+=bins[i+1];
            if(y>0)v+=bins[i-N];
            if(y+1<N)v+=bins[i+N];
            smoothed[i]=v;len+=v*v;
        }
        if(len==0)return null;
        float scale=(float)(1/Math.sqrt(len));
        for(int i=0;i<smoothed.length;i++)smoothed[i]*=scale;
        return smoothed;
    }
    private static float similarity(float[] a,int model){
        if(a==null || models[model]==null)return 0;
        float sum=0;
        for(int i=0;i<a.length;i++)sum+=a[i]*models[model][i];
        return sum;
    }
    // Only inspect invitation captions on a verified incoming screen with both call controls.
    static int inviteMedia(Bitmap frame){
        int w=frame.getWidth(),height=frame.getHeight();
        int left=w/12, stride=w-2*left, top=height/10, h=height*6/10;
        int[] pixels=new int[stride*h],mask=new int[pixels.length];
        int detected=0;
        try{
            frame.getPixels(pixels,0,stride,left,top,stride,h);
            for(int i=0;i<pixels.length;i++){
                int p=pixels[i];
                pixels[i]=Math.min((p>>16)&255,Math.min((p>>8)&255,p&255));
            }
            for(int threshold:new int[]{165,115,210}){
                int start=-1,l=stride,r=0;
                for(int y=0;y<=h;y++){
                    int marks=0;
                    if(y<h)for(int x=0;x<stride;x++){
                        int i=y*stride+x;
                        mask[i]=pixels[i]>=threshold?1:0;
                        if(mask[i]!=0){marks++;l=Math.min(l,x);r=Math.max(r,x+1);}
                    }
                    if(marks>0){if(start<0)start=y;continue;}
                    int size=y-start;
                    if(start>=0 && size>=w*.018 && size<=w*.067){
                        for(String phrase:new String[]{"邀请你视频通话","邀请你进行视频通话","邀请你语音通话","邀请你进行语音通话"}){
                            if(!caption(mask,stride,l,r,start,y,phrase))continue;
                            detected|=phrase.contains("视频")?2:1;
                        }
                    }
                    start=-1;l=stride;r=0;
                }
            }
            return detected;
        }finally{Arrays.fill(pixels,0);Arrays.fill(mask,0);}
    }
    private static boolean caption(int[] mask,int stride,int l,int r,int t,int b,String phrase){
        int width=r-l,n=phrase.length(),last=l;
        float unit=width/(float)n,total=0;
        if(unit<(b-t)*.86 || unit>(b-t)*1.34)return false;
        for(int i=0;i<n;i++){
            int end=r;
            if(i<n-1){
                int guess=l+Math.round(unit*(i+1)),cost=Integer.MAX_VALUE;
                for(int x=guess-(int)(unit*.12);x<=guess+unit*.12;x++){
                    int value=Math.abs(x-guess);
                    for(int y=t;y<b;y++)value+=mask[y*stride+x]*100;
                    if(value<cost){cost=value;end=x;}
                }
            }
            float[] g=glyph(mask,stride,last,end,t,b);
            char ch=phrase.charAt(i);
            float score=similarity(g,KEYS.indexOf(ch));
            if(score<.62)return false;
            int media="语音视频".indexOf(ch);
            if(media>=0 && score<similarity(g,KEYS.indexOf("视频语音".charAt(media)))+.065)return false;
            total+=score;last=end;
        }
        return total/n>=.76;
    }

    static Match find(Bitmap frame){
        int w=frame.getWidth(), top=frame.getHeight()/2, h=frame.getHeight()-top;
        Match best=new Match();
        if(w<320 || h<w*.62)return best;
        int[] pixels=new int[w*h],mask=new int[pixels.length];
        frame.getPixels(pixels,0,w,0,top,w,h);
        for(int i=0;i<pixels.length;i++){
            int p=pixels[i],r=(p>>16)&255,g=(p>>8)&255,b=p&255;
            int min=Math.min(r,Math.min(g,b));
            pixels[i]=Math.max(r,Math.max(g,b))-min<53?min:0;
        }
        for(int level:new int[]{182,138,220}){
            for(int i=0;i<pixels.length;i++)mask[i]=pixels[i]>=level?1:0;
            for(int parts:new int[]{3,2,4})for(int k=0;k<parts;k++){
                int left=w*k/parts,right=w*(k+1)/parts;
                int start=-1;
                for(int y=0;y<=h;y++){
                    int marks=0;
                    if(y<h)for(int x=left;x<right;x++)marks+=mask[y*w+x];
                    if(marks>=2){if(start<0)start=y;continue;}
                    if(start<0)continue;
                    int height=y-start;
                    if(height>=w*.014 && height<=w*.065)
                        row(mask,w,left,right,start,y,top,best);
                    start=-1;
                }
            }
        }
        Arrays.fill(pixels,0);Arrays.fill(mask,0);
        return best;
    }
    private static void row(int[] m,int w,int left,int right,int a,int b,int top,Match best){
        int h=b-a,l=-1,last=-1;
        for(int col=left;col<=right;col++){
            boolean ink=false;
            if(col<right)for(int y=a;y<b;y++) if(m[y*w+col]!=0){ink=true;break;}
            if(ink){
                if(l<0)l=col;
                last=col;
            }
            if(l<0 || col<right && col-last<h*.42)continue;
            int width=last-l+1;
            if(l>w*.035 && last<w*.41 && width>h*2.5 && width<h*6.55
                    && (caption(m,w,l,last+1,a,b,"麦克风已开")
                    || caption(m,w,l,last+1,a,b,"麦克风已关")
                    || caption(m,w,l,last+1,a,b,"麦克风")))best.micY=top+b;
            if(width>h*4.2 && width<h*6.55) candidate(m,w,l,last+1,a,b,top,best);
            l=-1;
        }
    }
    private static void candidate(int[] m,int w,int l,int r,int t,int b,int top,Match best){
        int width=r-l,previous=l;
        float total=0,margin=0,minimum=1;
        for(int i=0;i<5;i++){
            int edge=l+Math.round(width*(i+1)/5f);
            if(i<4) {
                int cost=Integer.MAX_VALUE,guess=edge;
                for(int x=guess-width/40;x<=guess+width/40;x++){
                    int count=0;
                    for(int y=t;y<b;y++)count+=m[y*w+x];
                    int c=count*100+Math.abs(guess-x);
                    if(c<cost){cost=c;edge=x;}
                }
            }
            float[] g=glyph(m,w,previous,edge,t,b);
            previous=edge;
            float score=similarity(g,i);
            total+=score;minimum=Math.min(minimum,score);
            if(i<3)margin+=score-similarity(g,6+i);
            if(i==4 && (score<.70f || score-similarity(g,5)<.045f))return;
        }
        int score=Math.round(total*20);
        if(minimum<.61f || score<74 || margin<.19f)return;
        int cx=(l+r)/2;
        // Locate the actual bright speaker glyph above the matching caption.
        int half=w/19,low=Math.max(0,t-w*16/100),high=t-w*3/100;
        int ymin=high,ymax=low,xmin=w,xmax=0,count=0;
        for(int y=low;y<high;y++)for(int x=Math.max(0,cx-half);x<Math.min(w,cx+half);x++){
            if(m[y*w+x]==0)continue;
            ymin=Math.min(ymin,y);ymax=Math.max(ymax,y);
            xmin=Math.min(xmin,x);xmax=Math.max(xmax,x);count++;
        }
        if(count<w*w*.00021 || xmax-xmin<w*.023 || ymax-ymin<w*.023
                || ymax-ymin>w*.119 || Math.abs((xmin+xmax)/2-cx)>w*.028)return;
        int cy=top+(ymax+ymin)/2;
        if(best.x!=0 && (Math.abs(best.x-cx)>w*.04 || Math.abs(best.y-cy)>w*.04)){
            best.ambiguous=true;return;
        }
        if(score>best.score){best.x=cx;best.y=cy;best.labelY=top+b;best.score=score;best.margin=Math.round(margin*100);}
    }
}
