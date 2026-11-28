from pathlib import Path
from ipaddress import ip_network
from html import escape
import zipfile

root = Path(__file__).resolve().parent
sections = []
def h(t): sections.append(('h', t))
def p(t): sections.append(('p', t))
def code(t): sections.append(('code', t))
def table(headers, rows): sections.append(('table', [headers] + rows))
def config(name, hostname, interfaces, routes=(), ipv6=False):
    lines = ['enable', 'configure terminal', 'hostname '+hostname]
    if ipv6: lines.append('ipv6 unicast-routing')
    for port, desc, addr, mask in interfaces:
        lines += ['', 'interface gigabitEthernet '+port, 'description '+desc]
        if ipv6: lines += ['ipv6 address '+addr, 'ipv6 address FE80::A link-local']
        else: lines += ['ip address '+addr+' '+mask]
        lines += ['no shutdown', 'exit']
    lines += [''] + list(routes) + ['end', 'write memory']
    (root/'configuraciones'/name).write_text('\n'.join(lines)+'\n')

h('Práctica de redes — Desarrollo para escribir a mano')
p('Las siguientes respuestas desarrollan los cuatro ejercicios de las fotografías. Las pruebas se describen como resultados esperados: no se han ejecutado en Packet Tracer. El paquete no contiene archivos .pkt.')
h('Ejercicio 1 — Red IPv4 10.0.0.0/8')
p('Paso 1. La red 10.0.0.0/8 pertenece a la clase A y al espacio de direcciones privadas. Su máscara por defecto es 255.0.0.0.')
table(['Característica','Resultado'], [['Red','10.0.0.0'],['Clase','A'],['Máscara','255.0.0.0 (/8)'],['Primera IP útil','10.0.0.1'],['Última IP útil','10.255.255.254'],['Broadcast','10.255.255.255']])
p('Paso 2. Bits de host = 32 − 8 = 24. Hosts útiles = 2^24 − 2 = 16 777 214. Se excluyen la dirección de red y la de broadcast.')
p('Paso 3. Dibujar un router conectado a un switch y tres servidores conectados al switch.')
code('Router G0/0 — Switch G0/1\nServidor 1 Fa0 — Switch Fa0/1\nServidor 2 Fa0 — Switch Fa0/2\nServidor 3 Fa0 — Switch Fa0/3')
p('Paso 4. Asignar la primera IP útil al router y las siguientes direcciones a los servidores.')
table(['Equipo','IPv4','Máscara','Gateway'],[['Router G0/0','10.0.0.1','255.0.0.0','—']]+[[f'Servidor {i}',f'10.0.0.{i+1}','255.0.0.0','10.0.0.1'] for i in range(1,4)])
p('Paso 5. La interfaz LAN del router funciona como puerta de enlace. Los servidores pertenecen a la misma red. Desde el servidor 1 se comprueba el acceso con ping a 10.0.0.1, 10.0.0.3 y 10.0.0.4. Se espera recibir respuestas.')
config('Pregunta1_R-LAB.txt','R-LAB',[('0/0','LAN_SERVIDORES','10.0.0.1','255.0.0.0')])

h('Ejercicio 2 — Direccionamiento IPv6')
p('Paso 1. Se usan dos redes: Desarrollo, 2001:DB8:FACE:1::/64; y Soporte, 2001:DB8:FACE:2::/64. El prefijo /64 reserva 64 bits para identificar la red y 64 para el identificador de interfaz.')
p('Paso 2. Dibujar un router con G0/0 conectado al switch Desarrollo y G0/1 conectado al switch Soporte. Conectar dos PC a cada switch.')
code('PC D1 y PC D2 — Switch Desarrollo — G0/0 Router G0/1 — Switch Soporte — PC S1 y PC S2')
p('Paso 3. Asignar las direcciones. Todas las direcciones globales de la tabla utilizan longitud de prefijo 64.')
v6rows=[['Router G0/0','2001:DB8:FACE:1::1','FE80::A','—'],['Router G0/1','2001:DB8:FACE:2::1','FE80::A','—'],['PC Desarrollo 1','2001:DB8:FACE:1::10','FE80::10','FE80::A'],['PC Desarrollo 2','2001:DB8:FACE:1::11','FE80::11','FE80::A'],['PC Soporte 1','2001:DB8:FACE:2::20','FE80::20','FE80::A'],['PC Soporte 2','2001:DB8:FACE:2::21','FE80::21','FE80::A']]
table(['Equipo','IPv6 global /64','Link-local','Gateway'],v6rows)
p('Paso 4. Habilitar ipv6 unicast-routing en el router. No se requieren rutas estáticas porque ambas redes están directamente conectadas. FE80::A puede repetirse en las interfaces del router porque pertenecen a enlaces distintos; las PC deben tener link-local únicas dentro de cada enlace.')
p('Paso 5. Desde Desarrollo 1 se ejecutan ping 2001:DB8:FACE:2::20 y ping 2001:DB8:FACE:2::21. Desde Soporte 1 se ejecuta ping 2001:DB8:FACE:1::10. Se esperan respuestas entre las áreas; las capturas deben obtenerse al ejecutar las pruebas en el simulador.')
p('Observación: se utilizan los dos prefijos pedidos. La red 2001:DB8:FACE:2::/64 no está contenida en 2001:DB8:FACE:1::/64; son dos redes diferentes. No se asigna FE80::A a las PC para evitar duplicarla con el router en el mismo enlace.')
config('Pregunta2_R-IPV6.txt','R-IPV6',[('0/0','LAN_DESARROLLO','2001:DB8:FACE:1::1/64',''),('0/1','LAN_SOPORTE','2001:DB8:FACE:2::1/64','')],ipv6=True)

