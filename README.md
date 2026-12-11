# GameLab — Comparador de laptops gaming

Proyecto del curso de **Patrones de Diseño**. Aplicación web para comparar laptops gaming
lado a lado: **754 modelos de 11 marcas** (45 originales + 709 desde Icecat, ver `docs/catalogo-icecat/`), login con registro, **API REST en Java** y una
interfaz de una sola página (SPA) que navega sin recargar.

El backend aplica **7 patrones GoF de las tres familias**, cada uno resolviendo un
problema real del proyecto (no son ejemplos de adorno):

| Familia | Qué resuelve la familia | Patrones aplicados aquí |
|---|---|---|
| **Creacionales** | Mecanismos de **creación** de objetos, para ganar flexibilidad y reutilización del código | **Singleton** (4 variantes), **Factory Method**, **Builder** |
| **Estructurales** | Cómo **ensamblar** objetos y clases en estructuras mayores manteniendo la eficiencia | **Decorator**, **Composite** |
| **De comportamiento** | **Comunicación**, algoritmos y reparto de responsabilidades entre objetos | **Strategy**, **Observer** |
Paleta azul marino · blanco · dorado; estructura inspirada en la página de producto MSI Stealth 16 AI+.

- IDE: **IntelliJ IDEA** (Community o Ultimate)
- Java 17 o superior · Maven (viene incluido en IntelliJ)
- **MySQL 8** · única dependencia externa: el driver `mysql-connector-j` (Maven lo descarga solo)

## 1) Preparar la base de datos (una sola vez)
```bash
sudo mysql < src/main/resources/db/setup.sql
```
Crea la base `gamelab` y el usuario `gamelab` con la clave `CAMBIA_ESTA_CLAVE` (solo con permisos sobre esa base).
Cambia esa clave en `setup.sql` antes de ejecutarlo.
Las **tablas y los datos iniciales los crea la app sola** al arrancar (`db/schema.sql`).

Después copia la plantilla de conexión y pon tu clave (el archivo `db.properties` no se sube a Git):
```bash
cp src/main/resources/db.properties.example src/main/resources/db.properties
```
También puedes usar las variables de entorno `DB_URL`, `DB_USER` y `DB_PASSWORD`.

## Claves propias (opcional)
El proyecto **no incluye ninguna clave**. Sin ellas la tienda funciona igual: los códigos de desbloqueo salen en la consola,
el chat responde solo con reglas, el DNI se verifica en modo simulación (con `-Dgamelab.modoPrueba=true`) y el pago con tarjeta usa el QR local de prueba.

Para activar cada servicio, copia su plantilla sin «.example» y pon **tus propios** valores (los archivos reales están en `.gitignore`):

| Archivo | Para qué sirve | Dónde se obtiene la clave |
|---|---|---|
| `config/ia.properties` | IA del chatbot (Groq o DeepSeek) | https://console.groq.com/keys |
| `config/reniec.properties` | Verificación de DNI con RENIEC | Proveedor Decolecta (token propio) |
| `config/correo.properties` | Envío de códigos de desbloqueo por Gmail | Contraseña de aplicación de tu cuenta Gmail |
| `config/pagos.properties` | Cobro con tarjeta (Mercado Pago) | Panel de desarrolladores de Mercado Pago |
| `config/notificaciones.properties` | Avisos por correo, SMS o WhatsApp | Resend / Twilio (apagado por defecto) |

```bash
cp config/ia.properties.example config/ia.properties
```

