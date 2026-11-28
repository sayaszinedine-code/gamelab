import json,re,math,glob,urllib.parse,collections,csv
RON_USD=1/4.5
# ---------- load ----------
crawl={}
import os
for fn in ['crawl.json','crawl2.json']:
  if os.path.exists(fn):
    try: crawl.update({int(k):v for k,v in json.load(open(fn)).items() if v})
    except Exception: pass
cands=json.load(open('cands.json')); matched=json.load(open('matched.json'))
# real prices for matched (part number -> price RON), keyed by icecat code we matched
price_by_code={}
for code,alt in matched.items():
  pr=cands[code]
  try: price_by_code[alt.upper()]=(float(pr['price_last'] or pr['price_median']), pr['shop'])
  except: pass
BR={'DELL':'Dell','Lenovo':'Lenovo','ASUS':'ASUS','Acer':'Acer','HP':'HP','Alienware':'Alienware','MSI':'MSI','Gigabyte':'Gigabyte','GIGABYTE':'Gigabyte','Razer':'Razer','Microsoft':'Microsoft','Samsung':'Samsung','Fujitsu':'Fujitsu','Dynabook':'Dynabook','Medion':'Medion','Huawei':'Huawei','LG':'LG'}
TEMA={'MSI':('#c8102e','#1a1a1a'),'ASUS':('#ff4d4d','#0f0f10'),'Lenovo':('#3d7bff','#0c1220'),'Razer':('#44d62c','#050a05'),'Acer':('#00c2ff','#04101c'),'HP':('#c084fc','#100a18'),'Alienware':('#2dd4bf','#06131a'),'Gigabyte':('#ff7a00','#160e05'),'Dell':('#60a5fa','#0b1220')}
def num(s,default=0.0):
  if s is None: return default
  m=re.search(r'-?\d+(?:[.,]\d+)?',str(s)); return float(m.group().replace(',','.')) if m else default
def slug(s): return re.sub(r'[^a-z0-9]+','-',s.lower()).strip('-')
def model_name(v):
  t=v['title'] or ''
  b=v['brand'] or ''
  t=re.sub(r'^'+re.escape(b)+r'\s+','',t,flags=re.I)
  m=re.split(r'\s+(?:Copilot\+ PC\s+)?(?:Intel|AMD|Qualcomm|Apple|MediaTek|NVIDIA)\b',t,maxsplit=1)
  n=m[0].strip()
  return n or v['name']
def cpu_score(fam,model):
  s=f"{fam} {model}".lower()
  if re.search(r'ultra 9|i9|ryzen 9|ryzen ai 9|ryzen ai max|x elite|x2 elite',s): return 4
  if re.search(r'ultra 7|i7|ryzen 7|ryzen ai 7|core 7|x plus',s): return 3
  if re.search(r'ultra 5|i5|ryzen 5|ryzen ai 5|core 5',s): return 2
  return 1
def gpu_score(g):
  g=g.lower()
  for k,v in [('5090',10),('4090',9),('5080',8.5),('4080',7.5),('5070 ti',7),('5070',6),('4070',5.5),('5060',5),('4060',4.5),('5050',4),('4050',3.5),('3050',2.5),('rtx pro 5000',8),('rtx pro 3000',6),('rtx pro 2000',5),('rtx pro 1000',4),('rtx pro 500',3),('2000 ada',4.5),('1000 ada',3.5),('500 ada',2.5),('a500',2),('radeon 8060',5),('rtx',3)]:
    if k in g: return v
  return 0
def feats(v):
  f=v['f']
  disc=f.get('Discrete graphics card')=='Yes'
  gpu=(f.get('Discrete graphics card model') if disc else (f.get('On-board graphics card model') or f.get('On-board graphics card family'))) or 'Gráficos integrados'
  gpu=gpu.replace('®','').replace('™','').strip()
  ram=num(f.get('Internal memory'),8)
  ssd=f.get('Total storage capacity') or f.get('Total SSDs capacity') or ''
  ssdtb=num(ssd,512)/(1 if 'TB' in ssd else 1024)
  inch=num(re.search(r'\(([\d.,]+)"\)',f.get('Display diagonal','')).group(1) if re.search(r'\(([\d.,]+)"\)',f.get('Display diagonal','')) else 15.6)
  return disc,gpu,ram,ssdtb,inch
