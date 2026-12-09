# Manual del panel de SIE Jurídicos (para el asistente de ayuda)

El panel está en siejuridicos.com/admin. Hay dos tipos de usuario: **Administrador General** (gerencia, ve y hace todo) y **Abogado** (ve y trabaja lo que le corresponde; algunas pantallas son solo de gerencia y no le aparecen). El menú está a la izquierda, agrupado por temas: General, Clientes y captación, Casos y seguimiento judicial, Trabajo interno, Contenido del sitio y Administración. Se puede contraer con el botón del borde o con Ctrl+B.

Arriba del menú están dos botones: la **campanita** (notificaciones) y el **salvavidas** (este asistente de ayuda).

## Campanita de notificaciones
Muestra el número de pendientes. Adentro hay: las **tareas pendientes** del usuario (con un botón para marcarlas como completadas), las **solicitudes nuevas** de clientes y el **reporte general**: los casos que tuvieron movimientos nuevos en el último día. Cada abogado ve lo suyo.

## Resumen (pantalla de inicio)
Panorama de la actividad reciente y las solicitudes más recientes (con enlace «Ver todas»). Aquí está el **buscador global**: se escribe un nombre o un radicado y encuentra casos, clientes y documentos de todo el sistema. Gerencia también ve los **Interruptores de envío**, que permiten apagar o encender al instante cualquier tipo de envío automático (correos, WhatsApp, reportes) sin esperar a nadie.

## Estadísticas (solo gerencia)
Vistazo de la actividad de la firma: visitas al sitio mes a mes, solicitudes recibidas, citas agendadas y por venir, casos activos y cantidad de administradores y abogados.

## CRM / Clientes
Ficha de todos los clientes y prospectos.
- **Nuevo Cliente**: nombre completo o razón social, cédula o NIT, ciudad, correo, celular y notas internas. Puede ser **Persona Natural** o **Empresa**. Para que un cliente reciba una orden de firma electrónica debe tener cédula o NIT. A las empresas se les envía solo por correo.
- Filtros: tipo (personas naturales, empresas), estado (activos, prospectos, finalizados, inactivos o archivados) y cobros (cualquier cobro, deben pago, al día). El buscador funciona por nombre, documento, correo o teléfono.
- Arriba hay un bloque de **Métricas y Rendimiento**: total de clientes, prospectos en proceso de cierre, casos legales activos, valor estimado en juego y el estado mensual de cobros.
- Al abrir un cliente se ve su **ficha integral**: datos, notas internas, próximas citas (con botón para unirse a la reunión), tareas, sus casos con el estado del proceso en vivo, y botones para **Editar** y **Enviar correo**. El estado del cliente puede ser Activo, Prospecto, Finalizado o Inactivo.

## Solicitudes
Llegan por el formulario del sitio web y por el chatbot público. Se filtran por estado y se buscan por nombre. En cada una hay botones para escribir por **WhatsApp**, **Llamar**, mandar **Correo** o **Responder** (se abre una ventana con asunto y mensaje; el correo sale con el saludo y la firma de la firma ya incluidos). También se cambia su estado, se agenda una cita o se elimina. Hay un acceso directo a **Ver calendario**.

## Calendario
Vista mensual de las citas y reuniones (flechas para cambiar de mes). Al tocar un día se ven sus reuniones.
- **Agendar reunión**: se elige para quién es (una solicitud, un caso o un cliente que todavía no está en el sistema, con nombre, correo y WhatsApp opcional), si es **Virtual** (con link de Google Meet, Zoom o Microsoft Teams) o **Presencial** (con el lugar), fecha y hora, y los responsables. Se envía la confirmación por correo y, si el celular es colombiano de 10 dígitos válido, también por WhatsApp.
- Cada reunión se puede **Reprogramar** y tiene un botón para abrir el link.
- El calendario también muestra audiencias y términos judiciales detectados, con enlace al PDF de la providencia y a la notificación en la Rama Judicial.