## 2) Abrir y ejecutar en IntelliJ
1. `File → Open…` y elegir la carpeta del proyecto (IntelliJ detecta `pom.xml` y lo importa como proyecto Maven).
2. Abrir `src/main/java/com/gamelab/App.java` → clic derecho → **Run 'App.main()'**.
3. Entrar a **http://localhost:8080** → redirige al login.
4. Se entra con **DNI + contraseña**. Para probar sin configurar nada, arranca en **modo prueba**
   (en IntelliJ: `Run → Edit Configurations… → VM options: -Dgamelab.modoPrueba=true`). En ese modo hay pagos y DNI simulados
   y funcionan estas cuentas de demostración (DNI **ficticios**):

   | Cuenta | DNI | Contraseña | Pantalla |
   |---|---|---|---|
   | gamer (cliente) | `10000003` | `gamer123` | `/login.html` |
   | prof (cliente) | `10000004` | `patrones` | `/login.html` |

   Las cuentas del **personal** (administrador y vendedor) no vienen incluidas: créalas una vez con tu propia contraseña
   (se pide sin mostrarla en pantalla):
   ```bash
   mvn -q package
   java -cp target/comparador-laptops-1.0.0.jar com.gamelab.CrearPersonal admin 10000001 ADMIN "Administrador" admin@example.com
   java -cp target/comparador-laptops-1.0.0.jar com.gamelab.CrearPersonal vendedor 10000002 VENDEDOR "Vendedor" vendedor@example.com
   ```
   Luego entra por `/admin-login.html` o `/vendedor-login.html`.

   O crea tu cuenta en **Crear cuenta**: escribe tu DNI y pulsa «Verificar». Las cuentas
   antiguas sin DNI siguen entrando con «¿Cuenta antigua sin DNI? Entra con tu usuario».

Si el puerto 8080 está ocupado: `Run → Edit Configurations… → Program arguments: 9090`.

Demostración del patrón: ejecutar `src/test/java/com/gamelab/singleton/SingletonDemo.java`
(comprueba que 50 hilos obtienen la misma instancia, entre otras cosas).

Desde terminal, sin IDE (genera un jar con el driver incluido):
```bash
mvn -q package && java -jar target/comparador-laptops-1.0.0.jar
```

## Dónde está cada patrón

El código está organizado **por familia de patrones**: `src/main/java/com/gamelab/patrones/`

### Creacionales

| Patrón | Clases | Por qué se usa |
|---|---|---|
| **Singleton** | `creacional/singleton/` · `DatabaseConnection`, `SessionManager`, `UserRepository`, `LaptopRepository` | Abrir una conexión a MySQL es costoso y todas las peticiones deben ver **el mismo** registro de sesiones: si cada petición creara su propio objeto, un login no valdría para la siguiente. |
| **Factory Method** | `creacional/factory/` · `FabricaDeLaptops<F>`, `FabricaDesdeBD`, `FabricaDesdeFormulario` | Una `Laptop` nace de dos fuentes muy distintas: una fila de MySQL y un formulario de texto. Cada fábrica sabe leer la suya y todas entregan el mismo producto. |
| **Builder** | `creacional/builder/` · `LaptopBuilder` | `Laptop` tiene 34 campos: con un constructor de 34 argumentos es facilísimo intercambiar dos `int` sin que el compilador avise. El builder la arma paso a paso y con valores por defecto. |

Las **4 variantes de Singleton**: *lazy con doble verificación* (`DatabaseConnection` y
`SessionManager`), *initialization-on-demand holder* de Bill Pugh (`UserRepository`) y
*enum* (`LaptopRepository`).

### Estructurales

| Patrón | Clases | Por qué se usa |
|---|---|---|
| **Decorator** | `estructural/decorator/` · `ManejadorDecorador`, `ConBitacora`, `ConSesion` | Registrar cada petición y exigir sesión se repetía en todos los handlers. Ahora se apilan por fuera: `new ConBitacora(new ConSesion(new LaptopHandler()))`. |
| **Composite** | `estructural/composite/` · `Criterio`, `CriterioSimple`, `CriterioTexto`, `CriterioCompuesto` | El `WHERE` de la búsqueda se arma como un árbol: un criterio suelto y un grupo entero se usan igual, y los grupos se pueden anidar (un OR dentro de un AND). |

### De comportamiento

