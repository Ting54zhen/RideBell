# 还车铃 0.6.1 构建

在 JDK 17 与 Android SDK Platform 35、Build Tools 35.0.0 下，使用 PowerShell 7 从本目录运行。设置 ANDROID_HOME 指向已安装的 Android SDK。以下示例使用独立空构建目录，避免混入旧版类文件。

```powershell
$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
$tools=Join-Path $env:ANDROID_HOME 'build-tools/35.0.0'
$android=Join-Path $env:ANDROID_HOME 'platforms/android-35/android.jar'
$dir=New-Item -ItemType Directory -Path ('out-'+[guid]::NewGuid())
javac -encoding UTF-8 --release 8 -d "$dir/test" Motion.java tests/Stops.java
java -cp "$dir/test" local.ride.bell.Stops
& "$tools/aapt2.exe" compile --dir res -o "$dir/res.zip"
& "$tools/aapt2.exe" link -I $android --java $dir.FullName --manifest AndroidManifest.xml -o "$dir/base.apk" "$dir/res.zip"
$files=@((Get-ChildItem *.java).FullName)+@("$dir/local/ride/bell/R.java")
javac -encoding UTF-8 --release 8 -cp $android -d "$dir/classes" $files
$classes=(Get-ChildItem "$dir/classes/local/ride/bell/*.class").FullName
java -cp "$tools/lib/d8.jar" com.android.tools.r8.D8 --min-api 29 --lib $android --output $dir.FullName $classes
$z=[IO.Compression.ZipFile]::Open("$dir/base.apk",[IO.Compression.ZipArchiveMode]::Update)
try{[IO.Compression.ZipFileExtensions]::CreateEntryFromFile($z,"$dir/classes.dex",'classes.dex') | Out-Null}finally{$z.Dispose()}
& "$tools/zipalign.exe" -f 4 "$dir/base.apk" "$dir/aligned.apk"
java -jar "$tools/lib/apksigner.jar" sign --ks $env:RIDEBELL_KEYSTORE --out "$dir/RideBell.apk" "$dir/aligned.apk"
java -jar "$tools/lib/apksigner.jar" verify --verbose "$dir/RideBell.apk"
& "$tools/zipalign.exe" -c 4 "$dir/RideBell.apk"
```

RIDEBELL_KEYSTORE 指向本地签名证书库，密码由签名工具交互读取。更换签名无法直接覆盖同包名安装。源码包不含密钥或密码。