h('Ejercicio 3 — Subneteo FLSM')
p('Paso 1. Red inicial: 200.100.10.0/24, clase C, máscara 255.255.255.0. Se requieren cuatro subredes iguales.')
p('Paso 2. Se toman 2 bits para subredes porque 2^2 = 4. Nuevo prefijo = 24 + 2 = /26. Nueva máscara = 255.255.255.192.')
p('Paso 3. Quedan 32 − 26 = 6 bits de host. Cada subred tiene 2^6 − 2 = 62 hosts útiles. El salto es 256 − 192 = 64, por lo que las redes comienzan en 0, 64, 128 y 192 del último octeto.')
p('Paso 4. Completar la tabla. Todas las filas usan máscara 255.255.255.192 (/26).')
subs=list(ip_network('200.100.10.0/24').subnets(new_prefix=26))
table(['Subred','Red /26','Primera útil','Última útil','Broadcast'],[[str(i),str(n),str(n.network_address+1),str(n.broadcast_address-1),str(n.broadcast_address)] for i,n in enumerate(subs,1)])
p('Paso 5. Asignar la subred 1 a Operaciones y la 2 a Marketing. Reservar las subredes 3 y 4.')
table(['Equipo','IPv4 /26','Gateway'],[['Router G0/0','200.100.10.1','—'],['PC Operaciones 1','200.100.10.2','200.100.10.1'],['PC Operaciones 2','200.100.10.3','200.100.10.1'],['Router G0/1','200.100.10.65','—'],['PC Marketing 1','200.100.10.66','200.100.10.65'],['PC Marketing 2','200.100.10.67','200.100.10.65']])
p('Paso 6. Dibujar dos PC por área conectadas a su switch y cada switch conectado a una interfaz del router. Operaciones utiliza G0/0 y Marketing G0/1.')
p('Paso 7. Desde Operaciones 1 ejecutar ping 200.100.10.66 y ping 200.100.10.67. Desde Marketing 1 ejecutar ping 200.100.10.2. Se esperan respuestas en ambos sentidos. No se requieren rutas estáticas al estar ambas redes directamente conectadas.')
config('Pregunta3_R-FLSM.txt','R-FLSM',[('0/0','LAN_OPERACIONES','200.100.10.1','255.255.255.192'),('0/1','LAN_MARKETING','200.100.10.65','255.255.255.192')])