| Patrón | Clases | Por qué se usa |
|---|---|---|
| **Strategy** | `comportamiento/strategy/` · `CriterioDeOrden`, `Ordenes` | Cada forma de ordenar (precio, peso, Hz, marca…) es un objeto intercambiable. Añadir un orden nuevo no obliga a tocar el repositorio, y funciona además como lista blanca del `ORDER BY`. |
| **Observer** | `comportamiento/observer/` · `CatalogoObservador`, `InvalidadorDeCache`, `BitacoraDeCambios` | Al dar de alta, editar o eliminar una laptop hay que invalidar la caché y anotar el cambio. El repositorio solo anuncia «pasó esto» y cada observador reacciona. |

### Cómo comprobarlo

En IntelliJ, clic derecho sobre la clase → **Run**:

| Clase | Qué verifica |
|---|---|
| `test/java/com/gamelab/patrones/PatronesDemo.java` | Las **3 familias**: 30 comprobaciones (Builder, Factory Method, Composite, Decorator, Strategy, Observer y los 4 Singleton) |
| `test/java/com/gamelab/patrones/creacional/singleton/SingletonDemo.java` | Los Singleton bajo concurrencia: 50 hilos piden la instancia a la vez y todos reciben la misma |

## Validación del login y el registro

Las reglas están escritas **una sola vez** en `com.gamelab.validation.AuthValidation` y las
aplican tanto los endpoints (`AuthHandler`) como el repositorio (`UserRepository`). El
navegador repite las mismas reglas en `js/login.js` solo para avisar al instante: **la
comprobación que manda siempre es la del servidor**, porque el JavaScript se puede saltar.

| Campo | Longitud | Qué se acepta | Qué se rechaza |
|---|---|---|---|
| **Usuario** | exactamente **3 a 20** caracteres | minúsculas `a-z`, números `0-9`, punto `.` y guion bajo `_` | espacios, mayúsculas, acentos, `ñ`, símbolos |
| **Nombre** | **2 a 40** caracteres | **solo letras** (con acentos y `ñ`) y **un** espacio simple entre nombres | números, símbolos, guiones, apóstrofos, emojis, espacios dobles o en los extremos |
| **Contraseña (login)** | **1 a 64** | caracteres ASCII visibles | espacios, acentos, `ñ` |
| **Contraseña (registro)** | **8 a 64** | ASCII visibles **con** minúscula + MAYÚSCULA + número + símbolo | espacios, acentos, contraseñas sin variedad |
| **Confirmar contraseña** | — | debe coincidir exactamente | cualquier diferencia |
| **Términos** | — | hay que marcarlo | se rechaza en el servidor, no solo en el navegador |

### Lo que hace la página mientras escribes

- **No deja poner espacios** en usuario ni contraseña: la barra espaciadora no inserta nada y,
  si pegas un texto con espacios, se pegan las letras y se quitan los espacios (no se descarta
  todo el pegado).
- **El usuario se normaliza solo**: pasa a minúsculas y descarta los caracteres no permitidos.
- **El nombre solo admite letras**: al escribir o pegar se descartan números, símbolos y emojis,
  no deja empezar por espacio ni poner dos seguidos. Pegar `Ana23 <script> Torres-Lopez!!`
  deja `Ana script TorresLopez`.
- **Contador de caracteres** en cada campo (`12/20`), que se pone ámbar al llegar al tope.
- **Mensaje bajo cada campo** en cuanto sales de él, diciendo exactamente qué falta
  («Faltan caracteres: mínimo 3 (llevas 2)», «El nombre no puede llevar números»…).
- **Lista de requisitos de la contraseña** que se van marcando en verde uno a uno.
- **Borde verde y ✓** cuando el campo queda correcto.
- **Aviso de Bloq Mayús** al escribir la contraseña.
- **El botón está deshabilitado** hasta que todo el formulario es válido.

### Normalización antes de guardar

`AuthValidation.normalizeName()` recorta los espacios de los extremos y deja uno solo entre
palabras. Lo aplica `UserRepository.register()`, así que escribir `"   Ana   Torres  "` se
guarda como `"Ana Torres"` en vez de rechazarse. Validar y transformar están separados a
propósito: `name()` solo dice sí o no, nunca cambia el valor.

