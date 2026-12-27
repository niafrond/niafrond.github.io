#!/usr/bin/env bash
# Génère le projet Android (dossier android/, non versionné) : Capacitor + sources natives + icônes.
set -euo pipefail
cd "$(dirname "$0")"
MEDIA3=1.10.1

rm -rf android
[ -d node_modules ] || npm install --no-audit --no-fund
npx cap add android
rm -rf android/app/src/main/assets/public/tests android/app/src/androidTest android/app/src/test
cp -r src/main/java src/main/res android/app/src/main/
cp -r src/androidTest android/app/src/

# Android 10 minimum : MediaStore permet d'enregistrer sans autorisation de stockage
sed -i -E 's/minSdkVersion = [0-9]+/minSdkVersion = 29/' android/variables.gradle
grep -q 'minSdkVersion = 29' android/variables.gradle
cat >> android/app/build.gradle <<GRADLE

dependencies {
    implementation "androidx.media3:media3-transformer:$MEDIA3"
    implementation "androidx.media3:media3-effect:$MEDIA3"
    implementation "androidx.media3:media3-common:$MEDIA3"
    androidTestImplementation "androidx.test:core:1.6.1"
}
GRADLE

read -r NAME CODE < <(node -e "
  const m = require('fs').readFileSync('../version.js','utf8').match(/major:\s*(\d+),\s*minor:\s*(\d+),\s*patch:\s*(\d+)/);
  console.log(m.slice(1).join('.'), m[1]*1e6 + m[2]*1e3 + +m[3]);")
sed -i -E "s/versionCode [0-9]+/versionCode $CODE/; s/versionName \"[^\"]*\"/versionName \"$NAME\"/" android/app/build.gradle

python3 - <<'PY'
import xml.etree.ElementTree as ET
path = 'android/app/src/main/AndroidManifest.xml'
NS = 'http://schemas.android.com/apk/res/android'
A = lambda n: f'{{{NS}}}{n}'
ET.register_namespace('android', NS)
ET.register_namespace('tools', 'http://schemas.android.com/tools')
tree = ET.parse(path)
root = tree.getroot()
app = root.find('application')
for p in ('FOREGROUND_SERVICE', 'FOREGROUND_SERVICE_DATA_SYNC', 'FOREGROUND_SERVICE_MEDIA_PROCESSING',
          'POST_NOTIFICATIONS', 'WAKE_LOCK'):
    ET.SubElement(root, 'uses-permission', {A('name'): 'android.permission.' + p})
ET.SubElement(app, 'service', {
    A('name'): '.CompressService', A('exported'): 'false',
    A('foregroundServiceType'): 'dataSync|mediaProcessing'})
for act in app.findall('activity'):
    act.set(A('screenOrientation'), 'portrait')
ET.indent(tree, space='    ')
tree.write(path, encoding='unicode', xml_declaration=True)
PY

RES=android/app/src/main/res
for e in mdpi:48:108 hdpi:72:162 xhdpi:96:216 xxhdpi:144:324 xxxhdpi:192:432; do
  IFS=: read -r d s f <<< "$e"
  for n in ic_launcher:$s ic_launcher_round:$s ic_launcher_foreground:$f; do
    convert ../allege-videos/icon-512.png -resize "${n#*:}x${n#*:}" "$RES/mipmap-$d/${n%:*}.png"
  done
done
