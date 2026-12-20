param([Parameter(Mandatory)][string]$Apk,[Parameter(Mandatory)][string]$Signer,[switch]$InitSigning)
$ErrorActionPreference="Stop"
$PSNativeCommandUseErrorActionPreference=$true
$dir=Join-Path $env:LOCALAPPDATA "WeCall\signing"
$key=Join-Path $dir "release.p12"
$secret=Join-Path $dir "password.dpapi"
if($InitSigning){
    if((Test-Path $key) -or (Test-Path $secret)){throw "Signing files already exist. Build without -InitSigning."}
    New-Item -ItemType Directory -Force $dir | Out-Null
    $bytes=New-Object byte[] 32
    [Security.Cryptography.RandomNumberGenerator]::Fill($bytes)
    $secure=ConvertTo-SecureString ([Convert]::ToHexString($bytes)) -AsPlainText -Force
    $secure | ConvertFrom-SecureString | Out-File -FilePath $secret -Encoding ascii -NoClobber
}
if(!(Test-Path $secret) -or (!$InitSigning -and !(Test-Path $key))){
    throw "Restore the signing files, or use -InitSigning only for the first user build."
}
$password=Get-Content $secret | ConvertTo-SecureString
try {
    $env:WECALL_SIGNING_SECRET=[Net.NetworkCredential]::new("",$password).Password
    if($InitSigning){
        keytool -genkeypair -alias wecall -keystore $key -storetype PKCS12 -storepass:env WECALL_SIGNING_SECRET -keyalg RSA -keysize 3072 -validity 15000 -dname "CN=Ji-Yoon Studio"
    }
    & $Signer sign --ks $key --ks-key-alias wecall --ks-pass env:WECALL_SIGNING_SECRET --v4-signing-enabled false --out $Apk out/aligned.apk
} finally {
    Remove-Item Env:WECALL_SIGNING_SECRET -ErrorAction SilentlyContinue
    $password.Dispose()
}
