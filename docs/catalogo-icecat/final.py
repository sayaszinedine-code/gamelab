import json,os,io,urllib.request
from concurrent.futures import ThreadPoolExecutor
from PIL import Image
ROOT='/home/joandry/sistema de comparacionde laptops/src/main/resources'
OK={'Lenovo','Dell','ASUS','HP','Acer','Alienware','MSI','Gigabyte','Samsung','Razer','Microsoft','Fujitsu','Dynabook','Huawei','LG','Medion'}
rows=[r for r in json.load(open('rows.json')) if r['marca'] in OK]
imgdir=f'{ROOT}/static/img/laptops/icecat'; os.makedirs(imgdir,exist_ok=True)
def dl(r):
  fn=f"{imgdir}/{r['id']}.webp"
  if os.path.exists(fn):
    with Image.open(fn) as im: return r['id'],im.size
  for url in [r['_img']]:
    try:
      raw=urllib.request.urlopen(urllib.request.Request(url,headers={'User-Agent':'Mozilla/5.0'}),timeout=40).read()
      im=Image.open(io.BytesIO(raw)).convert('RGB'); im.thumbnail((600,600)); im.save(fn,'WEBP',quality=80,method=5)
      return r['id'],im.size
    except Exception as e: print('fail',r['id'],e)
  return r['id'],None
with ThreadPoolExecutor(8) as ex: sizes=dict(ex.map(dl,rows))
rows=[r for r in rows if sizes.get(r['id'])]
print('with image',len(rows))
# ---- SQL ----
COLS=['id','marca','modelo','serie','precio','cpu','nucleos','turbo','npu','gpu','vram','tgp','ram','ram_tipo','ssd','pantalla','resolucion','panel','hz','brillo','peso','grosor','bateria','so','puertos','refrigeracion','teclado','color','chasis','wifi','tema_a','tema_b','destacado','lanzamiento']
def q(v):
  if isinstance(v,(int,float)) and not isinstance(v,bool): return str(v)
  return "'"+str(v).replace('\\','\\\\').replace("'","''")+"'"
out=['-- =====================================================================',
 '-- GameLab · Catálogo ampliado ('+str(len(rows))+' laptops) generado desde Icecat (Open Icecat).',
 '-- Specs y fotos: fichas del fabricante publicadas en icecat.biz. Precio: referencia',
 '-- ESTIMADA en USD a partir de las especificaciones (Icecat no publica precios).',
 '-- Lo ejecuta DatabaseConnection después de schema.sql. Una sentencia por línea.',
 '-- =====================================================================']
for r in rows:
  out.append(f"INSERT IGNORE INTO laptops ({', '.join(COLS)}) VALUES ({', '.join(q(r[c]) for c in COLS)});")
out+=['-- Stock inicial de la tienda para los modelos nuevos (igual que en schema.sql).','INSERT IGNORE INTO tienda_stock(laptop_id,unidades) SELECT id,5 FROM laptops;']
open(f'{ROOT}/db/catalogo_extendido.sql','w').write('\n'.join(out)+'\n')
# ---- fotos ----
sp=f'{ROOT}/static/img/laptops/sources.json'
src=json.load(open(sp))
for r in rows:
  w,h=sizes[r['id']]
  src[r['id']]={'src':f"img/laptops/icecat/{r['id']}.webp",'source':r['_icecat'],'original':r['_img'],'width':w,'height':h,
    'precioEstimado':True,'note':'Ficha y foto del fabricante vía Icecat. Precio de referencia estimado a partir de las especificaciones.'}
json.dump(src,open(sp,'w'),indent=2,ensure_ascii=False)
open(f'{ROOT}/static/js/photos.js','w').write('// Fotografías de fabricantes; procedencia en img/laptops/sources.json\nwindow.LAPTOP_PHOTOS = '+json.dumps(src,ensure_ascii=False)+';\n')
print('sources',len(src))
