# 依赖解析/下载脚本：按 POM 递归解析 native-app 的 Maven 依赖并下载到本地缓存，
# 供 manual-build.py 使用。正常环境用 Gradle 即可，不需要本脚本。
import os, re, sys, urllib.request, xml.etree.ElementTree as ET, pathlib, json
# Use curl via subprocess for proxy handling
import subprocess
CACHE = pathlib.Path.home()/".cache/lumeplayer/toolchain/maven-cache"
CACHE.mkdir(parents=True, exist_ok=True)
REPOS = ["https://dl.google.com/android/repository/addons_list-5.xml",] # placeholder
MAVEN = ["https://repo1.maven.org/maven2", "https://dl.google.com/dl/android/maven2"]
NS = {'m':'http://maven.apache.org/POM/4.0.0'}

def fetch(url, dest):
    if dest.exists() and dest.stat().st_size>0: return True
    dest.parent.mkdir(parents=True, exist_ok=True)
    r = subprocess.run(["curl","-sfL","-o",str(dest),url], timeout=300)
    return r.returncode==0 and dest.exists() and dest.stat().st_size>0

def pom_path(g,a,v):
    return CACHE/g.replace('.','/')/a/v/f"{a}-{v}.pom"

def get_pom(g,a,v):
    p = pom_path(g,a,v)
    if not p.exists():
        ok=False
        for repo in MAVEN:
            if fetch(f"{repo}/{g.replace('.','/')}/{a}/{v}/{a}-{v}.pom", p): ok=True; break
        if not ok: return None
    try: return ET.parse(p).getroot()
    except Exception: return None

def text(el, tag):
    e = el.find(f"m:{tag}", NS)
    return e.text.strip() if e is not None and e.text else None

def resolve_props(root, props, seen=None):
    # parent chain
    parent = root.find("m:parent", NS)
    if parent is not None:
        pg,pa,pv = text(parent,'groupId'),text(parent,'artifactId'),text(parent,'version')
        if pg and pa and pv:
            proot = get_pom(pg,pa,pv)
            if proot is not None: resolve_props(proot, props)
    pel = root.find("m:properties", NS)
    if pel is not None:
        for child in pel:
            tag = child.tag.split('}')[-1]
            if child.text: props[tag]=child.text.strip()
    return props

def subst(s, props, g=None,a=None,v=None):
    if s is None: return None
    def repl(m):
        k=m.group(1)
        if k in ('project.groupId','pom.groupId'): return g or k
        if k in ('project.artifactId','pom.artifactId'): return a or k
        if k in ('project.version','pom.version'): return v or k
        return props.get(k, m.group(0))
    return re.sub(r'\$\{([^}]+)\}', repl, s)

def managed_versions(root, props, g,a,v):
    managed={}
    dm = root.find("m:dependencyManagement/m:dependencies", NS)
    if dm is not None:
        for d in dm.findall("m:dependency", NS):
            dg,da,dv = subst(text(d,'groupId'),props,g,a,v), subst(text(d,'artifactId'),props,g,a,v), subst(text(d,'version'),props,g,a,v)
            dtype = text(d,'type'); scope=text(d,'scope')
            if dtype=='pom' and scope=='import' and dg and da and dv and '${' not in dv:
                # BOM import
                broot=get_pom(dg,da,dv)
                if broot is not None:
                    bprops=resolve_props(broot,{})
                    managed.update(managed_versions(broot,bprops,dg,da,dv))
            elif dg and da and dv:
                managed[(dg,da)]=dv
    parent = root.find("m:parent", NS)
    if parent is not None:
        pg,pa,pv = text(parent,'groupId'),text(parent,'artifactId'),text(parent,'version')
        proot=get_pom(pg,pa,pv) if pg else None
        if proot is not None:
            pprops=resolve_props(proot,{})
            for k,val in managed_versions(proot,pprops,pg,pa,pv).items():
                managed.setdefault(k,val)
    return managed

resolved={}
queue=[]
def version_key(v):
    # 近似 Gradle 的版本比较：数字段优先，alpha<beta<rc<正式版
    parts=re.split(r'[.\-_]',str(v))
    key=[]
    rank={'alpha':0,'beta':1,'rc':2,'cr':2,'snapshot':0,'final':3,'release':3,'':3}
    for part in parts:
        m=re.match(r'^(\d+)([a-zA-Z]*)(\d*)$',part)
        if m:
            key.append((1,int(m.group(1)),rank.get(m.group(2).lower(),3),int(m.group(3) or 0)))
        else:
            key.append((0,0,rank.get(part.lower(),1),0))
    return key
