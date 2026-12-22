set -eu
sdk=/opt/android-sdk
jar=$sdk/platforms/android-34/android.jar
lib=$sdk/build-tools/34.0.0/lib
aapt=/opt/aapt2-qemu/aapt2
out=$(mktemp -d ./out.XXXXXX)
echo "$out"
mkdir -p "$out/classes"
$aapt compile --dir res -o "$out/res.zip"
$aapt link -I "$jar" --manifest AndroidManifest.xml --java "$out/classes" -o "$out/base.apk" "$out/res.zip"
javac --release 8 -cp "$jar" -d "$out/classes" "$out"/classes/chat/near/lan/R.java Chat.java Lan.java ThemePalette.java ColorPickerView.java Chess.java Party.java Match.java Games.java
java -cp "$lib/d8.jar" com.android.tools.r8.D8 --min-api 26 --lib "$jar" --output "$out" "$out"/classes/chat/near/lan/*.class
python3 - "$out" <<'PY'
import sys,zipfile,os,struct
root=sys.argv[1]
# Repack before signing. Preserve aapt2's resources and align every stored entry.
source=root+'/base.apk'; target=root+'/aligned.apk'
with zipfile.ZipFile(source,'r') as src, zipfile.ZipFile(target,'w',allowZip64=True) as dst:
    for original in src.infolist():
        info=zipfile.ZipInfo(original.filename,original.date_time)
        info.compress_type=original.compress_type; info.comment=original.comment
        info.external_attr=original.external_attr; info.internal_attr=original.internal_attr
        info.create_system=original.create_system; info.extra=original.extra
        name=info.filename.encode('utf-8')
        if info.compress_type==zipfile.ZIP_STORED:
            offset=dst.fp.tell()+30+len(name)+len(info.extra)
            remainder=offset%4
            if remainder:
                # Valid private extra field. Minimum 4-byte header still permits
                # any 4-byte alignment, unlike blindly adding 1–3 padding bytes.
                payload=(4-remainder)%4
                info.extra+=struct.pack('<HH',0xd935,payload)+b'\0'*payload
        dst.writestr(info,src.read(original.filename),compress_type=info.compress_type)
os.replace(target,source)
# Append dex only after aligned resource entries have been rebuilt.
with zipfile.ZipFile(source,'a') as z:
    z.write(root+'/classes.dex','classes.dex',zipfile.ZIP_DEFLATED)
PY
umask 077
if [ ! -f near.p12 ]; then
 openssl rand -hex 24 > near.pass
 keytool -genkeypair -keystore near.p12 -storepass:file near.pass -alias near -keyalg RSA -keysize 2048 -validity 10000 -dname CN=NearChat
fi
java -jar "$lib/apksigner.jar" sign --ks near.p12 --ks-pass file:near.pass --out "$out/Near.apk" "$out/base.apk"
java -jar "$lib/apksigner.jar" verify --verbose "$out/Near.apk"
python3 - "$out/Near.apk" <<'PY'
import sys,zipfile,struct
with zipfile.ZipFile(sys.argv[1]) as z:
    assert z.testzip() is None
    assert z.getinfo('resources.arsc').compress_type==0
    for f in z.infolist():
        if f.compress_type: continue
        z.fp.seek(f.header_offset+26)
        offset=f.header_offset+30+sum(struct.unpack('<HH',z.fp.read(4)))
        print(f.filename,offset,'alignment remainder',offset%4)
        assert offset%4==0
PY
$aapt dump badging "$out/Near.apk"