def X(v):
  f=v['f']; disc,gpu,ram,ssd,inch=feats(v)
  b=BR.get(v['brand'],v['brand'])
  name=model_name(v).lower()
  prem=1 if re.search(r'thinkpad x1|xps|zbook|precision|elitebook 8|elitebook x|dragonfly|rog|blade|alienware|legion 9|legion pro 7|yoga|zenbook|spectre|pro max|premium|predator',name+' '+b.lower()) else 0
  budget=1 if re.search(r'\bv1[45]\b|ideapad|vivobook|aspire|extensa|\b250\b|\b255\b|travelmate|ideapad slim 3|inspiron|dell 1[45]\b|dc1',name) else 0
  return [1,math.log(ram),ssd,inch,cpu_score(f.get('Processor family',''),f.get('Processor model','')),gpu_score(gpu),1 if disc else 0,num(f.get('Maximum refresh rate'),60)/100,prem,budget,1 if f.get('Display technology')=='OLED' or 'OLED' in (f.get('Panel type') or '') else 0]
def lstsq(A,y,lam=0.3):
  n=len(A[0]); M=[[sum(a[i]*a[j] for a in A)+(lam if i==j and i>0 else 0) for j in range(n)] for i in range(n)]; r=[sum(a[i]*yy for a,yy in zip(A,y)) for i in range(n)]
  for i in range(n):
    p=max(range(i,n),key=lambda k:abs(M[k][i])); M[i],M[p]=M[p],M[i]; r[i],r[p]=r[p],r[i]
    for k in range(n):
      if k!=i:
        fct=M[k][i]/M[i][i]; M[k]=[a-fct*b for a,b in zip(M[k],M[i])]; r[k]-=fct*r[i]
  return [r[i]/M[i][i] for i in range(n)]
import sys;sys.path.insert(0,'.')
from price import precio as precio_ref
# ---------- convert ----------
def tr_os(s):
  s=s or ''
  if 'Windows 11 Pro' in s: return 'Windows 11 Pro'
  if 'Windows 11 Home' in s: return 'Windows 11 Home'
  if 'Windows 11' in s: return 'Windows 11'
  if 'Ubuntu' in s or 'Linux' in s: return 'Ubuntu Linux'
  if 'DOS' in s or 'No OS' in s or not s or s.strip() in ('No','None'): return 'Sin sistema operativo'
  return s[:30]
MAT={'Aluminium':'Aluminio','Plastic':'Plástico','Magnesium alloy':'Aleación de magnesio','Carbon fiber':'Fibra de carbono','Magnesium':'Magnesio','Metal':'Metal','Polycarbonate':'Policarbonato','Aluminium, Magnesium':'Aluminio y magnesio','Aluminium, Plastic':'Aluminio y plástico'}
HDN={'Full HD':'FHD','WUXGA':'WUXGA','WQXGA':'WQXGA','2.8K':'2.8K','3K':'3K','Quad HD':'QHD','WQHD':'WQHD','4K Ultra HD':'4K UHD','WQUXGA':'WQUXGA','HD':'HD','2.2K':'2.2K','2.5K':'2.5K','QHD+':'QHD+','WXGA':'WXGA','3.2K':'3.2K','2.5K+':'2.5K+'}
def ports(f):
  p=[]
  def q(k): return int(num(f.get(k),0))
  tb5=q('Thunderbolt 5 ports quantity'); tb4=q('Thunderbolt 4 ports quantity'); usb4=q('USB4 Gen 3x2 ports quantity')+q('USB4 Gen 2x2 ports quantity')+q('USB4 ports quantity')
  c=q('USB 3.2 Gen 2 (3.1 Gen 2) Type-C ports quantity')+q('USB 3.2 Gen 1 (3.1 Gen 1) Type-C ports quantity')
  a=q('USB 3.2 Gen 1 (3.1 Gen 1) Type-A ports quantity')+q('USB 3.2 Gen 2 (3.1 Gen 2) Type-A ports quantity')+q('USB 2.0 ports quantity')
  for n,lab in [(tb5,'Thunderbolt 5'),(tb4,'Thunderbolt 4'),(usb4,'USB4'),(c,'USB-C 3.2'),(a,'USB-A')]:
    if n: p.append(f"{n}× {lab}" if n>1 else lab)
  if q('HDMI ports quantity'): p.append('HDMI '+(f.get('HDMI version') or '').strip() if f.get('HDMI version') else 'HDMI')
  if f.get('Ethernet LAN')=='Yes': p.append('RJ-45')
  if f.get('Card reader integrated')=='Yes': p.append('lector SD')
  if f.get('Combo headphone/mic port')=='Yes': p.append('3.5 mm')
  s=', '.join(p) or 'No especificado'
  return s[:120]
