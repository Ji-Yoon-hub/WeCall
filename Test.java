package local.wecall;
public class Test {
    public static void main(String[] args) {
        FloatPress press=new FloatPress();
        for(int wait:new int[]{300,500,1000}){
            press.down(100,wait);
            if(press.timeout(99+wait)!=FloatPress.Result.NONE || press.timeout(100+wait)!=FloatPress.Result.HOLD
                    || press.timeout(101+wait)!=FloatPress.Result.NONE || press.move(true)
                    || press.up(200+wait,true)!=FloatPress.Result.NONE)throw new AssertionError("hold before lift");
            press.down(100,wait);
            if(press.up(101,false)!=FloatPress.Result.TAP || press.timeout(200+wait)!=FloatPress.Result.NONE)
                throw new AssertionError("tap");
            press.down(100,wait);
            if(!press.move(true) || press.timeout(200+wait)!=FloatPress.Result.NONE
                    || press.up(201+wait,false)!=FloatPress.Result.DRAG)throw new AssertionError("drag");
            press.down(100,wait);press.cancel();
            if(press.timeout(200+wait)!=FloatPress.Result.NONE || press.up(300+wait,false)!=FloatPress.Result.NONE)
                throw new AssertionError("cancel");
            press.down(100,wait);
            if(press.up(100+wait,false)!=FloatPress.Result.HOLD || press.timeout(200+wait)!=FloatPress.Result.NONE)
                throw new AssertionError("delayed callback");
        }
        System.out.println("15 floating gesture cases passed");
        Callers.Batch batch=new Callers.Batch();
        for(int i=0;i<500;i++)if(!batch.toggle("Name"+i))throw new AssertionError();
        if(batch.toggle("extra") || batch.names.size()!=500 || !batch.toggle("Name1")
                || !batch.toggle("extra") || batch.names.size()!=500 || batch.names.contains("Name1"))
            throw new AssertionError("batch limit");
        System.out.println("500 selections, overflow and replacement passed");
        java.util.Set<String> times=new java.util.HashSet<>(java.util.Arrays.asList("1320-90","480-600","550-650"));
        for(int m=0;m<1440;m++)if(Times.active(times,m)!=(m>=1320||m<90||m>=480&&m<650))throw new AssertionError("time "+m);
        System.out.println("1440 schedule cases passed");
        if(!Rules.recentWindow(1,10,3010)||Rules.recentWindow(1,10,3011)
                ||Rules.recentWindow(-1,10,10)||Rules.recentWindow(1,0,10)||Rules.recentWindow(1,20,10))
            throw new AssertionError("window before notice");
        for(String kind:new String[]{"语音","视频"})for(String prefix:new String[]{"","微信"}){
            Rules r=new Rules();r.notice(prefix+kind+"来电");
            if(r.voice==r.video || r.voice!=kind.equals("语音"))throw new AssertionError("type");
        }
        System.out.println("9 window order and media checks passed");
        for(int selected=0;selected<4;selected++)for(int media=0;media<4;media++){
            boolean expected=selected==3 && media!=3 || selected==1 && media==1 || selected==2 && media==2;
            if(Rules.mediaAllowed(selected,media)!=expected)throw new AssertionError("media gate");
            if(Rules.inspectHidden(selected,true,false,20)||Rules.inspectHidden(selected,false,false,3001)
                    || Rules.inspectHidden(selected,true,true,3000)!=(selected!=0))throw new AssertionError("caller gate");
        }
        System.out.println("16 hidden media combinations passed");
        for(int count:new int[]{0,1,3}){
            if(Modes.scheduleSave(count,true)!=(count==0?Modes.CLEAR_PLAN:Modes.ENABLE_PLAN)
                    || Modes.scheduleSave(count,false)!=(count==0?Modes.CLEAR_PLAN:Modes.NEED_DEVICE)
                    || Modes.pauseAfterListSave(true,count)!=(count==0)
                    || Modes.pauseAfterListSave(false,count))throw new AssertionError("list save "+count);
        }
        System.out.println("12 list save checks passed");
        int layouts=0;
        for(float density:new float[]{.75f,1,1.5f,2,2.625f,3,3.5f,4})
            for(int width:new int[]{280,320,360,411,540,600,720,768,840,1024,1280,1600})
                for(float scale:new float[]{1,1.3f,2}){
                    int px=Math.round(width*density);
                    LayoutSpec spec=new LayoutSpec(px,density,scale);
                    float content=(px-2*spec.inset)/density;
                    if(content<258 || content>1062 || spec.wide && content<660
                            || width<720 && spec.wide || width>=1024 && !spec.wide)
                        throw new AssertionError("layout "+width);
                    for(float pos:new float[]{0,.3f,.9f,1})
                        if(LayoutSpec.position(pos,px,20,60)>px-60)throw new AssertionError("floating");
                    layouts++;
                }
        System.out.println(layouts+" layout cases passed");
        int cases=0;
        for(int previous=0;previous<=3;previous++) for(int current:new int[]{0,previous})
            for(int channel=1;channel<=3;channel++) for(boolean on:new boolean[]{false,true}){
                int result=Modes.change(current,previous,channel,on);
                if(channel==3){
                    if(result!=(on?Math.max(1,previous):0))throw new AssertionError("master");
                } else if(((result&channel)!=0)!=on || (result&(3-channel))!=(current&(3-channel)))
                    throw new AssertionError("child");
                if(Modes.selected(result==0,(result&1)!=0,(result&2)!=0)!=result)
                    throw new AssertionError("sync");
                cases++;
            }
        for(int i=0;i<32;i++){
            boolean expected=(i&29)==13;
            if(Modes.speaker((i&4)!=0,i&3,(i&8)!=0,(i&16)!=0)!=expected)
                throw new AssertionError("speaker "+i);
            cases++;
        }
        System.out.println(cases+" control cases passed");
        for(String s:new String[]{"扬声器已关","扬声器已关闭","扬声器，已关","打开免提","开启扬声器"})
            if(!Rules.speakerOff(s))throw new AssertionError(s);
        for(String s:new String[]{null,"扬声器已开","扬声器已开启","麦克风已关","关闭扬声器","扬声器",""})
            if(Rules.speakerOff(s))throw new AssertionError(s);
        System.out.println("12 speaker label cases passed");
        java.util.Set<String> allowed=new java.util.HashSet<>(java.util.Arrays.asList("测试甲","测试乙"));
        if(!Callers.notice(allowed,"测试甲","邀请你语音通话...",null)
                || !Callers.notice(allowed,"微信","测试乙邀请你进行视频通话",null)
                || !Callers.notice(allowed,"测试甲邀请你语音通话",null,null)
                || Callers.notice(allowed,"测试甲乙","邀请你语音通话",null)
                || Callers.notice(allowed,"测试甲","测试乙邀请你语音通话",null)
                || Callers.notice(allowed,null,"邀请你语音通话",null)
                || Callers.notice(allowed,"微信","邀请你视频通话",null)
                || Callers.matches(allowed,"测试")
                || Callers.matches(allowed,"测试甲…")
                || Callers.matches(java.util.Collections.emptySet(),"测试甲"))
            throw new AssertionError("caller selection");
        System.out.println("10 caller cases passed");
        for(int flags=0;flags<64;flags++){
            boolean a=(flags&1)!=0,v=(flags&2)!=0,restricted=(flags&4)!=0,matched=(flags&8)!=0;
            boolean voice=(flags&16)!=0,video=(flags&32)!=0;
            boolean expected=(!restricted || matched) && ((flags>>4)==0 && a && v ||
                    (flags>>4)==1 && a || (flags>>4)==2 && v);
            if(Rules.lockedAllowed(a,v,restricted,matched,voice,video,100)!=expected ||
                    Rules.lockedAllowed(a,v,restricted,matched,voice,video,5000))throw new AssertionError(flags);
        }
        System.out.println("128 lock-screen cases passed");
        for (int mode=0;mode<7;mode++) {
            int[] pixels=new int[270*180];
            for(int y=0;y<180;y++) for(int x=0;x<270;x++) {
                boolean right=x>135;
                int dx=x-(right?214:56), dy=y-90-(mode==3 && right?25:0);
                int r2=dx*dx+dy*dy;
                if (r2>24*24 || mode==1 && !right || mode==2 && right) continue;
                pixels[y*270+x]=(right ^ (mode==5))?0x07c160:0xdc4848;
                if(r2<65 && mode!=4 && !(mode==6 && right)) pixels[y*270+x]=0xffffff;
            }
            ButtonPair.Target p=ButtonPair.find(pixels,270,180);
            if((mode==0)!=(p!=null) || p!=null && (p.x!=214 || p.y!=90))
                throw new AssertionError("button pair "+mode);
        }
        System.out.println("7 visual cases passed");
        for(int i=0;i<128;i++) {
            Rules r=new Rules();
            if ((i&1)!=0) r.inspect("邀请你语音通话...",false);
            if ((i&2)!=0) r.inspect("邀请你进行视频通话……",false);
            if ((i&4)!=0) r.inspect("拒绝",true);
            if ((i&8)!=0) r.inspect("接听",true);
            if ((i&16)!=0) r.inspect("接听",true);
            boolean expected = (i&4)!=0 && Integer.bitCount(i&24)==1 &&
                (((i&3)==1 && (i&32)!=0) || ((i&3)==2 && (i&64)!=0));
            if (r.allow((i&32)!=0,(i&64)!=0)!=expected) throw new AssertionError(i);
        }
        for (int i=0;i<256;i++) {
            Rules r=new Rules();
            if ((i&1)!=0) r.notice("邀请你进行语音通话...");
            if ((i&2)!=0) r.notice("微信视频通话");
            if ((i&4)!=0) r.action("拒接");
            if ((i&8)!=0) r.action("接听");
            if ((i&16)!=0) r.action("接通");
            r.action("回复");
            boolean expected=(i&132)!=0 && Integer.bitCount(i&24)==1 &&
                (((i&3)==1 && (i&32)!=0) || ((i&3)==2 && (i&64)!=0));
            if (r.allowNotice((i&32)!=0,(i&64)!=0,(i&128)!=0)!=expected) throw new AssertionError(i);
        }
        if(!Rules.fresh(0) || !Rules.fresh(3000) || Rules.fresh(3001) || Rules.fresh(-1)
                || Rules.fresh(270000)) throw new AssertionError("stale events");
        System.out.println("5 freshness cases passed");
        System.out.println("128 window + 256 notification cases passed");
    }
}