h('Ejercicio 4 — Subneteo VLSM')
p('Paso 1. Red principal: 172.24.0.0/14. Máscara: 255.252.0.0. El bloque comprende 172.24.0.0 a 172.27.255.255.')
p('Paso 2. Ordenar los requisitos de mayor a menor: LAN A, 2000 hosts; LAN B, 400; LAN C, 100; enlace punto a punto, 2.')
p('Paso 3. Elegir el menor número de bits h que cumpla 2^h − 2 ≥ hosts requeridos. El prefijo es 32 − h. Se usa /30 para el enlace, siguiendo el cálculo convencional de red y broadcast.')
table(['Segmento','Requeridos','Bits h','Cálculo / útiles','CIDR','Máscara'],[['LAN A','2000','11','2^11 − 2 = 2046','/21','255.255.248.0'],['LAN B','400','9','2^9 − 2 = 510','/23','255.255.254.0'],['LAN C','100','7','2^7 − 2 = 126','/25','255.255.255.128'],['Enlace','2','2','2^2 − 2 = 2','/30','255.255.255.252']])
p('Paso 4. Asignar los bloques consecutivamente, respetando sus límites.')
vlsm=[ip_network(s) for s in ['172.24.0.0/21','172.24.8.0/23','172.24.10.0/25','172.24.10.128/30']]
table(['Segmento','Red','Primera útil','Última útil','Broadcast'],[[label,str(n),str(n.network_address+1),str(n.broadcast_address-1),str(n.broadcast_address)] for label,n in zip(['LAN A','LAN B','LAN C','Enlace'],vlsm)])
assert all(n.subnet_of(ip_network('172.24.0.0/14')) for n in vlsm)
assert all(not a.overlaps(b) for i,a in enumerate(vlsm) for b in vlsm[i+1:])
assert all(n.num_addresses-2>=need for n,need in zip(vlsm,[2000,400,100,2]))
p('Paso 5. Dibujar dos routers. Conectar LAN A al router Central. Conectar LAN B y LAN C al router Sucursal. Unir ambos routers mediante sus interfaces G0/1.')
code('PC A — SW-A — G0/0 R-CENTRAL G0/1\n                               |\n                         G0/1 R-SUCURSAL\n                              /       \\\n                           G0/0       G0/2\n                            |           |\n                           SW-B        SW-C\n                            |           |\n                           PC B        PC C')
table(['Equipo / interfaz','IP','Máscara','Gateway'],[['Central G0/0','172.24.0.1','255.255.248.0','—'],['Central G0/1','172.24.10.129','255.255.255.252','—'],['Sucursal G0/1','172.24.10.130','255.255.255.252','—'],['Sucursal G0/0','172.24.8.1','255.255.254.0','—'],['Sucursal G0/2','172.24.10.1','255.255.255.128','—'],['PC A','172.24.0.2','255.255.248.0','172.24.0.1'],['PC B','172.24.8.2','255.255.254.0','172.24.8.1'],['PC C','172.24.10.2','255.255.255.128','172.24.10.1']])
p('Paso 6. Configurar rutas estáticas. En el router Central:')
routes=['ip route 172.24.8.0 255.255.254.0 172.24.10.130','ip route 172.24.10.0 255.255.255.128 172.24.10.130']
code('\n'.join(routes))
p('En el router Sucursal, configurar la ruta de retorno:')
back=['ip route 172.24.0.0 255.255.248.0 172.24.10.129']
code(back[0])
p('Paso 7. Desde PC A ejecutar ping 172.24.10.2. Desde PC C ejecutar ping 172.24.0.2. Se esperan respuestas en ambos sentidos. Las rutas de ida y retorno permiten la comunicación bidireccional.')
p('Paso 8. Conclusión: VLSM adapta el tamaño de cada subred al número de hosts. Los bloques propuestos están dentro de la red principal, no se superponen y cumplen los requisitos con las máscaras mínimas necesarias.')
config('Pregunta4_R-CENTRAL.txt','R-CENTRAL',[('0/0','LAN_A','172.24.0.1','255.255.248.0'),('0/1','ENLACE_SUCURSAL','172.24.10.129','255.255.255.252')],routes)
config('Pregunta4_R-SUCURSAL.txt','R-SUCURSAL',[('0/0','LAN_B','172.24.8.1','255.255.254.0'),('0/1','ENLACE_CENTRAL','172.24.10.130','255.255.255.252'),('0/2','LAN_C','172.24.10.1','255.255.255.128')],back)

h('Anexo — Montaje y comprobaciones en Packet Tracer')
p('Usar routers 2911, switches 2960, PC-PT y Server-PT. Crear un proyecto independiente por ejercicio. Los switches pueden conservar su configuración predeterminada: no se requieren VLAN adicionales ni direcciones de administración.')
p('Conectar router–switch y equipos–switch con Copper Straight-Through. Usar G0/1 del switch para el router y Fa0/1, Fa0/2 y Fa0/3 para los terminales. En el ejercicio 4 unir G0/1 de ambos routers con Copper Cross-Over. La topología 4 usa una PC representativa por LAN; no es necesario colocar miles de equipos.')
p('Abrir la pestaña CLI del router. Si aparece el diálogo inicial, responder no y pulsar Enter. Pegar el contenido del archivo correspondiente de configuraciones. El ejercicio 4 tiene dos archivos, uno por router. Los archivos .txt son comandos, no proyectos importables como .pkt.')
p('Configurar cada PC o servidor en Desktop → IP Configuration → Static con las tablas del ejercicio. En IPv6 introducir dirección, longitud 64, link-local y gateway. No se necesita DNS para hacer ping por dirección IP.')
p('Esperar a que los enlaces se pongan verdes. Ejecutar las pruebas indicadas. Si el primer ping falla durante ARP o descubrimiento de vecinos, repetirlo. Si persiste el fallo, revisar direcciones, máscaras, gateways y que las interfaces estén activadas.')
code('Verificación IPv4 en router:\nshow ip interface brief\nshow ip route\n\nVerificación IPv6 en router:\nshow ipv6 interface brief\nshow ipv6 route')
p('Las interfaces usadas deben mostrar up/up. En el ejercicio 4 las rutas estáticas aparecen con S. Guardar capturas reales de la topología y los ping. Finalmente usar File → Save As y guardar Pregunta1.pkt, Pregunta2.pkt, Pregunta3.pkt y Pregunta4.pkt. Estas acciones dentro del simulador siguen pendientes.')

