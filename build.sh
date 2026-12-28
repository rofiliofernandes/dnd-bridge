#!/bin/bash
# Needs (Ubuntu): aapt apksigner zipalign dalvik-exchange libandroid-23-java default-jdk
set -e
cd "$(dirname "$0")"
J=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf out; mkdir -p out/gen out/cls out/t
aapt package -f -m -J out/gen -M AndroidManifest.xml -S res -I $J -F out/u.apk
javac -nowarn -source 8 -target 8 -bootclasspath $J -d out/cls $(find src out/gen -name '*.java')
javac -nowarn -d out/t src/com/dndbridge/app/Rules.java test/com/dndbridge/app/RulesTest.java
java -cp out/t com.dndbridge.app.RulesTest
dalvik-exchange --dex --min-sdk-version=26 --output=out/classes.dex out/cls
(cd out && aapt add u.apk classes.dex >/dev/null)
zipalign -f -p 4 out/u.apk out/a.apk
[ -f key.jks ] || keytool -genkeypair -keystore key.jks -storepass dndbridge -alias k -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=DND Bridge"
apksigner sign --ks key.jks --ks-pass pass:dndbridge --min-sdk-version 26 --out DND-Bridge.apk out/a.apk