## Casos
Lista de todos los expedientes. Se busca por cliente, correo, teléfono, radicado o número de caso; se filtra por origen y por estado del seguimiento (por ejemplo, «Sin revisar» o «Con boletín disponible»); y se ve en tarjetas o en tabla. Datos de cada caso: radicado, cliente, demandante, demandado, despacho, departamento, tipo de proceso, fuente, abogado y última actualización.
Botones de la parte de arriba:
- **Traer casos del Google Sheets de la firma**: carga los casos nuevos o editados de la hoja de la firma.
- **Nuevo caso manual**: solo para un caso puntual que todavía no está en la hoja.
- **Búsqueda Legal-Tech**: busca procesos por nombre, cédula o NIT en la Rama Judicial (ordinaria, contencioso administrativa, tutelas y superintendencias) cuando el cliente no sabe su radicado. En los resultados se puede **Crear caso**, **Usar radicado**, **Copiar** el radicado o **Ver en mis casos**.
- **Legal-Pro**: informe profundo de un caso: todas las actuaciones, notificaciones clave, términos procesales, boletines y los correos oficiales del juzgado. Tiene una cuota mensual de consultas; si se agota, avisa. El informe queda guardado 7 días.
- **Enviar radicado a clientes**: manda por correo y WhatsApp el radicado a quienes todavía no lo han recibido. Le llega algo real al cliente.
- **Enviar reporte quincenal ahora**: adelanta el reporte que normalmente sale solo cada quince días. Le llega algo real al cliente.
- **Comunicación masiva a clientes** (solo gerencia).
En cada caso:
- **Seguimiento**: abre la línea de tiempo judicial del caso (ver abajo).
- **Editar** (lápiz): nombre del cliente, correo, teléfono, radicado, abogado asignado y notas internas (el cliente nunca las ve). Gerencia además puede mover el caso a la **Bóveda Privada y Cifrada**, que lo oculta de los demás abogados.
- **Finalizar caso**: lo mueve a Casos Finalizados, deja de vigilarse y le avisa al cliente.
- También están los **Documentos con firma electrónica** del caso, para ver o emitir uno, y las **Tareas del caso**.
- Al entrar, a veces aparece una ventana de **casos pendientes de revisar** cuando la hoja de la firma trajo cambios; con «Ver y editar» se revisa, y con «Aceptar» o «Marcar todos como revisados» se confirma. Si la hoja corrigió un dato que ya estaba, avisa para verificar que el cambio sea correcto.

## Casos privados (solo gerencia)
Expedientes reservados, guardados con cifrado y que los demás abogados no ven. Se crean con **Nuevo caso privado**: nombre del cliente, radicado de 23 dígitos, correo, teléfono, motivo de confidencialidad y notas internas cifradas. Cada uno tiene su ficha, seguimiento, tareas privadas y documentos confidenciales. Con **Desclasificar** vuelve a Casos generales.

## Casos finalizados
Expedientes cerrados. Cada uno conserva su **último seguimiento guardado**, que se puede consultar.

## Seguimiento judicial de un caso
Al abrir **Seguimiento** se ve el proceso identificado en la Rama Judicial, la línea de tiempo de actuaciones y los boletines. El sistema revisa todos los días y avisa al equipo cuando hay algo nuevo. Si dice «Todavía no se ha revisado», se pulsa **Volver a verificar**.
- Las actuaciones importantes llevan etiquetas: De fondo, Con documento, Posible liquidación de costas, Posible acreedor subrogatorio, Posible medida cautelar, Audiencia programada, Terminación de proceso y Posible inasistencia a audiencia.
- Desde ahí se descargan boletines y providencias, se copia el link directo del caso y hay accesos para buscar el proceso en SIUGJ o el micrositio del despacho.
- **Comparar y profundizar con Legal-Pro**: trae un informe más completo y lo compara con el seguimiento normal.
- El radicado de la Rama Judicial tiene 23 dígitos. Si un caso no tiene radicado o el radicado tiene otro formato (por ejemplo de comisarías, policía u otra jurisdicción), no se puede vigilar y se corrige editando el caso.
- A veces la Rama Judicial no responde; el sistema lo dice y vuelve a intentarlo después. No significa que no haya novedades.

## Procesos nuevos
Cada madrugada (5:15 a. m.) el sistema busca procesos nuevos a nombre de los clientes y los deja aquí para revisión; no crea casos solo. Quien revisa decide: si es del cliente, confirma y copia el radicado; si es de otra persona con el mismo nombre, pulsa **NO (ES OTRA PERSONA)** y se descarta. También hay una búsqueda puntual por cédula o nombre.