html=['<!doctype html><html lang="es"><meta charset="utf-8"><title>Práctica de redes</title><style>body{font:16px/1.5 Arial,sans-serif;color:#182334;max-width:1100px;margin:40px auto;padding:0 24px}h2{color:#144d79;border-bottom:2px solid #144d79;padding-top:20px}table{border-collapse:collapse;width:100%;font-size:13px;margin:18px 0}th,td{border:1px solid #b4c3cf;padding:8px;text-align:left}th{background:#e5eef5}pre{background:#f0f4f7;padding:16px;white-space:pre-wrap}tr{break-inside:avoid}@media print{body{margin:0;padding:0;font-size:11pt}h2{break-after:avoid}table{font-size:9pt}@page{size:A4 landscape;margin:16mm}}</style><body>']
plain=[]
for typ,value in sections:
    if typ=='table':
        html.append('<table>')
        for i,row in enumerate(value):
            tag='th' if i==0 else 'td'
            html.append('<tr>'+''.join(f'<{tag}>{escape(c)}</{tag}>' for c in row)+'</tr>')
        html.append('</table>')
        plain.append('\n'.join(' | '.join(r) for r in value))
    else:
        tag={'h':'h2','p':'p','code':'pre'}[typ]
        html.append(f'<{tag}>{escape(value)}</{tag}>')
        plain.append(value)
html.append('</body></html>')
(root/'Desarrollo-paso-a-paso.html').write_text('\n'.join(html))
(root/'Desarrollo-paso-a-paso.txt').write_text('\n\n'.join(plain))

# Editable Word document using the standard Office Open XML format.
ns='http://schemas.openxmlformats.org/wordprocessingml/2006/main'
def wp(t,bold=False):
    prop='<w:rPr><w:b/></w:rPr>' if bold else ''
    return '<w:p><w:r>'+prop+'<w:t xml:space="preserve">'+escape(t)+'</w:t></w:r></w:p>'
body=[]
for typ,value in sections:
    if typ=='table':
        rows=[]
        for i,row in enumerate(value):
            rows.append('<w:tr>'+''.join('<w:tc>'+wp(c,i==0)+'</w:tc>' for c in row)+'</w:tr>')
        borders=''.join(f'<w:{s} w:val="single" w:sz="4" w:color="AABBCC"/>' for s in ['top','left','bottom','right','insideH','insideV'])
        body.append('<w:tbl><w:tblPr><w:tblBorders>'+borders+'</w:tblBorders></w:tblPr>'+''.join(rows)+'</w:tbl>')
    else:
        body += [wp(line,typ=='h') for line in value.splitlines()]
    body.append(wp(''))
body.append('<w:sectPr><w:pgSz w:w="16838" w:h="11906" w:orient="landscape"/><w:pgMar w:top="850" w:right="850" w:bottom="850" w:left="850"/></w:sectPr>')
with zipfile.ZipFile(root/'Desarrollo-paso-a-paso.docx','w',zipfile.ZIP_DEFLATED) as z:
    z.writestr('[Content_Types].xml','<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>')
    z.writestr('_rels/.rels','<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>')
    z.writestr('word/document.xml',f'<w:document xmlns:w="{ns}"><w:body>'+''.join(body)+'</w:body></w:document>')
(root/'LEEME.txt').write_text('CONTENIDO Y ESTADO\n\nDesarrollo-paso-a-paso.docx: documento editable para copiar a mano.\nDesarrollo-paso-a-paso.html: versión para abrir en navegador e imprimir.\nDesarrollo-paso-a-paso.txt: versión de texto.\nconfiguraciones/: comandos para los routers de los cuatro ejercicios.\n\nPENDIENTE: crear las topologías en Packet Tracer, configurar terminales, ejecutar los ping y guardar los cuatro .pkt. No se incluyen archivos .pkt ni evidencias simuladas. Los comandos están preparados, pero no se han ejecutado en Packet Tracer.\n')
with zipfile.ZipFile(root.parent/'Practica-redes-desarrollo-y-configuraciones.zip','w',zipfile.ZIP_DEFLATED) as z:
    for path in sorted(root.rglob('*')):
        if path.is_file() and path.suffix!='.py': z.write(path, path.relative_to(root))
print('Creados documento Word, HTML, TXT, cinco configuraciones de router y paquete ZIP. Cálculos VLSM verificados; simulación pendiente.')