### Protección contra fuerza bruta

`ControlDeIntentos` (otro **Singleton**) cuenta los fallos por cuenta (con DNI o con usuario suman en el mismo contador):

- **4 intentos** fallidos seguidos → la cuenta se bloquea (respuesta `423`) hasta escribir el
  código de 6 dígitos que se envía por correo (ver más abajo).
- El mensaje avisa cuántos intentos quedan («Te queda 1 intento…» en el tercero).
- Los fallos caducan a los 15 minutos, y un login correcto borra el contador.
- El mensaje de error es **el mismo exista o no el usuario**, para no revelar qué cuentas
  están registradas.

### Protección contra el alta masiva de cuentas

El mismo Singleton limita los registros: **3 cuentas cada 10 minutos por dirección IP**
(respuesta `429`). Sin esto, un script podía crear cuentas sin freno — comprobado antes de
añadirlo: 10 de 10 altas seguidas se creaban sin problema.

### Qué se probó que NO pasa

| Intento | Resultado |
|---|---|
| `usuario=admin' OR '1'='1` | `400` — el usuario solo admite `[a-z0-9_.]` |
| `password=admin123' OR '1'='1` | `400` — y las consultas usan `PreparedStatement` |
| `usuario=ADMIN` / `usuario=admin ` (con espacio) | `400` |
| Falta el campo `usuario` o `password` | `400` |
| `nombre=<script>alert(1)</script>` | rechazado |
| `nombre=Ana 23`, `Ana😀`, `Jean-Luc`, `O'Brien` | rechazado (solo letras) |
| Sin marcar `acepto` | rechazado **en el servidor**, no solo en el navegador |
| Cuerpo de la petición > 16 KB | rechazado |

## Base de datos (MySQL · base `gamelab`)
| Tabla | Columnas principales |
|---|---|
| `usuarios` | `usuario` (PK), `nombre`, `rol`, `password_hash` (SHA-256), `creado` |
| `laptops` | `id` (PK), `marca`, `modelo`, `precio`, `cpu`, `gpu`, `ram`, `pantalla`, `peso`… (34 columnas, 45 filas, índices por marca/precio/gpu) |

- `db/setup.sql` → crea base y usuario (se ejecuta a mano, con `sudo mysql`).
- `db/schema.sql` → crea tablas e inserta los 3 usuarios demo y las 45 laptops (`INSERT IGNORE`, seguro de repetir). Lo ejecuta `DatabaseConnection` en cada arranque.
- Para ver los datos: `mysql -u gamelab -p gamelab` → `SELECT * FROM usuarios;`

## Estructura
```
pom.xml
README.md
docs/
└── diagramas-uml.drawio          ← 14 diagramas (abrir en draw.io)
src/
├── main/java/com/gamelab/
│   ├── App.java                  ← main: servidor HTTP en :8080 + pila de Decorator
│   ├── model/                    User · Session · Laptop · Json
│   ├── server/                   AuthHandler · LaptopHandler · StaticHandler · Http
│   └── patrones/                 ← los 7 patrones GoF, agrupados por familia
│       ├── creacional/
│       │   ├── singleton/        DatabaseConnection · SessionManager
│       │   │                     UserRepository · LaptopRepository
│       │   ├── builder/          LaptopBuilder
│       │   └── factory/          FabricaDeLaptops · FabricaDesdeBD · FabricaDesdeFormulario
│       ├── estructural/
│       │   ├── decorator/        ManejadorDecorador · ConBitacora · ConSesion
│       │   └── composite/        Criterio · CriterioSimple · CriterioTexto · CriterioCompuesto
│       └── comportamiento/
│           ├── strategy/         CriterioDeOrden · Ordenes
│           └── observer/         CatalogoObservador · InvalidadorDeCache · BitacoraDeCambios
├── main/resources/
│   ├── db.properties             URL, usuario y contraseña de MySQL
│   ├── db/setup.sql              crea base de datos y usuario (sudo mysql)
│   ├── db/schema.sql             tablas + 45 laptops (lo ejecuta la app al arrancar)
│   └── static/                   login.html · index.html (SPA) · css/ · js/
└── test/java/com/gamelab/patrones/
    ├── PatronesDemo.java                        ← las 3 familias (30 comprobaciones)
    └── creacional/singleton/SingletonDemo.java  ← 50 hilos → 1 instancia
```

