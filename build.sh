#!/usr/bin/env bash
set -euo pipefail
node test.cjs
export LC_ALL=C.UTF-8
mkdir -p public/downloads
cp index.html ludo.html remote.html public/
for asset in emblem worlds speed fighter booth; do
  node -e 'global.window={};let a=process.argv[1];require("./"+a+".js");let url=window[a];if(!url.startsWith("data:image/png;base64,"))throw Error("Asset format");require("fs").writeFileSync("public/"+a+".png",Buffer.from(url.split(",")[1],"base64"))' "$asset"
done
if ! command -v convert >/dev/null; then sudo apt-get update -qq && sudo apt-get install -y imagemagick; fi
for img in public/*.png; do
  convert "$img" -strip -quality 88 "${img%.png}.webp"
done
for html in public/*.html; do
  sed -i 's#<script src="emblem.js"></script>#<script>window.emblem="emblem.png"</script>#g;s#<script src="worlds.js"></script>#<script>window.worlds="worlds.png"</script>#g;' "$html"
done
sdk="${ANDROID_HOME:?Android SDK required}"
bt=$(find "$sdk/build-tools" -mindepth 1 -maxdepth 1 -type d | grep -E '/[0-9]+\.[0-9]+\.[0-9]+$' | sort -V | tail -1)
jarfile=$(find "$sdk/platforms" -name android.jar | grep -E '/android-[0-9]+/android.jar$' | sort -V | tail -1)
base=$(pwd)
export PATH="$bt:$PATH"
keys=$(mktemp -d)
trap 'rm -f "$keys/release.jks"' EXIT
if [[ -n "${ANDROID_KEY_B64:-}" ]]; then
   printf '%s' "$ANDROID_KEY_B64" | base64 --decode > "$keys/release.jks"
   : "${KEY_PASSWORD:?Keystore password missing}"
else
   export KEY_PASSWORD=$(openssl rand -hex 32)
   keytool -genkeypair -alias maddy -keystore "$keys/release.jks" -storetype PKCS12 -storepass:env KEY_PASSWORD -keypass:env KEY_PASSWORD -dname "CN=MaddyInc, O=MaddyInc" -keyalg RSA -keysize 3072 -validity 10000
   echo '::warning::First edition signing certificate is temporary. Reuse the published binaries. Later releases need a stable key or a new install.'
fi
build(){
  local apk=$1 label=$2 pkg=$3 start=$4 icon=$5 extra=$6
  shift 6
  mkdir -p "build/$apk"
  (
   cd "build/$apk"
   mkdir -p res/drawable-nodpi classes dex assets
   convert "$base/public/$icon.png" -resize 256x256^ -gravity center -extent 256x256 -strip res/drawable-nodpi/icon.png
   for f in "$@"; do cp "$base/public/$f" assets/; done
   if [[ "$icon" == emblem ]]; then cp "$base/public/emblem.png" assets/; fi
   sed "s|@START@|$start|g" "$base/Main.java" > Main.java
   cat > AndroidManifest.xml <<EOF
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.maddyinc.$pkg" android:versionCode="301" android:versionName="3.0.1">
 <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35"/>
 <uses-permission android:name="android.permission.INTERNET"/>
 $extra
 <application android:label="$label" android:icon="@drawable/icon" android:usesCleartextTraffic="false" android:allowBackup="false" android:theme="@android:style/Theme.Material.NoActionBar">
  <activity android:name="studio.maddy.player.Main" android:configChanges="keyboardHidden|orientation|screenSize|smallestScreenSize|screenLayout" android:windowSoftInputMode="adjustResize" android:exported="true">
   <intent-filter>
    <action android:name="android.intent.action.MAIN"/>
    <category android:name="android.intent.category.LAUNCHER"/>
   </intent-filter>
  </activity>
 </application>
</manifest>
EOF
   aapt2 compile --dir res -o res.zip
   aapt2 link -o unsigned.apk -I "$jarfile" --manifest AndroidManifest.xml -A assets res.zip
   javac -encoding UTF-8 -source 8 -target 8 -classpath "$jarfile" -d classes Main.java
   jar cf classes.jar -C classes .
   d8 --min-api 26 --lib "$jarfile" --output dex classes.jar
   zip -q -j unsigned.apk dex/classes.dex
   zipalign -f 4 unsigned.apk aligned.apk
   out="$base/public/downloads/$apk.apk"
   apksigner sign --ks "$keys/release.jks" --ks-key-alias maddy --ks-pass env:KEY_PASSWORD --key-pass env:KEY_PASSWORD --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --v4-signing-enabled false --out "$out" aligned.apk
   apksigner verify --verbose --print-certs "$out"
   aapt dump badging "$out" | grep -E 'package:|launchable-activity:|sdkVersion:'
   unzip -tq "$out"
  )
}
origin=https://appassets.androidplatform.net
build LudoNoir 'Ludo Noir' ludonoir "$origin/ludo.html" emblem '<uses-permission android:name="android.permission.RECORD_AUDIO"/><uses-permission android:name="android.permission.MODIFY_AUDIO_SETTINGS"/><uses-feature android:name="android.hardware.microphone" android:required="false"/>' ludo.html worlds.png
build NoirRemote 'Noir Remote' noirremote "$origin/remote.html" emblem '' remote.html
build PoseAura PoseAura poseaura https://poseaura.smokysmile256.chatgpt.site/ booth '<uses-permission android:name="android.permission.CAMERA"/><uses-feature android:name="android.hardware.camera" android:required="false"/>'
build MemeFight MemeFight memefight https://memefight-maddytoons.deed.page/ fighter ''
sed -i 's/emblem\.png/emblem.webp/g;s/worlds\.png/worlds.webp/g' public/ludo.html public/remote.html
rm -f public/{emblem,worlds,speed,booth,fighter}.png
cd public/downloads
zip -q Noir-Android.zip LudoNoir.apk NoirRemote.apk
sha256sum *.apk *.zip > SHA256SUMS.txt
cat SHA256SUMS.txt
