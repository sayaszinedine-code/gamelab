import json,os,re,time,urllib.parse,urllib.request
from concurrent.futures import ThreadPoolExecutor
c=json.load(open('cands.json'))
def has(code):
  d=json.load(open('ice/'+urllib.parse.quote(code,safe='')+'.json'))
  return bool(((d.get('data') or {}).get('Image') or {}).get('HighPic'))
def q(brand,code):
  fn=f"ice2/{urllib.parse.quote(brand+'|'+code,safe='')}.json"
  if os.path.exists(fn): d=json.load(open(fn))
  else:
    url='https://live.icecat.biz/api/?'+urllib.parse.urlencode({'UserName':'openIcecat-live','Language':'en','Brand':brand,'ProductCode':code})
    try: raw=urllib.request.urlopen(urllib.request.Request(url,headers={'User-Agent':'Mozilla/5.0'}),timeout=30).read()
    except urllib.error.HTTPError as e: raw=e.read() or b'{}'
    except Exception: return None
    open(fn,'wb').write(raw); d=json.loads(raw or b'{}'); time.sleep(0.15)
  return d if ((d.get('data') or {}).get('Image') or {}).get('HighPic') else None
SUF=['GE','MZ','UK','SP','IX','FR','PB','MH','US','IV','CK','MB','RM','PG','HV','MX','SA','AU']
def alts(brand,code):
  if brand=='Lenovo' and re.fullmatch(r'[0-9A-Z]{8}[A-Z]{2}',code):
    return [code[:8]+s for s in SUF if code[:8]+s!=code]
  if brand=='Dell':
    m=re.fullmatch(r'(BTO\d+)([A-Z]{2}\d+)(EMEA)(.*)',code)
    if m: return [f"{m[1]}_{m[2]}_{m[3]}"+(('_'+m[4]) if m[4] else '')]
  return []
def work(item):
  code,pr=item
  if has(code): return (code,code)
  for a in alts(pr['brand'],code):
    if q(pr['brand'],a): return (code,a)
  return (code,None)
with ThreadPoolExecutor(6) as ex: res=list(ex.map(work,c.items()))
m={a:b for a,b in res if b}
json.dump(m,open('matched.json','w'),indent=0)
print('matched',len(m))
