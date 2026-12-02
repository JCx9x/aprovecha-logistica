# Chat y avisos (E10-1, E10-2)

## Chat entre cargador y transportista

Cada coincidencia tiene una conversación (`conversations`, una por `match_id`) entre la empresa
del viaje y la de la mercancía. Se crea al abrirla por primera vez. Para cualquier otra empresa
la coincidencia no existe (`404`).

- **Envío**: siempre por REST (`POST …/matches/{matchId}/messages`), que valida y guarda. Cada
  mensaje lleva la empresa desde la que se escribe (`messages.sender_org_id`, la del `orgId` de
  la ruta): un usuario puede pertenecer a las dos partes.
- **Tiempo real**: STOMP sobre WebSocket en `/ws` con el broker simple de Spring. El cliente se
  suscribe a `/topic/matches/{matchId}` y recibe cada mensaje guardado (`ChatBroadcaster`, tras
  confirmarse la transacción). No se admite `SEND` por STOMP.
- **Autenticación del WebSocket**: el navegador no puede poner cabeceras en el handshake, así
  que `/ws` es público en HTTP y el JWT va en la cabecera `Authorization` del frame `CONNECT`
  (`chat.ChatWebSocketConfig`). Al suscribirse se comprueba que el usuario es miembro de una de
  las dos partes. Con el perfil `local` no se pide token.
- **Sin WebSocket**: la web consulta `GET …/messages?after={id}` cada 15 s mientras no hay
  conexión y al reconectar recupera lo perdido.
- **Leído**: `POST …/messages/read` marca como leídos los mensajes de la otra parte
  (`messages.read_at`).
- **Teléfono**: `GET …/conversation` devuelve `contacts` (nombre, rol y teléfono de la otra parte)
  solo cuando la coincidencia tiene una reserva activa (no cancelada ni cerrada). Cada persona fija su teléfono con
  `PUT /api/me/phone`. Del transportista se muestran sus gestores con teléfono y el conductor
  asignado al viaje.
- **Varias instancias**: el broker simple vive en memoria. Con más de una instancia del backend
  hay que pasar a un broker compartido (relay STOMP a Amazon MQ/RabbitMQ) o fijar sesión.

## Avisos

Un aviso se guarda en `notifications` (bandeja de cada persona) y se manda por email y push según
sus preferencias (`notification_settings`; sin fila, todo activado).

| Evento | Quién lo recibe | Tipo (`kind`) | Email |
| --- | --- | --- | --- |
| Oferta o contraoferta | La otra parte de la coincidencia | `offer_received` | Sí |
| Oferta aceptada (reserva confirmada) | Quien hizo la oferta | `offer_accepted` | Sí |
| Oferta rechazada | Quien hizo la oferta | `offer_rejected` | Sí |
| Pago recibido en Stripe | Transportista | `booking_paid` | Sí |
| Recogida registrada | Cargador | `booking_picked_up` | Sí |
| Entrega registrada | Cargador | `booking_delivered` | Sí |
| Transferencia al transportista | Transportista | `payment_released` | Sí |
| Reserva cancelada | La otra parte | `booking_cancelled` | Sí |
| Incidencia abierta | La otra parte | `incident_opened` | Sí |
| Incidencia resuelta por el operador | Las dos partes | `incident_resolved` | Sí |
| Coincidencia manual del operador (E5-2) | Las dos partes | `match_proposed` | Sí |
| Mensaje del chat | La otra parte | `chat_message` | No (solo bandeja y push) |
| Viaje asignado (al publicarlo o con `PUT …/driver`) | El conductor asignado, salvo si se asigna a sí mismo | `trip_assigned` | Sí |

- **Destinatarios**: los miembros de la empresa salvo los conductores (los avisos son de
  gestión). La excepción es `trip_assigned`, que va solo al conductor (`Notifier.notifyUser`). Nunca se avisa a la empresa que hizo el cambio (salvo lo que decide el operador).
- **Cómo se generan**: los módulos publican eventos (`OfferEvent`, `ManualMatchCreated`,
  `BookingStatusChanged`, `IncidentOpened`, `IncidentResolved`, `PaymentReleased`,
  `ChatMessagePosted`, `TripDriverAssigned`) y `notifications.NotificationEventListener` los
  escucha tras confirmarse la transacción. `Notifier` guarda los avisos en una transacción nueva
  y `NotificationDispatcher` los envía en segundo plano (`@Async`). Si un envío falla se registra
  en el log y no se reintenta: el aviso sigue en la bandeja (`email_sent_at`/`push_sent_at`
  quedan vacíos).
