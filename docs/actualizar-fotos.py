"""Vuelve a descargar SOLO las fotos verificadas de sources.json.
Ejecutar desde la raíz: python3 docs/actualizar-fotos.py (requiere Pillow).
Para nuevos modelos, verificar la foto e incorporar su ID y procedencia al manifiesto.
No se utiliza una foto de otro modelo como sustituto.
"""
import io,json
from pathlib import Path
from urllib.request import Request,urlopen
from PIL import Image
ROOT=Path(__file__).resolve().parents[1]/'src/main/resources/static'
p=ROOT/'img/laptops/sources.json'
photos=json.loads(p.read_text())
for key,photo in photos.items():
 try:
  with urlopen(Request(photo['original'],headers={'User-Agent':'Mozilla/5.0'}),timeout=25) as response:
   im=Image.open(io.BytesIO(response.read())).convert('RGBA')
  im.thumbnail((1000,750));im.save(ROOT/photo['src'],optimize=True)
  photo.update(width=im.width,height=im.height)
  print('OK',key)
 except Exception as error:print('Conservada copia local:',key,error)
p.write_text(json.dumps(photos,indent=2,ensure_ascii=False))
(ROOT/'js/photos.js').write_text('// Fotografías oficiales; fuentes en img/laptops/sources.json\nwindow.LAPTOP_PHOTOS = '+json.dumps(photos,ensure_ascii=False)+';\n')
