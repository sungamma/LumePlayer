# 手动构建脚本（Gradle daemon 本地 TCP 被网络权限拦截时的替代路径）：
# aapt2 编译/链接资源 -> javac(R+dovi) -> kotlinc(Compose 插件) -> d8 -> 打包 zipalign。
# 前置：先跑 resolve-deps.py 下载依赖到 ~/.cache/lumeplayer/toolchain/maven-cache，
# 并准备 JDK/Android SDK 35/kotlinc 2.2.20 到 toolchain 目录（路径见脚本常量，按需改）。
# 正常环境请直接用 ./gradlew assembleDebug，本脚本仅作应急。
import json, pathlib, subprocess, zipfile, shutil, os, sys
HOME = pathlib.Path.home()
SDK = HOME/".cache/lumeplayer/toolchain/android-sdk"
BT = SDK/"build-tools/35.0.0"
ANDROID_JAR = SDK/"platforms/android-35/android.jar"
JAVA_HOME = HOME/".cache/lumeplayer/toolchain/jdk"
KOTLINC = HOME/".cache/lumeplayer/toolchain/kotlinc/bin/kotlinc"
APP = pathlib.Path(__file__).resolve().parent.parent/"app"
WORK = HOME/".cache/lumeplayer/manual-build"
if WORK.exists() and not os.environ.get("REUSE"): shutil.rmtree(WORK)
WORK.mkdir(parents=True, exist_ok=True)
env = dict(os.environ, JAVA_HOME=str(JAVA_HOME))
def run(cmd, **kw):
    print("+", " ".join(str(c)[:120] for c in cmd[:6]), "..." if len(cmd)>6 else "")
    r = subprocess.run(cmd, env=env, capture_output=True, text=True, **kw)
    if r.returncode != 0:
        print(r.stdout[-4000:]); print(r.stderr[-4000:])
        raise SystemExit(f"FAILED {cmd[0]} rc={r.returncode}")
    return r

deps = json.loads(pathlib.Path("/tmp/deps.json").read_text())
jars, res_dirs, packages, jni_dirs, assets_dirs, aar_manifests = [], [], [], [], [], []
for dep in deps:
    p = pathlib.Path(dep)
    if p.suffix == ".jar":
        jars.append(p); continue
    out = WORK/"aar"/(p.parent.parent.name+"-"+p.stem)
    out.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(p) as z: z.extractall(out)
    if (out/"classes.jar").exists(): jars.append(out/"classes.jar")
    for extra in out.glob("libs/*.jar"): jars.append(extra)
    if (out/"res").exists() and any((out/"res").rglob("*")): res_dirs.append(out/"res")
    if (out/"jni").exists(): jni_dirs.append(out/"jni")
    if (out/"assets").exists(): assets_dirs.append(out/"assets")
    manifest = out/"AndroidManifest.xml"
    if manifest.exists(): aar_manifests.append(manifest)
    if manifest.exists():
        import re
        m = re.search(r'package="([^"]+)"', manifest.read_text(errors="ignore"))
        if m: packages.append(m.group(1))
print(f"jars={len(jars)} res={len(res_dirs)} packages={len(packages)}")

# aapt2 compile
flat_dir = WORK/"flat"; flat_dir.mkdir(exist_ok=True)
flats = []
for i, res in enumerate([APP/"src/main/res"] + res_dirs):
    out_zip = flat_dir/f"res{i}.zip"
    r = subprocess.run([str(BT/"aapt2"),"compile","--dir",str(res),"-o",str(out_zip)],
                       env=env, capture_output=True, text=True)
    if r.returncode != 0:
        print("aapt2 compile warn", res, r.stderr[-500:])
    elif out_zip.exists():
        flats.append(out_zip)

gen = WORK/"gen"; gen.mkdir(exist_ok=True)
resources_apk = WORK/"resources.apk"
manifest_text = (APP/"src/main/AndroidManifest.xml").read_text()
manifest_text = manifest_text.replace("<manifest ", '<manifest package="app.lumeplayer" ', 1)
manifest_text = manifest_text.replace("</manifest>",
  '<uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35"/></manifest>')
