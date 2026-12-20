package local.wecall;
import android.graphics.*;
public class SpeakerVisualTest {
 public static void main(String[] args) {
  int count=0, pass=0;
  for(int size:new int[]{30,33,36,39,42,48}) {
   for(String value:new String[]{"扬声器已关","扬声器已开","麦克风已关","扬声器已关闭","扬声器已关 "}) {
    Bitmap b=Bitmap.createBitmap(1080,2460,Bitmap.Config.ARGB_8888);
    b.eraseColor(0xff353942);
    Canvas c=new Canvas(b);
    Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    p.setColor(0xffffffff);p.setTextSize(size);p.setTextAlign(Paint.Align.CENTER);
    c.drawText(value.trim(),840,2180,p);
    c.drawText("麦克风已关",240,2180,p);
    c.drawText("挂断",540,2180,p);
    if(!value.endsWith(" ")) c.drawCircle(840,2050,35,p);
    c.drawCircle(240,2050,35,p);
    SpeakerLabel.Match m=SpeakerLabel.find(b);
    boolean ok=m.found()==value.equals("扬声器已关") && (!m.found()||Math.abs(m.x-840)<10);
    if(m.voiceToolbar(b))ok=false;
    p.setColor(0xffed3540);c.drawCircle(540,2050,85,p);
    if(m.voiceToolbar(b)!=value.equals("扬声器已关"))ok=false;
    if(!ok)System.out.println("fail size="+size+" value="+value+" match="+m.found()+" score="+m.score);
    String caption=new String[]{"邀请你语音通话","邀请你视频通话","邀请你进行语音通话","邀请你进行视频通话","语音通话"}[count%5];
    p.setColor(0xffbbbbbb);
    c.drawText(caption,540,780,p);
    int media=SpeakerLabel.inviteMedia(b);
    if(media!=(caption.startsWith("邀请")?(caption.contains("语音")?1:2):0)){
        ok=false;System.out.println("caption fail "+caption+" "+size);
    }
    b.recycle();count++;if(ok)pass++;
   }
  }
  System.out.println("speaker visual tests "+pass+"/"+count);
 }
}
