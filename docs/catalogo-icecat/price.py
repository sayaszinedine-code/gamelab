import re
def seg(name,brand):
  n=(brand+' '+name).lower()
  if re.search(r'thinkpad x1|xps|zbook|precision|dragonfly|blade|alienware|legion 9|legion pro 7|spectre|pro max|titan|stealth|zephyrus|scar|aorus master|proart|yoga slim 7x|yoga pro|zenbook (s|duo)|x9-',n): return 1100
  if re.search(r'thinkpad|elitebook|latitude|probook|expertbook|travelmate|\bpro 1[3-6]|pro 14|pro 16|thinkbook|yoga|zenbook|swift|envy|predator|rog|legion|omen|raider|vector|aero',n): return 750
  if re.search(r'\bv1[457]\b|ideapad 1|ideapad slim 1|\b250\b|\b255\b|extensa|vivobook go|aspire (1|3|go)|dell 15|dc15|chromebook',n): return 330
  return 520
CPU={1:0,2:90,3:230,4:420}
def gpu_usd(g):
  g=g.lower()
  for k,v in [('5090',1900),('4090',1600),('5080',1150),('4080',900),('5070 ti',700),('5070',450),('4070',380),('5060',280),('4060',230),('5050',170),('4050',140),('3050',100),('rtx pro 5000',1900),('rtx pro 4000',1300),('rtx pro 3000',900),('rtx pro 2000',560),('rtx pro 1000',320),('rtx pro 500',170),('5000 ada',1600),('3500 ada',1000),('2000 ada',500),('1000 ada',300),('500 ada',150),('a500',120),('a1000',220),('radeon 8060',500),('radeon 8050',350),('rtx',250)]:
    if k in g: return v
  return 0
def ram_usd(r): return {4:-60,8:0,12:40,16:70,18:80,24:120,32:190,36:220,48:300,64:420,96:650,128:900}.get(int(r), int(r)*6)
def ssd_usd(t): return 0 if t<=0.3 else -10 if t<=0.6 else 50 if t<=1.1 else 160 if t<=2.1 else 380 if t<=4.1 else 700
def precio(name,brand,cpu_tier,gpu,ram,ssd,oled,hz,inch):
  p=seg(name,brand)+CPU[cpu_tier]+gpu_usd(gpu)+ram_usd(ram)+ssd_usd(ssd)+(150 if oled else 0)+(40 if hz>=144 else 0)+(120 if inch>=17.9 else 0)
  return max(299,int(round(p/50.0))*50-1)
