# Avisos de clientes

Al iniciar sesión con una cuenta USER aparece un diálogo con DNI, consulta de nombres,
apellidos, dirección opcional, correo, teléfono,
canal SMS/WhatsApp e intereses. No se premarca ningún consentimiento. «Ahora no»
permite seguir al catálogo. «Mis avisos» permite modificar el contacto o desactivar
ambos canales. El diálogo solo se abre solo mientras el cliente no haya guardado nada (ni preferencias ni ficha); después se usa el botón «Mis avisos». Al pulsar «Guardar mis datos» se guarda y se cierra. El correo con que se registró la cuenta aparece ya escrito.

Los datos se guardan en `preferencias_clientes`, vinculados al usuario autenticado.
El servidor ignora cualquier identificador de usuario enviado desde el formulario.
La sección Empresa y su API son exclusivas del administrador.

## Configuración de los proveedores

Archivo privado: `config/notificaciones.properties` (fuera de Git, permisos 600).
La aplicación lee sus cambios automáticamente. Mientras `envio.activo=false` no
se realiza ningún envío externo. No uses el token de RENIEC para estos servicios.

### Correo: Resend

1. Crea una cuenta en https://resend.com y configura un dominio/remitente autorizado.
2. Genera una API key de envío y guárdala en `resend.token`.
3. Escribe el remitente autorizado en `correo.remitente`.
4. Escribe la URL accesible de la tienda en `sitio.url`. Un localhost de tu equipo
   no puede abrirse desde los dispositivos de tus clientes.

Referencia: https://resend.com/docs/api-reference/emails/send-email

### SMS y WhatsApp: Twilio

1. Crea una cuenta en https://www.twilio.com y habilita el servicio que utilizarás.
2. Guarda Account SID y Auth Token en `twilio.sid` y `twilio.token`.
3. Para SMS, configura un número/remitente habilitado en `sms.remitente`.
4. Para WhatsApp, configura el remitente aprobado con el formato
   `whatsapp:+numeroInternacional` en `whatsapp.remitente`.
5. Configura el Content SID de una plantilla aprobada en `whatsapp.plantilla`.
   La plantilla debe usar una variable `{{1}}` para el título del aviso; incluye
   instrucciones para cancelar los avisos desde Mis avisos de la tienda.

El teléfono del formulario es peruano (9 dígitos); el servidor añade +51.
Los límites de prueba, los destinatarios habilitados, la aprobación de plantillas
para WhatsApp y las tarifas dependen de las cuentas del proveedor.

Referencia: https://www.twilio.com/docs/messaging/api/message-resource

## Activación y comprobación

Después de configurar los proveedores, revisar las preferencias consentidas y la
bandeja pendiente, cambia `envio.activo=true`. Se procesan los avisos pendientes,
incluso los creados antes de activar el envío. Usa un destinatario de prueba propio
para comprobar primero cada canal. Esta implementación no verifica la propiedad
de correos y teléfonos; antes de exponerla públicamente debe añadirse verificación
de contacto y una baja desde el propio mensaje.

## Disparadores y estados

- Una nueva laptop genera avisos de tipo `novedades` mediante Observer.
- Una reducción de precio al editar por la API genera avisos de tipo `ofertas`.
- Solo se encolan los canales autorizados al generar el evento. Se vuelven a
  comprobar las preferencias actuales antes del envío.
- `notificaciones_salida` conserva la bandeja en MySQL. No se borra al reiniciar.
- Un registro se reclama atómicamente para evitar dos procesos enviando el mismo aviso.
- Los errores no se reintentan automáticamente: una interrupción podría haber ocurrido
  después de que el proveedor aceptara el mensaje. Revisar con el proveedor antes
  de volver a poner un registro en PENDIENTE. Los registros PROCESANDO que quedan
  tras un cierre inesperado requieren la misma revisión.
- ACEPTADO_PROVEEDOR significa aceptación HTTP, no entrega confirmada al destinatario.
  La confirmación de entrega requiere integrar los webhooks de cada proveedor.
- El administrador ve configuración y contadores en Clientes → Estado de notificaciones.
- La aplicación no muestra ni registra los tokens ni las respuestas privadas del proveedor.

## Validación realizada

Compilación Java 17, comprobación de sintaxis JavaScript y pruebas de reglas de
preferencias. Prueba real local con MySQL de guardado, lectura, aislamiento entre
dos cuentas, exclusión del administrador del formulario, bloqueo de Empresa a USER,
desactivación y encolado por dos canales. Datos temporales retirados después de la
prueba. Verificación en navegador del diálogo al entrar, cierre y reapertura con
Mis avisos. Los envíos externos no están probados: faltan las cuentas configuradas.