def year(v):
  r=v.get('release') or ''
  m=re.search(r'(20\d\d)',r)
  if m: return int(m.group(1))
  g=(v['f'].get('Processor generation') or '')+' '+(v['f'].get('Processor model') or '')
  if re.search(r'Series 3|Ultra \(Series 2\)|2[0-9]{2}H|5[0-9]{3}|RTX 50|Ryzen AI',g+(v['f'].get('Discrete graphics card model') or '')): return 2025
  return 2025
rows=[];seen_ids=set();seen_cfg=set();per_name=collections.Counter();per_brand=collections.Counter()
items=sorted(crawl.values(),key=lambda v:(-(1 if v['code'] and v['code'].upper() in price_by_code else 0),-(1 if v['f'].get('Discrete graphics card')=='Yes' else 0),v['id']))
for v in items:
  f=v['f']; b=BR.get(v['brand'],v['brand'].title())
  if not v.get('img') or not v.get('code'): continue
  disc,gpu,ram,ssd,inch=feats(v)
  name=model_name(v)
  if len(name)<3 or re.fullmatch(r'[A-Z0-9.\-]+',name.replace(' ','')) and len(name.split())==1: name=v['name']
  fam=(f.get('Processor family') or '').replace('®','').replace('™','').strip(); mdl=(f.get('Processor model') or '').replace('®','').replace('™','').strip()
  if mdl and fam:
    last=fam.split()[-1].lower()
    if mdl.lower().startswith(last+'-') or mdl.lower().startswith(last+' '): mdl=mdl[len(last)+1:]
  cpu=f"{fam} {mdl}".strip()
  cfg=(b,name,cpu,gpu,ram,round(ssd,2),inch,f.get('Display resolution'))
  if cfg in seen_cfg: continue
  if per_name[name]>=4: continue
  if b=='Lenovo' and per_brand['Lenovo']>=330: continue
  seen_cfg.add(cfg); per_name[name]+=1; per_brand[b]+=1
  code=v['code']
  pid=slug(f"{b}-{code}")[:40]
  if pid in seen_ids: continue
  seen_ids.add(pid)
  real=None
  res=f.get('Display resolution','1920 x 1080 pixels').replace(' pixels','').replace(' x ',' × ')
  hd=HDN.get(f.get('HD type',''),f.get('HD type',''))
  panel=('OLED' if 'OLED' in (f.get('Display technology','')+f.get('Panel type','')) else ('Mini LED' if 'Mini' in f.get('Display technology','') else (f.get('Panel type') or 'IPS')))[:20]
  ramt=(f.get('Internal memory type') or 'DDR5').replace('-SDRAM','')
  clk=int(num(f.get('Memory clock speed'),0))
  ramtipo=(f"{ramt}-{clk}" if clk else ramt)[:20]
  wifi=(f.get('Top Wi-Fi standard') or 'Wi-Fi').split(' (')[0]
  bt=f.get('Bluetooth version'); wifi=(wifi+(f' + Bluetooth {bt}' if bt else ''))[:40]
  tec=('Retroiluminado' if f.get('Keyboard backlit')=='Yes' else 'Sin retroiluminación')+(' RGB' if f.get('Keyboard backlit colour')=='RGB' else '')+(', con teclado numérico' if f.get('Numeric keypad')=='Yes' else '')
  mat=f.get('Housing material') or ''
  W={'Aluminium':'Aluminio','Plastic':'Plástico','Magnesium alloy':'Aleación de magnesio','Magnesium':'Magnesio','Carbon fibre':'Fibra de carbono','Carbon fiber':'Fibra de carbono','Glass fibre':'Fibra de vidrio','Glass':'Vidrio','Metal':'Metal','Steel':'Acero','Recycled plastic':'Plástico reciclado','Aramid fibre':'Fibra de aramida','Leather':'Cuero'}
  parts=[]
  for x in [p.strip() for p in mat.split(',') if p.strip()]:
    x=re.sub(r'\s*\([^)]*\)','',x)
    x={'Polycarbonate':'Policarbonato','Acrylonitrile butadiene styrene':'Plástico ABS'}.get(x,W.get(x,x))
    if x not in parts: parts.append(x)
  chasis=(', '.join(parts) or 'No especificado')[:60]
  color=(f.get('Colour name') or f.get('Product colour') or 'No especificado')[:30]
  ta,tb=TEMA.get(b,('#9aa4b2','#0f1115'))
  npu=int(num(f.get('NPU performance up to'),0))
  tgp=int(num(f.get('Total Graphics Power (TGP)'),0))
  vram=int(num(f.get('Discrete graphics card memory'),0)) if disc else 0
  peso=num(f.get('Weight'),0); peso= peso/1000 if peso>20 else peso
  grosor=num(f.get('Height (rear)') or f.get('Height (front)') or f.get('Height'),0)
  if 'cm' in (f.get('Height (rear)') or f.get('Height (front)') or f.get('Height') or ''): grosor*=10
  r=dict(id=pid,marca=b,modelo=(f"{name} · {code}" if len(name)+len(code)<=57 else name)[:60],serie=(name.split()[0] if not re.match(r'^[A-Z]{2}\d',name) else b)[:30],
    precio=precio_ref(name,b,cpu_score(f.get('Processor family',''),f.get('Processor model','')),gpu,ram,ssd,'OLED' in (f.get('Display technology','')+f.get('Panel type','')),int(num(f.get('Maximum refresh rate'),60)),inch),cpu=cpu[:60] or 'No especificado',nucleos=int(num(f.get('Processor cores'),4)),turbo=min(round(num(f.get('Processor boost frequency') or f.get('Performance-core Max Turbo Frequency'),0),1),9.9),npu=npu,
    gpu=gpu[:60],vram=vram,tgp=tgp,ram=int(ram),ram_tipo=ramtipo,ssd=round(min(ssd,99),2),pantalla=round(inch,1),
    resolucion=(f"{res} ({hd})" if hd else res)[:40],panel=panel,hz=int(num(f.get('Maximum refresh rate'),60)),brillo=int(num(f.get('Display brightness'),0)),
    peso=round(peso,2),grosor=round(grosor,2),bateria=round(num(f.get('Battery capacity'),0),1),so=tr_os(f.get('Operating system installed')),
    puertos=ports(f),refrigeracion='No especificada por el fabricante',teclado=tec[:60],color=color,chasis=chasis,wifi=wifi,tema_a=ta,tema_b=tb,destacado=0,lanzamiento=year(v))
  r['_img']=v['img'];r['_icecat']=f"https://icecat.biz/p/{slug(b)}/{slug(code)}/{v['id']}.html";r['_real']=bool(real);r['_shop']=real[1] if real else None
  rows.append(r)
print('rows',len(rows),'real price',sum(r['_real'] for r in rows),'dGPU',sum(1 for r in rows if r['vram']))
print(collections.Counter(r['marca'] for r in rows))
json.dump(rows,open('rows.json','w'),ensure_ascii=False,indent=0)
