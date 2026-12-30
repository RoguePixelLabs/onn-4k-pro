from pathlib import Path
import subprocess,zipfile,concurrent.futures,xml.etree.ElementTree as ET,io
dest=Path(__file__).resolve().parents[1]/'build'/'media3'
dest.mkdir(parents=True,exist_ok=True)
def fetch(spec):
 group,name,v,ext=spec.split(':')
 root='https://dl.google.com/dl/android/maven2/' if group.startswith('androidx') else 'https://repo.maven.apache.org/maven2/'
 base=root+group.replace('.','/')+'/'+name+'/'+v+'/'+name+'-'+v+'.'
 def get(suffix):
  f=dest/(name+'-'+v+'.'+suffix)
  if not f.exists():
   data=subprocess.check_output(['curl.exe','-fsSL','--retry','2',base+suffix])
   f.write_bytes(data)
  return f
 f=get(ext)
 if ext=='aar':
  with zipfile.ZipFile(f) as z:
   f.with_suffix('.jar').write_bytes(z.read('classes.jar'))
   if 'R.txt' in z.namelist() and z.read('R.txt').strip():print(name,'resources',z.read('R.txt')[:110])
  if name=='media3-ui':
   with zipfile.ZipFile(io.BytesIO(f.with_suffix('.jar').read_bytes())) as full,zipfile.ZipFile(f.with_suffix('.jar'),'w',8) as small:
    for k in full.namelist():
     if any(x in k for x in ['Subtitle','CaptionStyle','SpannedToHtml','HtmlUtils','META-INF/']):small.writestr(k,full.read(k))
  pom=ET.parse(get('pom'))
  print(name,[(x.findtext('{*}artifactId'),x.findtext('{*}version')) for x in pom.findall('./{*}dependencies/{*}dependency') if x.findtext('{*}groupId')!='androidx.media3'])
specs=['androidx.media3:media3-'+s+':1.11.2:aar' for s in 'common container decoder datasource database extractor exoplayer exoplayer-hls exoplayer-dash'.split()]
specs+=["androidx.media3:media3-ui:1.11.2:aar","com.google.guava:guava:33.3.1-android:jar","com.google.guava:failureaccess:1.0.2:jar","androidx.annotation:annotation-jvm:1.9.1:jar","androidx.annotation:annotation-experimental:1.3.1:aar","androidx.exifinterface:exifinterface:1.3.6:aar","androidx.concurrent:concurrent-futures:1.2.0:jar","org.jetbrains.kotlin:kotlin-stdlib:2.1.20:jar"]
with concurrent.futures.ThreadPoolExecutor(6) as pool:list(pool.map(fetch,specs))