# 合并各 AAR 的 AndroidManifest：provider（含 startup 初始化 meta-data）、
# receiver、service、activity、权限。此前只硬编码一个无 meta-data 的
# InitializationProvider，EmojiCompat/ProcessLifecycle/ProfileInstaller
# 等初始化器都不会运行，与 Gradle 合并结果不一致。
import xml.etree.ElementTree as ET
ANDROID_NS = "http://schemas.android.com/apk/res/android"
ET.register_namespace("android", ANDROID_NS)
def _aname(el): return el.get(f"{{{ANDROID_NS}}}name")
merged_perms, merged_app_children = [], {}
for mf in aar_manifests:
    try: root = ET.parse(mf).getroot()
    except Exception: continue
    for child in root:
        tag = child.tag.split("}")[-1]
        if tag in ("uses-permission", "uses-feature", "permission"):
            if _aname(child) and _aname(child) not in manifest_text:
                merged_perms.append(ET.tostring(child, encoding="unicode"))
        elif tag == "application":
            for node in child:
                ntag = node.tag.split("}")[-1]
                key = (ntag, _aname(node))
                if key in merged_app_children:
                    # 同名 provider 合并 meta-data 子节点（如 androidx.startup）
                    existing = merged_app_children[key]
                    have = {_aname(c) for c in existing}
                    for sub in node:
                        if _aname(sub) not in have: existing.append(sub)
                else:
                    merged_app_children[key] = node
def _clean(el):
    for k in list(el.attrib):
        if k.startswith("{http://schemas.android.com/tools}"): del el.attrib[k]
        elif "${applicationId}" in str(el.attrib[k]):
            el.attrib[k] = el.attrib[k].replace("${applicationId}", "app.lumeplayer")
    for c in el: _clean(c)
    return el
app_children_xml = "".join(
    ET.tostring(_clean(n), encoding="unicode") for n in merged_app_children.values())
manifest_text = manifest_text.replace("<application", "".join(merged_perms).replace("${applicationId}", "app.lumeplayer") + "<application", 1)
manifest_text = manifest_text.replace("</application>", app_children_xml + "</application>")
print(f"manifest merge: perms={len(merged_perms)} app_children={len(merged_app_children)}")
tmp_manifest = WORK/"AndroidManifest.xml"; tmp_manifest.write_text(manifest_text)
cmd = [str(BT/"aapt2"),"link","-o",str(resources_apk),
       "-I",str(ANDROID_JAR),
       "--manifest",str(tmp_manifest),
       "--java",str(gen),
       "--min-sdk-version","26","--target-sdk-version","35",
       "--version-code","1","--version-name","0.1.0",
       "--auto-add-overlay"]
if packages: cmd += ["--extra-packages", ":".join(sorted(set(packages)))]
cmd += [str(f) for f in flats]
run(cmd)

# javac R.java + dovi
classes = WORK/"classes"; classes.mkdir(exist_ok=True)
r_java = list(gen.rglob("R.java"))
cp = ":".join([str(ANDROID_JAR)]+[str(j) for j in jars])
dovi = list((APP/"src/main/java/com/brouken/player/dovi").glob("*.java"))
run([str(JAVA_HOME/"bin/javac"),"-encoding","UTF-8","-source","17","-target","17",
     "-cp",cp,"-d",str(classes)]+[str(f) for f in r_java+dovi])

# kotlinc app sources
kt_sources = [str(p) for p in (APP/"src/main/java/app").rglob("*.kt")]
compose_plugin = HOME/".cache/lumeplayer/toolchain/kotlinc/lib/compose-compiler-plugin.jar"
run([str(KOTLINC),"-jvm-target","17","-language-version","2.2","-api-version","2.2","-cp",cp+":"+str(classes),
     "-Xplugin="+str(compose_plugin),
     "-d",str(classes)]+kt_sources)

