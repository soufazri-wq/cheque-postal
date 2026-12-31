#!/usr/bin/env python3
import os, shutil, subprocess, zipfile
from pathlib import Path
ROOT=Path(__file__).resolve().parent
ORG=Path.home()/"workspace/android-link-organizer"
JAVA_HOME=ORG/"tools/jdk"; SDK=ORG/"tools/android-sdk"; BT=SDK/"build-tools/34.0.0"
ANDROID_JAR=SDK/"platforms/android-34/android.jar"
BUILD=ROOT/"build"; DIST=ROOT/"dist"
env=dict(os.environ, JAVA_HOME=str(JAVA_HOME), PATH=str(JAVA_HOME/"bin")+":"+os.environ["PATH"])
def run(cmd): print("+"," ".join(str(c) for c in cmd)); subprocess.run([str(c) for c in cmd],check=True,env=env)
if BUILD.exists(): shutil.rmtree(BUILD)
(BUILD/"classes").mkdir(parents=True); DIST.mkdir(exist_ok=True)
run([BT/"aapt2","compile","--dir",ROOT/"app/src/main/res","-o",BUILD/"res.zip"])
run([BT/"aapt2","link","-o",BUILD/"base.apk","-I",ANDROID_JAR,
     "--manifest",ROOT/"app/src/main/AndroidManifest.xml",
     "--min-sdk-version","24","--target-sdk-version","34",
     "--version-code","11","--version-name","2.0",BUILD/"res.zip"])
srcs=list((ROOT/"app/src/main/java").rglob("*.java"))
run([JAVA_HOME/"bin/javac","-encoding","UTF-8","-source","8","-target","8",
     "-cp",ANDROID_JAR,"-d",BUILD/"classes"]+srcs)
run([BT/"d8","--lib",ANDROID_JAR,"--min-api","24","--output",BUILD]+
    list((BUILD/"classes").rglob("*.class")))
out=DIST/"Cheque-Postal-2.0.apk"
with zipfile.ZipFile(BUILD/"base.apk") as zin, zipfile.ZipFile(BUILD/"unsigned.apk","w",zipfile.ZIP_DEFLATED) as z:
    for info in zin.infolist():
        # resources.arsc must stay uncompressed (Android 11+ rejects compressed arsc)
        ct=zipfile.ZIP_STORED if info.filename=="resources.arsc" else info.compress_type
        zi=zipfile.ZipInfo(info.filename,info.date_time); zi.compress_type=ct; zi.external_attr=info.external_attr
        z.writestr(zi,zin.read(info.filename))
    z.write(BUILD/"classes.dex","classes.dex")
    for f in (ROOT/"app/src/main/assets").rglob("*"):
        if f.is_file(): z.write(f,"assets/"+str(f.relative_to(ROOT/"app/src/main/assets")))
run([BT/"zipalign","-f","4",BUILD/"unsigned.apk",BUILD/"aligned.apk"])
run([BT/"apksigner","sign","--ks",ORG/"signing/debug.keystore",
     "--ks-pass","pass:android","--key-pass","pass:android",
     "--min-sdk-version","21","--v1-signing-enabled","true","--v2-signing-enabled","true","--v3-signing-enabled","true",
     "--out",out,BUILD/"aligned.apk"])
print("built",out)
