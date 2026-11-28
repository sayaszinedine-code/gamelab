import csv,json,os,time,urllib.parse,urllib.request
from concurrent.futures import ThreadPoolExecutor
r={(x['shop'],x['product_id']):x for x in csv.DictReader(open('products.csv',encoding='utf-8-sig'))}
u={}
for x in csv.DictReader(open('pn.csv',encoding='utf-8-sig')):
  pr=r.get((x['shop'],x['product_id'])); code=x['part_number'] or x['code']
  if pr and code and pr['is_refurbished']=='False': u.setdefault(code,pr)
json.dump(u,open('cands.json','w'))
def get(item):
  code,pr=item; fn=f"ice/{urllib.parse.quote(code,safe='')}.json"
  if os.path.exists(fn): return
  q=urllib.parse.urlencode({'UserName':'openIcecat-live','Language':'en','Brand':pr['brand'],'ProductCode':code})
  try:
    d=urllib.request.urlopen(urllib.request.Request('https://live.icecat.biz/api/?'+q,headers={'User-Agent':'Mozilla/5.0'}),timeout=30).read()
  except urllib.error.HTTPError as e: d=e.read() or b'{}'
  except Exception as e: return
  open(fn,'wb').write(d); time.sleep(0.2)
with ThreadPoolExecutor(6) as ex: list(ex.map(get,u.items()))
ok=0
for f in os.listdir('ice'):
  try:
    d=json.load(open('ice/'+f)).get('data') or {}
    if (d.get('Image') or {}).get('HighPic'): ok+=1
  except: pass
print('files',len(os.listdir('ice')),'with image',ok)