# d8 dex
dex = WORK/"dex"; dex.mkdir(exist_ok=True)
app_jar = WORK/"app-classes.jar"
with zipfile.ZipFile(app_jar,"w") as z:
    for f in classes.rglob("*.class"):
        z.write(f, str(f.relative_to(classes)))
filtered_dir = WORK/"filtered-jars"; filtered_dir.mkdir(exist_ok=True)
seen=set(); filtered=[]
jars_sorted = sorted(jars, key=lambda j: 0 if ("-android" in str(j) or "-jvm" in str(j)) else 1)
for idx, jar in enumerate([app_jar]+jars_sorted):
    out_jar = filtered_dir/f"f{idx}.jar"
    with zipfile.ZipFile(jar) as zin, zipfile.ZipFile(out_jar,"w") as zout:
        for item in zin.infolist():
            if item.filename in seen: continue
            if item.filename.startswith("META-INF/") and item.filename.endswith((".SF",".RSA",".DSA")): continue
            seen.add(item.filename)
            zout.writestr(item, zin.read(item.filename))
    filtered.append(out_jar)
print(f"deduped jars={len(filtered)} classes={len(seen)}")
run([str(JAVA_HOME/"bin/java"),"-Xmx2g","-cp",str(BT/"lib/d8.jar"),
     "com.android.tools.r8.D8","--min-api","26","--output",str(dex)]+[str(j) for j in filtered])

# package arm64 + universal
for abi, suffix in [("arm64-v8a","arm64"), (None,"universal")]:
    tag = os.environ.get("APK_TAG", "debug")
    apk = WORK/f"lumeplayer-0.1.0-{suffix}-{tag}-unsigned.apk"
    with zipfile.ZipFile(resources_apk) as zin, \
         zipfile.ZipFile(apk,"w",zipfile.ZIP_DEFLATED) as zout:
        for item in zin.infolist():
            zout.writestr(item, zin.read(item.filename))
        for dexfile in sorted(dex.glob("classes*.dex")):
            zout.write(dexfile, dexfile.name)
        # Java 资源：META-INF/services 合并去重，其余运行时资源原样打包
        services, java_res = {}, {}
        for jar in filtered:
            with zipfile.ZipFile(jar) as zin:
                for item in zin.infolist():
                    n = item.filename
                    if n.endswith("/") or n.endswith(".class"): continue
                    if n.startswith("META-INF/services/") and not n.endswith("/"):
                        lines = [l.strip() for l in zin.read(n).decode("utf-8","ignore").splitlines()
                                 if l.strip() and not l.strip().startswith("#")]
                        services.setdefault(n, [])
                        for l in lines:
                            if l not in services[n]: services[n].append(l)
                    elif (n.endswith((".version", ".properties", ".gz", ".bin", ".kotlin_builtins"))
                          and "/maven/" not in n and n not in java_res):
                        java_res[n] = zin.read(n)
        for n, lines in services.items():
            zout.writestr(n, "\n".join(lines) + "\n")
        for n, data in java_res.items():
            zout.writestr(n, data)
        print(f"java resources: services={len(services)} other={len(java_res)}")
        for jni in jni_dirs:
            abis = [abi] if abi else [d.name for d in jni.iterdir() if d.is_dir()]
            for a in abis:
                d = jni/a
                if d.exists():
                    for so in d.glob("*.so"):
                        zout.write(so, f"lib/{a}/{so.name}", compress_type=zipfile.ZIP_STORED)
        for assets in assets_dirs:
            for f in assets.rglob("*"):
                if f.is_file():
                    zout.write(f, "assets/"+str(f.relative_to(assets)))
    aligned = WORK/f"lumeplayer-0.1.0-{suffix}-{tag}-aligned.apk"
    run([str(BT/"zipalign"),"-f","4",str(apk),str(aligned)])
    print("packaged", aligned, aligned.stat().st_size)
print("MANUAL_BUILD_OK")