## Flujo de registro
1. Pestaña **Crear cuenta** en `login.html` → `POST /api/register` (nombre, usuario, contraseña, confirmación).
2. `UserRepository.getInstance().register(...)` valida (formato del usuario, longitud de la
   contraseña, usuario repetido) y hace `INSERT INTO usuarios` con el hash SHA-256, usando la
   conexión única de `DatabaseConnection.getInstance()`.
   El método es `synchronized`: dos registros simultáneos del mismo nombre no pueden colarse.
3. Si es correcto, `SessionManager.getInstance().create(user)` abre la sesión y el usuario
   entra directo al comparador. Al reiniciar el servidor, los usuarios registrados se conservan.

## Flujo de inicio de sesión
1. `login.html` envía usuario/contraseña a `POST /api/login`.
2. `UserRepository.getInstance().authenticate(...)` valida el hash SHA-256.
3. `SessionManager.getInstance().create(user)` genera un token aleatorio y lo guarda.
4. El token viaja en la cookie `GAMELAB_SESSION` (HttpOnly). `StaticHandler` y
   `LaptopHandler` la validan con `SessionManager.getInstance().validate(token)`.
5. «Salir» llama a `POST /api/logout` → `invalidate(token)`.

## API REST del catálogo
Todo requiere sesión iniciada; escribir requiere además rol `ADMIN`.

| Método | Ruta | Qué hace |
|---|---|---|
| `GET` | `/api/laptops` | Lista paginada. Parámetros: `q`, `marca`, `gpu`, `panel`, `pantalla`, `precioMin`, `precioMax`, `orden`, `pagina`, `tam`. Devuelve `{total, pagina, paginas, items[]}` |
| `GET` | `/api/laptops/filtros` | Valores disponibles de cada filtro con su número de modelos + rangos mín/máx de las 14 características numéricas |
| `GET` | `/api/laptops/comparar?ids=a,b,c` | Hasta 4 modelos, en el orden pedido |
| `GET` | `/api/laptops/{id}` | Una laptop |
| `POST` | `/api/laptops` | Alta (**ADMIN**) |
| `PUT` | `/api/laptops/{id}` | Modificación (**ADMIN**) |
| `DELETE` | `/api/laptops/{id}` | Baja (**ADMIN**) |

El **filtrado, el orden y la paginación se resuelven en SQL** dentro de `LaptopRepository`,
con `PreparedStatement` y una lista blanca para el `ORDER BY` (no hay inyección SQL posible).
La interfaz nunca descarga el catálogo completo para mostrarlo: pide 12 modelos por página.

Ejemplo:
```bash
curl -s 'http://localhost:8080/api/laptops?marca=MSI&orden=precio-asc&tam=3' -b cookies.txt
```

## Interfaz dinámica (SPA)
- **Navegación sin recargas**: un router por `#/ruta` cambia entre inicio, catálogo, comparador, guía, soporte y administración, con transición de entrada.
- **Búsqueda contra el servidor** mientras escribes (debounce de 300 ms) e indicador de carga.
- **Filtros en vivo** (marca, GPU, pantalla, panel, precio, orden) con *chips* de lo que está aplicado y botón para quitarlos uno a uno.
- **Scroll infinito**: al llegar al final se pide la página siguiente a la API.
- **Esqueletos de carga**, barra de progreso global y avisos (*toasts*).
- **Comparador** de hasta 4 modelos: puntuaciones animadas, gráfico radar, tabla con el ganador de cada fila y veredicto. Las notas se normalizan con los rangos reales de todo el catálogo que envía `/api/laptops/filtros`.
- **Ficha de detalle** con enlace propio (`#/laptop/<id>`), «solo diferencias», tema claro/oscuro y diseño adaptable a móvil.
- **Panel de administración** (solo `ADMIN`): alta, edición y borrado de modelos contra la API; un usuario normal recibe `403`.