## Documentos Judiciales
Todos los autos, sentencias y boletines oficiales descargados de los casos. El ciclo automático corre una vez al día. Se busca por cliente, radicado o nombre de documento, se pueden expandir o contraer todos, y cada uno tiene botón **Descargar** y la actuación con la que coincide.

## Documentos para firma (firma electrónica)
1. **Solo gerencia** crea la orden con **Nuevo documento**: nombre, caso relacionado (opcional), archivo PDF (con vista previa), quién firma por SIE (opcional: se tocan los nombres de los gerentes y abogados que deban firmar, puede ser uno, varios o ninguno; quien emite no está obligado a firmar) y las partes. Debe firmar al menos una persona en total. Cada parte se elige de los contactos del CRM (o se crea uno nuevo) con su canal: WhatsApp o correo.
2. La firma es secuencial: primero firma el equipo de la firma que se haya elegido (si lo hay), automáticamente con la imagen de «Mi firma», y luego cada parte en su turno. A cada parte le llega un enlace único.
3. La parte abre el enlace y paso a paso: confirma su identidad con un código, acepta, comparte su ubicación, sube una foto de su documento de identidad, se toma una foto de verificación y firma dibujando. Si rechaza la ubicación puede reintentar.
4. Al firmar todos, el documento queda sellado con firma digital y sello de tiempo, y se envía el documento firmado a todas las partes.
5. En el detalle de cada orden se ve el estado, cuántas firmas faltan y de quién, la firma de cada firmante y qué evidencia falta, la línea de tiempo de todo lo ocurrido y botones para descargar el documento (o borrador) y el **Certificado de evidencia**.
6. Si una parte no firma, gerencia puede **Reenviar enlace de firma** a quien le toca (el enlace anterior deja de funcionar) o **Cancelar proceso** con un motivo. El sistema envía recordatorios solo y, pasados 10 días sin firmar, avisa a gerencia y el enlace vence; un proceso vencido se reactiva reenviando el enlace.
7. Un documento cancelado o anulado se puede eliminar; uno completado nunca, porque es evidencia legal.
8. **Archivar** (solo gerencia): cualquier documento se puede archivar, en cualquier estado, con el ícono de archivo de la fila o el botón **Archivar** del detalle. Antes de hacerlo, el sistema muestra un aviso que explica qué pasará. Si el documento está **en proceso de firma**, el proceso se interrumpe: los enlaces enviados dejan de funcionar, no se envían recordatorios y el plazo de vencimiento no corre; no se anula. Si ya está **firmado**, sigue siendo válido pero mientras esté archivado no se puede descargar ni abrir, ni en el panel ni con los enlaces de las partes. Los anulados o cancelados simplemente salen del listado principal. Los archivados se consultan con **Ver archivados**, donde se pueden **desarchivar**: un documento firmado vuelve a estar disponible, y uno que estaba en proceso continúa, con un enlace nuevo para quien le tocaba firmar. Archivar y desarchivar quedan en la línea de tiempo.
9. **Solicitudes de cambio**: para cambios delicados en un documento (invalidarlo, anular la firma de una parte, revertir un estado alterado, corregir un dato o re-emitirlo) hay que registrar la solicitud con su justificación y la deben confirmar un Administrador General y un Abogado distintos antes de poder ejecutarse.
10. Cualquier persona puede comprobar que un documento firmado es auténtico en siejuridicos.com/verificar-documento, con su código de verificación o subiendo el PDF.
11. Si el equipo firmante no tiene su firma guardada en «Mi firma», el documento queda esperando hasta que la guarde.

## Mi perfil
- **Cambiar contraseña**: contraseña actual, nueva y confirmación.
- **Mi firma**: se dibuja con el mouse, el dedo o el lápiz y se pulsa «Guardar firma dibujada», o se sube una imagen PNG o JPG de hasta 10 MB («O sube una imagen»). Si ya hay una guardada se ve arriba, y con el control de **Tamaño** (50 % a 125 %) y **Guardar tamaño** se agranda o reduce sin volver a subirla; «Deshacer» devuelve el valor guardado. Los documentos ya firmados conservan la firma tal como se estampó.

