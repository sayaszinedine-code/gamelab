import json,os,glob,urllib.request,urllib.parse,time
from concurrent.futures import ThreadPoolExecutor
def slim(d):
  gi=d.get('GeneralInfo') or {}; img=d.get('Image') or {}
  feats={}
  for g in d.get('FeaturesGroups') or []:
    for f in g.get('Features') or []:
      try: feats[f['Feature']['Name']['Value']]=f.get('PresentationValue') or f.get('Value')
      except Exception: pass
  return {'id':gi.get('IcecatId'),'title':gi.get('Title'),'brand':gi.get('Brand'),'name':gi.get('ProductName'),
   'code':gi.get('BrandPartCode'),'family':((gi.get('ProductFamily') or {}).get('Value')),
   'series':((gi.get('ProductSeries') or {}).get('Value')),'cat':((gi.get('Category') or {}).get('Name') or {}).get('Value'),
   'release':gi.get('ReleaseDate'),'img':img.get('Pic500x500') or img.get('HighPic'),'imghi':img.get('HighPic'),
   'gallery':[x.get('Pic500x500') for x in (d.get('Gallery') or [])[:4]],'f':feats}
out={}
if os.path.exists('crawl.json'): out={int(k):v for k,v in json.load(open('crawl.json')).items()}
seeds=set()
for fn in glob.glob('ice/*.json')+glob.glob('ice2/*.json'):
  try:
    d=json.load(open(fn)).get('data') or {}
    if (d.get('Image') or {}).get('HighPic'):
      s=slim(d); out[int(s['id'])]=s; seeds.add(int(s['id']))
  except Exception: pass
todo=sorted({i for s in seeds for i in range(s-25,s+26)}-set(out))
print('seeds',len(seeds),'todo',len(todo),flush=True)
def g(i):
  url='https://live.icecat.biz/api/?'+urllib.parse.urlencode({'UserName':'openIcecat-live','Language':'en','icecat_id':i})
  for t in range(3):
    try:
      x=json.loads(urllib.request.urlopen(urllib.request.Request(url,headers={'User-Agent':'Mozilla/5.0'}),timeout=30).read()).get('data') or {}
      return i,x
    except urllib.error.HTTPError as e: return i,{}
    except Exception: time.sleep(2)
  return i,None
n=0
with ThreadPoolExecutor(8) as ex:
  for i,x in ex.map(g,todo):
    n+=1
    if x is None: continue
    gi=x.get('GeneralInfo') or {}
    if ((gi.get('Category') or {}).get('Name') or {}).get('Value')=='Laptops' and (x.get('Image') or {}).get('HighPic'):
      out[i]=slim(x)
    else: out[i]=None
    if n%500==0:
      json.dump(out,open('crawl.json','w')); print(n,sum(1 for v in out.values() if v),flush=True)
json.dump(out,open('crawl.json','w'))
print('done laptops',sum(1 for v in out.values() if v))
