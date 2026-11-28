# Bloqueo de cuenta y código de desbloqueo por Gmail

## Cómo funciona

1. Cada contraseña incorrecta se anota en MySQL (tabla `bloqueos_cuenta`). La pantalla avisa cuántos intentos quedan.
2. Al **cuarto** fallo seguido la cuenta queda **bloqueada**: ni siquiera la contraseña correcta deja entrar.
3. En ese momento se genera un **código de 6 dígitos** al azar (`SecureRandom`) y se envía al correo del dueño.
4. La pantalla de login cambia sola a «Cuenta bloqueada» y pide el código.
5. Código correcto: la cuenta se desbloquea y el usuario vuelve a escribir su contraseña.

Reglas de seguridad:

- El código **caduca a los 10 minutos** y admite **5 intentos**. Después hay que pulsar «Enviar otro código».
- Entre dos envíos hay que esperar **60 segundos**. Cada código nuevo anula el anterior.
- En la base solo se guarda el **hash SHA-256** del código, nunca el número.
- El bloqueo vive en MySQL: **reiniciar el servidor no desbloquea** a nadie.
- Un usuario que no existe se bloquea igual y recibe los mismos mensajes, así nadie puede averiguar qué cuentas existen.
- Los fallos sueltos se olvidan a los 15 minutos; un login correcto los borra.

Funciona en los tres accesos: `/login.html` (clientes), `/admin-login.html` (administrador) y `/vendedor-login.html` (vendedor).
Se entra con DNI (o con usuario en cuentas antiguas sin DNI): ambos suman en el mismo contador. Un DNI que no existe se bloquea igual (clave `dni:12345678`), sin revelar si hay una cuenta. El desbloqueo recibe `cuenta` = el DNI.
El código de 6 dígitos sigue admitiendo 5 intentos: es otra regla, distinta de las 4 contraseñas.

## ¿A qué correo llega?

| Cuenta | Correo |
|---|---|
| Cliente (USER) | El que puso al **crear su cuenta** (`usuarios.correo`). Si lo cambia en «Mis avisos», se actualiza. Las cuentas antiguas sin correo usan el de «Mis avisos» o el de su ficha. |
| Administrador y vendedor | `admin.correo` de `config/correo.properties`; si está vacío, el mismo Gmail que envía |

Si una cuenta antigua no tiene ningún correo, o Gmail aún no está configurado, o Gmail falla, el código se escribe en la **consola del servidor** (la ventana Run de IntelliJ):

```
[Desbloqueo] Código para la cuenta 'gamer': 482913 (vale 10 min)
```

Así la demostración funciona sin internet, y el administrador puede dictarle el código a un cliente sin correo.

## Activar el envío real por Gmail (5 minutos)

Gmail no acepta tu contraseña normal desde un programa: hay que crear una **contraseña de aplicación**.

1. Entra en https://myaccount.google.com/security con la cuenta de Gmail que enviará los códigos (mejor una cuenta solo para la tienda).
2. Activa la **Verificación en 2 pasos** si aún no lo está. Sin ella Google no muestra la opción siguiente.
3. Abre https://myaccount.google.com/apppasswords.
4. Escribe un nombre, por ejemplo `GameLab`, y pulsa **Crear**.
5. Google muestra 16 letras en 4 grupos (`abcd efgh ijkl mnop`). Cópialas; no se vuelven a mostrar.
6. Abre `config/correo.properties` y completa:

   ```properties
   gmail.usuario=tu.cuenta@gmail.com
   gmail.clave_app=abcd efgh ijkl mnop
   admin.correo=correo.del.admin@gmail.com
   ```

   Los espacios de la clave dan igual. **No** pongas esta clave en el código ni la compartas.
7. No hace falta reiniciar: el archivo se lee en cada envío.
8. Prueba: con un cliente que tenga correo en «Mis avisos», escribe 4 contraseñas malas. En la consola debe salir `[Desbloqueo] Código enviado por Gmail a t*****@gmail.com`.

Si sale `Gmail respondió 535`, la contraseña de aplicación o el correo están mal escritos. El código igualmente aparece en la consola. Revisa también la carpeta de spam.

`config/correo.properties` tiene permisos 600 y está en `.gitignore`, igual que los demás archivos de `config/`.

## Archivos

| Archivo | Papel |
|---|---|
| `patrones/creacional/singleton/ControlDeIntentos.java` | Singleton: cuenta fallos, bloquea, crea y comprueba el código (MySQL) |
| `patrones/comportamiento/strategy/EnvioDeCodigo.java` | Strategy: contrato «entrega este código» |
| `patrones/comportamiento/strategy/EnvioPorGmail.java` | Estrategia real, SMTP seguro con smtp.gmail.com:465 sin librerías extra |
| `patrones/comportamiento/strategy/EnvioPorConsola.java` | Estrategia de respaldo |
| `notificaciones/CodigosDesbloqueo.java` | Elige la estrategia, busca el correo y envía en segundo plano |
| `server/AuthHandler.java` | `POST /api/login/codigo` y `POST /api/login/desbloquear` |
| `static/login.html`, `admin-login.html`, `js/login.js`, `css/login.css` | Pantalla «Cuenta bloqueada» |
| `db/schema.sql` | Tabla `bloqueos_cuenta` (se crea sola al arrancar) |

## Desbloquear a mano (emergencia)

Si hace falta abrir una cuenta sin código, en MySQL:

```sql
DELETE FROM bloqueos_cuenta WHERE usuario = 'nombre_de_usuario';
```