## Añadir laptops
Tres formas, de la más rápida a la más permanente:
1. **Interfaz**: inicia sesión como `admin`, pestaña **Administrar** → *+ Nueva laptop*.
2. **API**: `curl -X POST -b cookies.txt -d "id=...&marca=...&modelo=...&precio=..." http://localhost:8080/api/laptops`
3. **SQL**: añade una fila a `INSERT IGNORE INTO laptops` en `src/main/resources/db/schema.sql`
   (así el modelo se recrea en cualquier PC donde se ejecute el proyecto).

## Diagramas

`docs/diagramas-uml.drawio` — un solo archivo con **14 páginas**, abrible en
[draw.io](https://app.diagrams.net) (`File → Open from → Device`) o con el plugin
*Diagrams.net Integration* de IntelliJ:

| # | Diagrama | # | Diagrama |
|---|---|---|---|
| 1 | Casos de uso | 8 | Secuencia · Comparar laptops |
| 2 | Clases | 9 | Secuencia · Alta de laptop (admin) |
| 3 | **Patrones GoF: las 3 familias** | 10 | Secuencia · Cerrar sesión |
| 4 | **Patrón Singleton en detalle** | 11 | Actividades |
| 5 | Secuencia · Iniciar sesión | 12 | Componentes |
| 6 | Secuencia · Registrar cuenta | 13 | Organigrama |
| 7 | Secuencia · Consultar catálogo | 14 | Despliegue |

Son **6 diagramas de secuencia** (páginas 5 a 10), uno por cada caso de uso principal.

## Formulario de la empresa

Después de iniciar sesión, abre **Empresa** en la navegación superior (`/#/empresa`).
Incluye identidad del negocio, actividad, descripción, público objetivo, modalidad,
misión, visión, servicios y contacto, con vista previa y validaciones del navegador.
**Cargar ejemplo** completa datos ficticios para practicar; reemplaza el contacto antes
 de presentar una empresa real. **Guardar empresa** persiste todos los campos en la tabla
`empresa` de MySQL, una ficha compartida entre los usuarios. La tabla se crea automáticamente
al iniciar la aplicación con el esquema actualizado, sin borrar el catálogo ni los usuarios.
`GET /api/empresa` requiere sesión y `PUT /api/empresa` requiere rol ADMIN. El servidor
valida campos, longitudes y opciones, y utiliza consultas preparadas. El RUC opcional se
comprueba por su formato de 11 dígitos, no contra un registro oficial.

Si existía un borrador local y aún no hay una ficha en MySQL, se recupera para que el
administrador lo revise y lo guarde. Solo después de confirmar el guardado se elimina
ese borrador. Si falla la conexión, el formulario informa del error y permite reintentar.

## Acceso público, administrador y clientes

- `/login.html`: acceso público y registro de cuentas USER; al entrar muestra el catálogo/inicio.
- `/admin-login.html`: acceso exclusivo ADMIN; al entrar abre `/#/clientes`.
- El servidor verifica el rol en cada acceso, no solo en la interfaz. El registro público
  nunca concede rol de administrador. Las cookies de sesión se comparten en el mismo
  navegador: para probar dos cuentas simultáneamente usa perfiles separados.
- El panel **Clientes** permite crear, listar, buscar, editar y eliminar clientes de MySQL.
  Verifica DNI único de 8 dígitos, nombres, apellidos, correo y teléfono; dirección opcional.
  Las fichas creadas desde el formulario del usuario quedan vinculadas a su cuenta. Las altas manuales del administrador pueden no tener cuenta vinculada.
- API ADMIN: `GET/POST /api/clientes`, `PUT/DELETE /api/clientes/{id}`.
- La tabla `clientes` se crea automáticamente al reiniciar la aplicación.

### Consulta por DNI

`POST /api/clientes/dni` es exclusivo del administrador. Java consulta al proveedor
mediante HTTPS, con el token en Authorization; nunca se envía el token al navegador.
La respuesta completa nombres y apellidos, pero no guarda el cliente hasta pulsar Guardar.
Si la consulta falla se conservan los datos del formulario y se permite el ingreso manual.

El PDF utiliza el servicio anterior de APIS.net.pe. Su documentación actual remite a
[Decolecta](https://decolecta.gitbook.io/docs/servicios/integrations-2).
La integración utiliza por defecto `https://api.decolecta.com/v1/reniec/dni`.
Configura `RENIEC_API_TOKEN` con el token de tu cuenta del proveedor en las variables de
entorno de la configuración de ejecución de IntelliJ y reinicia la aplicación.
No publiques el token ni lo guardes en archivos versionados. Si tienes acceso al proveedor
anterior, puedes configurar `RENIEC_API_URL=https://api.apis.net.pe/v2/reniec/dni` y su
correspondiente token. La interfaz admite los nombres de campos de ambas versiones.
Las consultas reales requieren un token válido y servicio disponible; no se simulan
identidades si el proveedor falla. El servicio es de un tercero, no una conexión directa
al sitio oficial de RENIEC.

Prueba de validación sin MySQL: ejecutar `ClienteValidationDemo`.

### Configuración local del token (alternativa a IntelliJ)

Abre `config/reniec.properties` y escribe el token después de `reniec.token=`, sin
comillas. El archivo está excluido de Git y tiene permisos de lectura/escritura solo
para el propietario. Ejecuta la app con la carpeta del proyecto como directorio de
trabajo; también puedes indicar una ruta absoluta mediante `-Dreniec.config=/ruta/reniec.properties`.
Las variables de entorno tienen prioridad. El archivo se lee en cada consulta, así
que los cambios de token no requieren reinicio una vez ejecutada esta versión del código.

### Reglas del formulario de clientes

El navegador muestra instrucciones y errores debajo de cada campo. DNI: 8 dígitos;
teléfono: exactamente 9 dígitos, sin prefijo +51; correo: usuario@dominio.ext sin
espacios, con etiquetas de dominio válidas y sin puntos consecutivos en el usuario.
Al escribir o pegar se eliminan espacios del correo y caracteres no numéricos del
DNI/teléfono. Nombres y apellidos admiten letras con tildes y separadores simples,
pero no números ni espacios dobles. Dirección es opcional (máximo 200 caracteres).
Java vuelve a comprobar estas reglas en las altas y las ediciones antes de escribir
en MySQL. Los registros existentes no se modifican automáticamente.

## Preferencias y notificaciones del cliente

Las cuentas USER tienen un formulario flotante al iniciar sesión y el botón **Mis avisos**.
Pueden autorizar correo, SMS o WhatsApp para nuevas laptops y bajadas de precio.
Las preferencias se guardan por cuenta en MySQL. Empresa ahora es exclusiva de ADMIN.

La bandeja de envíos y las conexiones a Resend/Twilio están implementadas; los envíos
reales están desactivados hasta configurar los proveedores en el archivo privado
`config/notificaciones.properties`. Consulta [la guía de notificaciones](docs/notificaciones.md)
para configuración, activación, estados y limitaciones.

### Roles: administrador, vendedor y cliente

| Cuenta | Acceso | Qué puede hacer |
|---|---|---|
| Administrador (creado con `CrearPersonal`) | `/admin-login.html` | Todo: catálogo, clientes, empresas, reportes, panel, inventario, alertas y pedidos |
| Vendedor (creado con `CrearPersonal`) | `/vendedor-login.html` → `vendedor.html` | Ventas en mostrador con comprobante, cotizaciones, comparar, pedidos, clientes (crear y consultar), stock y su cuenta |
| Cliente (`gamer / gamer123`, DNI `10000003`, en modo prueba; o cualquier cuenta registrada) | `/login.html` | Comparar, comprar y seguir sus pedidos |

Cada acceso exige su rol: entrar por la pantalla equivocada cuenta como contraseña incorrecta.
El servidor aplica los permisos con el decorador `ConRol` (403 «Acceso denegado: solo el
administrador»). Tabla completa y guion de demostración en
[docs/PATRONES-PARA-EXPOSICION.md](docs/PATRONES-PARA-EXPOSICION.md#roles-administrador-y-vendedor).

### Login con DNI, verificación de identidad y DNI sintéticos

- **Login:** DNI de 8 dígitos (solo números, validado en vivo y otra vez en el servidor) + contraseña.
- **Registro:** el DNI se verifica con RENIEC (Decolecta) si hay token en `config/reniec.properties`.
  Si no hay token, no hay internet o el servicio falla, se usa una **SIMULACIÓN** claramente rotulada
  en pantalla y en la base (`usuarios.dni_fuente = 'SIMULACIÓN'`). Patrón Strategy: `VerificadorDni`.
- **DNI sintéticos:** el Singleton `GeneradorDniSintetico` genera DNI **FICTICIOS** (rango 9xxxxxxx) que no se
  repiten y los guarda en `dni_sinteticos`. Desde el 2026-11-11 no tiene pantalla: se usa por consola
  (`GeneradorDniSinteticoDemo`) o por `/api/dni-sintetico` (ADMIN, VENDEDOR). En la interfaz, un registro
  nuevo se verifica con el DNI real de la persona contra RENIEC.
- Migración automática: al arrancar, `schema.sql` agrega `usuarios.dni`, `dni_verificado`, `dni_fuente`,
  `tienda_pedidos.vendedor` y `tienda_pedidos.dni`, y las tablas `dni_sinteticos`, `cotizaciones` y
  `cotizacion_lineas`, solo si faltan. Las cuentas antiguas con ficha de cliente toman el DNI de su ficha.

Matriz de trazabilidad (pantalla → evento → patrón → clase.método → evidencia):
[docs/MATRIZ-TRAZABILIDAD.md](docs/MATRIZ-TRAZABILIDAD.md) · versión imprimible `docs/Matriz-Trazabilidad.html`.

### Bloqueo de cuenta tras 4 intentos

Tras 4 contraseñas incorrectas seguidas la cuenta se bloquea (en MySQL) y se abre con un código de
6 dígitos enviado por Gmail. Sin Gmail configurado, el código aparece en la consola del
servidor. Pasos para la contraseña de aplicación de Gmail en [docs/bloqueo-cuenta.md](docs/bloqueo-cuenta.md).

### DNI y ficha de cliente desde Mis avisos

El formulario incluye DNI, Consultar DNI, nombres, apellidos y dirección opcional,
además de correo y teléfono. Al guardar, una transacción actualiza la ficha en
`clientes`, su vinculación en `cliente_cuentas` y las preferencias de avisos.
El administrador ve los datos y el usuario vinculado en Clientes (Actualizar lista).
Las siguientes ediciones del usuario actualizan la misma ficha.

No se vinculan fichas preexistentes basándose solo en el DNI: si ya existe otra ficha,
se rechaza el guardado completo para evitar apropiarse de datos ajenos. El administrador
debe revisar ese conflicto. La consulta de DNI es una ayuda de autocompletado y no
acredita que la persona sea propietaria del documento.

Las ediciones de contacto del administrador se sincronizan con las preferencias;
eliminar la ficha elimina la vinculación y las preferencias, sin borrar la cuenta.
El endpoint de consulta `/api/preferencias/dni` exige una sesión USER y limita las
consultas de esa cuenta a una cada 10 segundos. No se consultan DNIs automáticamente.