- **Enlaces**: cada aviso lleva una ruta de la web (`/operaciones/{bookingId}` o
  `/coincidencias/{matchId}?viaje=…|?envio=…`). El email la completa con
  `juncan.notifications.web-base-url` (`APP_WEB_URL`).

### Proveedores (sin depender de AWS)

Los envíos pasan por dos interfaces, `EmailSender` y `PushSender`, que eligen implementación por
configuración (`NotificationConfig`):

| Canal | Sin configurar | Local | Producción |
| --- | --- | --- | --- |
| Email | Solo log (`LogEmailSender`) | SMTP a Mailpit (`docker compose`, web en http://localhost:8025) | Amazon SES por su interfaz SMTP: mismas variables, sin cambiar código |
| Push | Solo log (`LogPushSender`) | FCM con un proyecto de Firebase de pruebas | FCM (o una implementación de `PushSender` con Amazon SNS) |

Variables:

| Variable | Uso |
| --- | --- |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT` | Servidor SMTP. Sin `SPRING_MAIL_HOST`, el email solo va al log |
| `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`, `SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE=true` | Credenciales SMTP (SES) |
| `MAIL_FROM` | Remitente (`JunCan <avisos@juncan.local>` por defecto) |
| `APP_WEB_URL` | Web a la que llevan los enlaces |
| `FCM_CREDENTIALS_FILE` | Ruta al JSON de la cuenta de servicio de Firebase. Vacía: push solo al log |

Ningún fichero de credenciales se versiona (regla 7 de `AGENTS.md`).

### Push con FCM

`FcmPushSender` usa la API HTTP v1 de FCM sin el SDK de Firebase: firma un JWT con la clave de la
cuenta de servicio (Nimbus, que ya trae Spring Security), lo cambia por un token de acceso de
Google (se reutiliza una hora) y llama a `messages:send` con `notification` (título y texto) y
`data` (`kind`, `link`, `notificationId`). Si FCM responde que el token ya no existe
(`404`/`UNREGISTERED`), se borra el dispositivo.

Para probarlo:

1. En Firebase, crea un proyecto (plan gratuito) con la app Android `es.juncan.conductor` y
   descarga `google-services.json` a `mobile/android/app/` (ver [movil.md](movil.md)).
2. En *Configuración del proyecto → Cuentas de servicio*, genera una clave privada y guarda el
   JSON fuera del repositorio. Arranca el backend con `FCM_CREDENTIALS_FILE=/ruta/al/json`.
3. Compila la app con `VITE_PUSH_ENABLED=true`. Al abrir «Mi viaje», la app pide permiso y
   registra el token con `POST /api/me/push-devices`.

**iOS**: el backend manda siempre por FCM, así que la app tiene que registrar el token de
Firebase. `@capacitor/push-notifications` devuelve en iOS el token de APNs: hace falta añadir
Firebase Messaging al proyecto de Xcode (o un plugin que dé el token de FCM) antes de activar push
en iOS. Queda pendiente con la cuenta de Apple Developer.

## En la web y en la app

- **Web**: el chat aparece en la pantalla de la coincidencia y en la de la operación
  (`components/ChatPanel.vue`). La campana de la cabecera (`components/NotificationBell.vue`)
  cuenta los avisos sin leer (consulta cada minuto), los lista, lleva a su pantalla y permite
  desactivar el email o el push.
- **App del conductor**: registra el token push al abrir «Mi viaje» (`src/native/push.ts`). Los
  conductores no reciben avisos de gestión, solo el de viaje asignado; los propietarios que usan
  la app (p. ej. autónomos) reciben todos.

## Pendiente

- Avisos de coincidencias automáticas nuevas (E7-3).
- Al tocar el aviso de viaje asignado, abrir «Mi viaje» en la app (hoy el enlace es el de la web).
- Panel de administración para activar o desactivar tipos de aviso por empresa.
- Al cerrar sesión en la app, dar de baja el token (`POST /api/me/push-devices/unregister`).
- Adjuntos en el chat (`messages.attachment_path`) y web push en el navegador.
