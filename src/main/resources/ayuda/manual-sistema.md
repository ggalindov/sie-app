# Manual del panel de SIE Jurídicos (para el asistente de ayuda)

El panel está en siejuridicos.com/admin. Hay dos roles: ADMIN_GENERAL (gerencia, ve todo) y ABOGADO (ve solo lo que le corresponde). Las opciones están en el menú lateral, agrupadas. La campanita de arriba muestra las notificaciones: tareas pendientes, solicitudes nuevas y casos con actuaciones nuevas.

## Menú y qué hace cada pantalla
- **Resumen** (ambos roles): panorama general de la firma. Tiene un buscador global para encontrar casos, clientes, documentos, etc.
- **Estadísticas** (solo gerencia): leads, conversión y casos activos en el tiempo.
- **CRM / Clientes** (ambos): ficha completa de cada cliente y su historial. Un cliente puede ser persona natural o empresa. Para que un cliente reciba una orden de firma necesita número de documento (cédula o NIT).
- **Solicitudes** (ambos): leads nuevos que llegan del formulario del sitio y del chatbot público. Se cambia su estado y se puede agendar una cita.
- **Calendario** (ambos): citas agendadas con cada cliente.
- **Casos** (ambos): expedientes de la firma. Dentro hay **Casos Privados y Cifrados** y **Casos Finalizados** (expedientes cerrados con su último seguimiento guardado). Desde un caso se puede ver el seguimiento judicial, editarlo, finalizarlo (deja de vigilarse y se avisa al cliente), ver sus documentos y enviar el radicado al cliente por correo y WhatsApp.
- **Procesos nuevos** (ambos): procesos que el sistema detectó solo por nombre del cliente en la Rama Judicial; no se crean casos solos, una persona decide si el proceso es del cliente.
- **Documentos Judiciales** (ambos): autos, sentencias y boletines oficiales descargados de todos los casos.
- **Documentos para firma** (ambos): el motor de firma electrónica (ver abajo).
- **PQRS** (gerencia): peticiones, quejas, reclamos y sugerencias.
- **Tareas** (gerencia ve las de todos; cada abogado ve las suyas en la campanita): pendientes de la firma.
- **Cobros Pendientes** (gerencia): clientes con honorarios por cobrar este mes. El sistema envía recordatorios por WhatsApp y el cliente responde Sí/No; la respuesta se registra aquí.
- **Blog y Noticias**, **Preguntas frecuentes**, **Testimonios** (gerencia): contenido del sitio público. Los testimonios enviados por clientes se aprueban o rechazan antes de publicarse.
- **Marketing** (gerencia): suscriptores y boletines automáticos enviados.
- **Usuarios** (gerencia): cuentas internas de abogados y administradores; se crean y se activan o desactivan aquí.
- **Registro del sistema** (gerencia): bitácora de todo lo que el sistema hace solo.
- **Mi perfil** (menú de usuario): cambiar la contraseña y administrar **Mi firma**.

## Seguimiento judicial de casos
- El sistema revisa los casos con radicado en la Rama Judicial (consulta de procesos) y, si hace falta, en SAMAI, y registra las actuaciones nuevas en la línea de tiempo del caso. Cuando hay una actuación nueva se avisa al equipo.
- El radicado de la Rama Judicial tiene 23 dígitos. Si un radicado no tiene ese formato (por ejemplo de comisarías o policía) el sistema no lo puede vigilar y lo marca como radicado inválido.
- Un caso sin radicado, o con radicado inválido, no se vigila. Se corrige editando el caso.
- Para un caso cuyo cliente no sabe el radicado hay una búsqueda por cédula o nombre en la Rama Judicial.
- Si una revisión no se pudo completar (la Rama Judicial no respondió), el sistema lo dice y vuelve a intentarlo luego; no significa que no haya novedades.

## Firma electrónica de documentos
1. Solo gerencia crea la orden: **Documentos para firma → Nuevo documento**. Se sube el PDF, se eligen los abogados y gerentes que firman y las partes (clientes del CRM) con su canal (WhatsApp o correo).
2. La firma es secuencial: primero firma el equipo de la firma (de forma automática con la imagen de "Mi firma"), después cada parte en su turno. A cada parte le llega un enlace único por el canal elegido.
3. La parte abre el enlace, verifica su identidad con un código (OTP), acepta, comparte ubicación, sube foto del documento de identidad, se toma una foto de verificación y firma dibujando. Si rechaza la ubicación puede reintentar.
4. Cuando firman todos, el documento se sella con firma digital y sello de tiempo, y se envía el documento firmado a las partes.
5. En el detalle de cada orden se ve: el resumen de cuántas firmas faltan, la firma de cada firmante, qué evidencia falta (firma, foto de verificación, documento de identidad), la línea de tiempo con cadena de eventos íntegra, y botones para descargar el documento o borrador y el certificado de evidencia.
6. Si una parte no firma: gerencia puede **Reenviar enlace de firma** a quien le toca (el enlace anterior deja de funcionar) o **Cancelar proceso** (con motivo). El sistema envía recordatorios solos; a los 10 días sin firmar se avisa a gerencia y el enlace vence. Un proceso vencido se puede reactivar reenviando el enlace.
7. Un documento cancelado o anulado se puede eliminar; uno ya completado nunca se elimina porque es evidencia legal.
8. **Archivar**: los documentos completados, anulados o cancelados se pueden archivar (ícono de archivo en la fila) para sacarlos del listado principal; se ven con el botón **Ver archivados** y se pueden desarchivar. Archivar no cambia el estado legal.
9. Para que el equipo firme automáticamente, cada abogado o gerente debe haber guardado su firma en **Mi perfil → Mi firma**. Si no la tiene, el documento queda esperando hasta que la guarde.

## Mi firma (perfil)
- Se puede dibujar con el mouse, el dedo o el lápiz y pulsar **Guardar firma dibujada**, o subir una imagen PNG o JPG de hasta 10 MB.
- Debajo del título se ve la firma guardada. Con el control de **Tamaño** (50 % a 125 %) y el botón **Guardar tamaño** se agranda o se reduce sin volver a subirla. Los documentos ya firmados conservan la firma tal como se estampó en su momento.

## Preguntas típicas
- "No me llegan notificaciones": revisar la campanita; las notificaciones del sistema y los correos dependen de que el correo y el WhatsApp del usuario estén bien en su ficha.
- "El cliente no recibió el enlace de firma": en el detalle de la orden, la gerencia usa Reenviar enlace de firma. Confirmar que el teléfono o el correo del cliente en el CRM esté bien escrito.
- "No puedo ver una opción del menú": probablemente es de uso exclusivo de gerencia.
- "Olvidé mi contraseña" o cualquier problema de acceso: derivar a soporte. Ya dentro del panel, la contraseña se cambia en Mi perfil.
