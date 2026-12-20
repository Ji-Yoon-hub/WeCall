param([ValidateSet("debug","user")][string]$Variant="debug",[switch]$InitSigning)
$ErrorActionPreference="Stop"
$PSNativeCommandUseErrorActionPreference=$true
Set-Location $PSScriptRoot
$s=$env:ANDROID_HOME
if (!$s) { $s="$env:LOCALAPPDATA\Android\Sdk" }
$b="$s\build-tools\36.0.0"
$a="$s\platforms\android-37.0\android.jar"
if (!(Test-Path $a)) { $a="$s\platforms\android-37\android.jar" }
if (Test-Path "C:\Program Files\Android\Android Studio\jbr\bin\javac.exe") {
    $env:JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"
}
$env:Path="$env:JAVA_HOME\bin;$env:Path"
New-Item -Force -ItemType Directory out/test | Out-Null
javac -encoding UTF-8 -d out/test src/Rules.java src/ButtonPair.java src/Callers.java src/Modes.java src/Times.java src/LayoutSpec.java src/FloatPress.java Test.java
java -cp out/test local.wecall.Test

# Compile into an empty directory so deleted classes cannot enter a later build.
$classes="out/classes-"+[guid]::NewGuid().ToString("N")
New-Item -ItemType Directory $classes | Out-Null
$manifest="AndroidManifest.xml"
$sources=(Get-ChildItem src/*.java).FullName
$apk="WeCall.apk"
if ($Variant -eq "user") {
    [xml]$xml=Get-Content $manifest -Raw -Encoding utf8
    $ns="http://schemas.android.com/apk/res/android"
    $version=$xml.DocumentElement.GetAttribute("versionName",$ns)
    $app=$xml.manifest.application
    foreach ($node in @($app.ChildNodes)) {
        if ($node -is [System.Xml.XmlElement] -and $node.GetAttribute("name",$ns) -in '.Demo','.Demo$Result') {
            [void]$app.RemoveChild($node)
        }
    }
    $app.SetAttribute("debuggable",$ns,"false") | Out-Null
    $app.SetAttribute("testOnly",$ns,"false") | Out-Null
    $manifest="out/user-manifest.xml"
    $xml.Save((Join-Path $PSScriptRoot $manifest))
    $sources=@($sources | Where-Object { (Split-Path $_ -Leaf) -notin "Demo.java","Diagnostics.java" }) + "user/Diagnostics.java"
    New-Item -Force -ItemType Directory dist | Out-Null
    $apk="dist/WeCall-$version-user.apk"
}
try {
    javac --release 11 -encoding UTF-8 -cp $a -d $classes $sources
    jar cf out/app.jar -C $classes .
} finally { Remove-Item -LiteralPath $classes -Recurse -Force }
& "$b\d8.bat" --min-api 26 --lib $a --output out out/app.jar
& "$b\aapt2.exe" compile --dir res -o out/res.zip
& "$b\aapt2.exe" link -I $a --manifest $manifest -o out/raw.apk out/res.zip
jar uf out/raw.apk -C out classes.dex
& "$b\zipalign.exe" -f 4 out/raw.apk out/aligned.apk
if ($Variant -eq "user") {
    & "$PSScriptRoot/sign-user.ps1" -Apk $apk -Signer "$b\apksigner.bat" -InitSigning:$InitSigning
} else {
    if (!(Test-Path out/debug.jks)) {
        keytool -genkeypair -alias debug -keystore out/debug.jks -storepass android -keypass android -keyalg RSA -validity 3650 -dname CN=Debug
    }
    & "$b\apksigner.bat" sign --ks out/debug.jks --ks-pass pass:android --out $apk out/aligned.apk
}
& "$b\apksigner.bat" verify --verbose --print-certs $apk
if ($Variant -eq "user") {
    $hash=(Get-FileHash -Algorithm SHA256 $apk).Hash.ToLowerInvariant()
    "$hash  $(Split-Path $apk -Leaf)" | Set-Content "$apk.sha256" -Encoding ascii
}
