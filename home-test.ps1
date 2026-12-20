$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
Set-Location $PSScriptRoot
New-Item -ItemType Directory -Force out/preview/src,out/preview/out | Out-Null
Copy-Item src/*.java out/preview/src
Copy-Item res out/preview -Recurse -Force
Copy-Item out/debug.jks out/preview/out
(Get-Content build.ps1 | Where-Object {$_ -notmatch 'Test.java|local.wecall.Test'}) | Set-Content out/preview/build.ps1
'<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="local.wecallpreview"><uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35"/><application android:debuggable="true" android:label="助手主页排版测试" android:icon="@mipmap/launcher" android:theme="@style/AppTheme"><activity android:name="local.wecall.Main" android:exported="true"/></application></manifest>' | Set-Content out/preview/AndroidManifest.xml
$m=Get-Content out/preview/src/Main.java -Raw
$m=$m.Replace('super.onCreate(b);','super.onCreate(b);Quick.connected=true;').Replace('        setContentView(scroll);render();','        p.edit().putBoolean("intro",true).putBoolean("popupHint",true).putBoolean("postHint",true).apply();
        setContentView(scroll);render();scroll.postDelayed(this::checkHome,550);')
$m=$m.Replace('    private boolean xiaomi()',@"
    private void checkHome(){
        try{
            for(Class<?> type:new Class[]{android.bluetooth.BluetoothHeadset.class,android.bluetooth.BluetoothA2dp.class})
                for(String m:new String[]{"connect","disconnect"}){
                    boolean visible=true;
                    try{type.getMethod(m,android.bluetooth.BluetoothDevice.class);}catch(Exception e){visible=false;}
                    android.util.Log.i("WeCallHome",type.getSimpleName()+" "+m+" visible="+visible);
                }
            int checks=0;
            String[] steps={"语音","视频","speaker","master","master","语音","视频","master","语音"};
            int[] target={1,3,3,0,3,2,0,2,3};
            for(int i=0;i<steps.length;i++){
                toggles.get(steps[i]).performClick();
                int mode=target[i];
                if(toggles.get("master").isChecked()!=(mode!=0)
                    || toggles.get("语音").isChecked()!=((mode&1)>0)
                    || toggles.get("视频").isChecked()!=((mode&2)>0)
                    || toggles.get("speaker").isEnabled()!=((mode&1)>0)
                    || toggles.get("speaker").isChecked()!=(i>=2 && (mode&1)>0))
                    throw new IllegalStateException("step "+i);
                checks+=5;
            }
            for(int i=0;i<2;i++){
                toggles.get("float").performClick();
                if(Options.selected(p)!=3 || !Monitor.enabled(p) || !toggles.get("master").isChecked()
                        || toggles.get("float").isChecked()!=(i==1))
                    throw new IllegalStateException("overlay visibility "+i);
                checks+=4;
            }
            android.util.Log.i("WeCallHome","control checks="+checks);
            scroll.postDelayed(()->{
                try(java.io.FileOutputStream out=openFileOutput("home.png",MODE_PRIVATE)){
                    android.graphics.Bitmap bmp=android.graphics.Bitmap.createBitmap(scroll.getWidth(),scroll.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
                    scroll.draw(new android.graphics.Canvas(bmp));
                    bmp.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);bmp.recycle();
                    toggles.get("restricted").performClick();
                    if(dialog!=null && dialog.isShowing()){
                        android.util.Log.i("WeCallHome","name editor open");
                        draft.add("测试一");draft.add("测试二");renderList();
                        android.view.ViewGroup item=(android.view.ViewGroup)list.getChildAt(0);
                        item.getChildAt(item.getChildCount()-1).performClick();
                        if(draft.size()!=1||!"测试二".equals(draft.get(0)))throw new IllegalStateException("delete");
                        android.util.Log.i("WeCallHome","delete passed");
                        dialog.dismiss();
                    }
                }catch(Exception e){android.util.Log.e("WeCallHome","error",e);}
                finish();
            },350);
        }catch(Exception e){android.util.Log.e("WeCallHome","check failed",e);finish();}
    }
    private boolean xiaomi()
"@)
$m | Set-Content out/preview/src/Main.java
pwsh -File out/preview/build.ps1 *> out/preview/log.txt
adb install out/preview/WeCall.apk
try {
 adb shell am start -W -n local.wecallpreview/local.wecall.Main
 Start-Sleep -Seconds 2
 adb logcat -d -s WeCallHome:I | Select-Object -Last 8
 python -c "import subprocess,io;from PIL import Image;b=subprocess.check_output(['adb','exec-out','run-as','local.wecallpreview','cat','files/home.png']); im=Image.open(io.BytesIO(b));im.thumbnail((540,1230));im.save('out/home.png')"
} finally {adb uninstall local.wecallpreview}