# Compose BOM 对齐：与 app/build.gradle.kts 的 compose-bom:2024.12.01 一致，
# 避免 foundation/animation 等被旧传递依赖拉低到 1.7.0 与 ui 1.7.6 混搭
BOM_PINS={}
_bom=get_pom("androidx.compose","compose-bom","2024.12.01")
if _bom is not None:
    BOM_PINS=managed_versions(_bom,resolve_props(_bom,{}),"androidx.compose","compose-bom","2024.12.01")
print(f"compose BOM pins={len(BOM_PINS)}")
def add(g,a,v):
    # 最高版本优先（与 Gradle 冲突解决一致），旧版先到不能锁定版本，
    # 否则会出现 lifecycle-viewmodel 2.6.1 + savedstate 2.8.7 这类混搭闪退
    if (g,a) in BOM_PINS: v=BOM_PINS[(g,a)]
    key=(g,a)
    old=resolved.get(key)
    if old is not None and version_key(old)>=version_key(v): return
    if old is not None: print(f"upgrade {g}:{a} {old} -> {v}")
    resolved[key]=v
    queue.append((g,a,v))

initial = [
 ("androidx.core","core-ktx","1.15.0"),
 ("androidx.activity","activity-compose","1.9.3"),
 ("androidx.compose.ui","ui","1.7.6"),
 ("androidx.compose.ui","ui-graphics","1.7.6"),
 ("androidx.compose.material3","material3","1.3.1"),
 ("androidx.compose.material","material-icons-extended","1.7.6"),
 ("androidx.lifecycle","lifecycle-runtime-ktx","2.8.7"),
 ("androidx.lifecycle","lifecycle-viewmodel-compose","2.8.7"),
 ("org.jetbrains.kotlinx","kotlinx-coroutines-android","1.11.0"),
 ("androidx.lifecycle","lifecycle-process","2.8.7"),
 ("com.squareup.okhttp3","okhttp","4.12.0"),
 ("io.coil-kt","coil-compose","2.7.0"),
 ("androidx.security","security-crypto","1.1.0-alpha06"),
 ("androidx.media3","media3-exoplayer","1.12.0-rc02"),
 ("androidx.media3","media3-extractor","1.12.0-rc02"),
 ("androidx.media3","media3-common","1.12.0-rc02"),
 ("androidx.media3","media3-datasource","1.12.0-rc02"),
 ("androidx.media3","media3-ui","1.12.0-rc02"),
 ("io.github.midasvo","libmpv","1.5.1"),
 ("org.jetbrains.kotlin","kotlin-stdlib","2.2.20"),
]
for g,a,v in initial: add(g,a,v)

while queue:
    g,a,v = queue.pop(0)
    if resolved.get((g,a)) != v: continue
    root=get_pom(g,a,v)
    if root is None:
        print("POM MISSING",g,a,v); continue
    props=resolve_props(root,{})
    managed=managed_versions(root,props,g,a,v)
    deps=root.find("m:dependencies",NS)
    if deps is None: continue
    for d in deps.findall("m:dependency",NS):
        scope=text(d,'scope') or 'compile'
        if scope in ('test','provided','system'): continue
        if text(d,'optional')=='true': continue
        dg=subst(text(d,'groupId'),props,g,a,v); da=subst(text(d,'artifactId'),props,g,a,v)
        dv=subst(text(d,'version'),props,g,a,v) or managed.get((dg,da))
        if not dg or not da or not dv or '${' in str(dv):
            print("SKIP unresolved",g,a,"->",dg,da,dv); continue
        # version ranges: take lower bound
        dv=re.sub(r'[\[\]()+]','',dv).split(',')[0]
        add(dg,da,dv)

print(f"resolved {len(resolved)} artifacts")
# download aar/jar: try aar first for androidx, else jar; check packaging
out=[]
for (g,a),v in sorted(resolved.items()):
    root=get_pom(g,a,v)
    packaging = text(root,'packaging') if root is not None else None
    exts = ['aar','jar'] if packaging=='aar' else ['jar','aar']
    got=None
    for ext in exts:
        dest=CACHE/g.replace('.','/')/a/v/f"{a}-{v}.{ext}"
        if dest.exists() and dest.stat().st_size>0: got=dest; break
        for repo in MAVEN:
            if fetch(f"{repo}/{g.replace('.','/')}/{a}/{v}/{a}-{v}.{ext}", dest):
                got=dest; break
        if got: break
    if got: out.append(str(got))
    else: print("DOWNLOAD FAIL",g,a,v,packaging)
pathlib.Path("/tmp/deps.json").write_text(json.dumps(out))
print(f"downloaded {len(out)}")
