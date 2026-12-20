$ErrorActionPreference="Stop"
$PSNativeCommandUseErrorActionPreference=$true
Set-Location $PSScriptRoot
New-Item -ItemType Directory -Force out/visual/src,out/visual/out | Out-Null
Copy-Item src/SpeakerLabel.java,SpeakerVisualTest.java out/visual/src
Copy-Item out/debug.jks out/visual/out
(Get-Content build.ps1 | Where-Object {$_ -notmatch 'Test.java|local.wecall.Test|aapt2.exe" compile'}) -replace ' out/res.zip','' | Set-Content out/visual/build.ps1
'<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="local.wecallvisualtest"><uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35"/><application android:label="扬声器模拟测试"><activity android:name="local.wecall.Probe" android:exported="true"/></application></manifest>' | Set-Content out/visual/AndroidManifest.xml
'package local.wecall;
public class Probe extends android.app.Activity {
 public void onCreate(android.os.Bundle b) {
  super.onCreate(b);
  android.widget.TextView t=new android.widget.TextView(this);t.setText("正在测试模拟按钮");setContentView(t);
  new Thread(()->{SpeakerVisualTest.main(null);runOnUiThread(()->finish());}).start();
 }
}' | Set-Content out/visual/src/Probe.java
(Get-Content out/visual/src/SpeakerVisualTest.java -Raw).Replace('System.out.println(','android.util.Log.i("WeCallVision",') | Set-Content out/visual/src/SpeakerVisualTest.java
pwsh -File out/visual/build.ps1 *> out/visual/log.txt
adb install out/visual/WeCall.apk
try {
 adb shell am start -W -n local.wecallvisualtest/local.wecall.Probe
 Start-Sleep -Seconds 3
 $processId=adb shell pidof local.wecallvisualtest
 if($processId) {adb logcat -d --pid=$processId -s WeCallVision:I}
} finally {adb uninstall local.wecallvisualtest}