## Tareas
Pendientes del equipo. Se crean con título, descripción opcional, responsable y fecha; se editan, se eliminan o se marcan como completadas. Gerencia ve las de todos y puede filtrar por responsable; cada abogado ve las suyas en la campanita. Cada caso también tiene su propia lista de tareas (pendientes y completadas).

## Cobros Pendientes (solo gerencia)
Clientes con honorarios por cobrar este mes. **Enviar recordatorios** manda por WhatsApp el recordatorio de cobro (le llega algo real a los clientes); el cliente responde Sí o No y queda registrado como «Pago confirmado» o «Dijo que no pagaba»; sin respuesta aparece «Sin respuesta aún». Manualmente se usan **Confirmar pago**, **Marcar no pagó** y **Restablecer**. Los clientes sin costo aparecen como «No aplica». Existe un botón de recordatorio de prueba que va solo al número de pruebas de la firma. Si aparece un aviso rojo diciendo que no se han recibido respuestas automáticas de WhatsApp, es un tema técnico: derivar a soporte.

## PQRS (solo gerencia)
Peticiones, quejas, reclamos y sugerencias del sitio público. Se filtran por categoría; cada una se puede **Marcar en trámite**, **Responder** (el remitente recibe la respuesta por correo) y **Cerrar**.

## Blog y Noticias (solo gerencia)
Artículos y noticias del sitio público, publicados o en borrador. **Nuevo artículo**: título, categoría, tiempo de lectura, resumen, imagen de portada (se sube o se pega el link), video de YouTube opcional y el contenido con editor de texto. Cada uno tiene **Ver en el sitio**, **Editar**, **Eliminar** y botones para **compartir** en redes (WhatsApp o copiar el texto para Instagram). Al publicar un artículo o noticia sale el boletín automático a los suscriptores.

## Preguntas frecuentes (solo gerencia)
El chatbot del sitio recibe preguntas; las que se repiten mucho aparecen aquí como candidatas. Se escribe o ajusta la respuesta final y se pulsa **Aprobar y publicar**, o **Descartar**.

## Testimonios (solo gerencia)
Los testimonios que envían los clientes desde el sitio se revisan aquí: **Aprobar** (se publica) o **Rechazar**.

## Marketing (solo gerencia)
Lista de correos que aceptaron recibir novedades desde el formulario de contacto, y los boletines automáticos enviados.

## Usuarios (solo gerencia)
Cuentas internas. **Nuevo abogado**: nombre completo, correo y contraseña temporal (mínimo 8 caracteres); el rol queda como Abogado. Desde la lista se activan o desactivan cuentas.

## Registro del sistema (solo gerencia)
Bitácora de todo lo que el sistema hace solo. Tiene dos pestañas: **Procesos del sistema** (sincronizaciones, recordatorios, seguridad, con o sin errores) y **Correos y WhatsApp enviados** (cada mensaje con su destinatario y si se entregó o no). Sirve para comprobar si a un cliente le llegó algo.

## Respuestas rápidas a problemas comunes
- «No veo una opción del menú»: probablemente es solo de gerencia.
- «El cliente no recibió el enlace de firma»: revisar que su teléfono o correo estén bien en el CRM; en el detalle de la orden, gerencia pulsa Reenviar enlace de firma. Se puede comprobar el envío en Registro del sistema.
- «Mi firma sale muy pequeña o muy grande»: Mi perfil → Mi firma → control de Tamaño → Guardar tamaño.
- «Un caso no se está vigilando»: casi siempre no tiene radicado o el radicado no tiene 23 dígitos; se corrige en Editar caso.
- «No encuentro el radicado de un cliente»: usar Búsqueda Legal-Tech con su cédula, NIT o nombre.
- «No me llegan notificaciones»: revisar la campanita; los avisos por correo y WhatsApp dependen de que el correo y celular del usuario estén bien en su cuenta.
- «Quiero apagar un envío automático»: gerencia usa los Interruptores de envío en Resumen.
- «Olvidé mi contraseña» o problemas de acceso: derivar a soporte. Ya dentro del panel, se cambia en Mi perfil.
