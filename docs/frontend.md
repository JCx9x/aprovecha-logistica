# Frontend (Vue 3 + Vite + TypeScript)

## Estructura

```
frontend/src/
├── __tests__/    # fake-api.ts: API falsa con la forma de los DTO para los tests de pantallas
├── api/          # cliente HTTP y funciones por recurso (tipos TS que reflejan los DTO)
├── assets/       # main.css con la paleta y estilos base; brand/ con la marca y el sello de JunCan
├── components/   # componentes reutilizables (+ __tests__/ con Vitest); iconos en AppIcon.vue
├── composables/  # useTrip: viaje activo (o uno concreto) de la empresa con su vehículo
├── router/       # rutas (vistas cargadas de forma diferida salvo la de inicio)
├── stores/       # Pinia: session.ts guarda la empresa activa
├── utils/        # formateo, localidades (places.ts), lectura de viajes (trip.ts) y coincidencias
└── views/        # una vista por pantalla (+ __tests__/ que montan cada una)
```

## Convenciones

- `<script setup lang="ts">` y Composition API. Sin Options API.
- Las llamadas HTTP solo desde `src/api/`, con un cliente común que convierte los errores
  `application/problem+json` del backend en un error tipado con el mensaje del servidor.
- Los tipos de `src/api/*.ts` coinciden con los DTO del backend (camelCase). Los enums viajan
  con su valor de BD en minúsculas (`'carrier'`, `'curtainsider'`).
- Textos en español de España. Números y fechas con `toLocaleString('es-ES')`.
- En desarrollo, Vite reenvía `/api` y `/actuator` al backend (`http://localhost:8080`, o
  `API_PROXY_TARGET` en Docker Compose). En producción la base de la API se configura con
  `VITE_API_BASE_URL`.
- Todas las pantallas leen de la API.
  Cada vista espera a `useSessionStore().ensureLoaded()` y trabaja con la empresa activa.
- Tests de pantallas: montan `App` con `installFakeApi()` de `src/__tests__/fake-api.ts`. Si
  cambia un DTO, cambia el tipo de `src/api/` y el dato de la API falsa.
- Comandos: `npm run dev`, `npm run build`, `npx vitest run`, `npm run lint`, `npm run format`.

## Diseño

Paleta, estilo y pantallas en [producto/diseno-ui.md](producto/diseno-ui.md); maquetas de Stitch
y correspondencia pantalla → vista en [diseno/](diseno/README.md). La paleta se define como
variables CSS en `src/assets/main.css`, junto con las clases base (`.card`, `.panel`, `.btn`,
`.btn-primary`, `.btn-secondary`, `.badge`, `.segmented`, `.field`, `.table`…); usa siempre las
variables y clases, no valores hexadecimales sueltos. Importes con `formatEuros(céntimos)` de
`src/utils/format.ts`. Una sola `.btn-primary` (naranja) por pantalla: un test lo comprueba.

Debe funcionar en móvil: el conductor usa la web desde el teléfono hasta tener la app. Por
debajo de 768 px la navegación pasa a una barra inferior fija (maquetas de
[diseno/movil/](diseno/README.md#maquetas-móviles)). Los componentes que reutiliza la app del
conductor (`CapacityBar`, `TrailerGrid`, `AppIcon`, `BrandLogo`, `OfficialSeal`) solo usan imports relativos
(ver [movil.md](movil.md)).

## Código compartido con la app móvil

La app del conductor (`mobile/`, ver [movil.md](movil.md)) importa ficheros de `frontend/src`
con el alias `@web` (estilos, componentes, `api/`, `stores/session.ts`, `composables/useTrip.ts`,
`utils/` y la API falsa de los tests). En los ficheros que
use la app, importa con rutas relativas y no con `@/`, y comprueba que `mobile/` sigue
compilando si los cambias.

## Inicio de sesión

Con `VITE_AUTH_URL` y `VITE_AUTH_CLIENT_ID` definidas, la web exige sesión de Cognito o, en
desarrollo, de Keycloak (`VITE_AUTH_PROVIDER=keycloak`): `auth/oidc.ts` (login con PKCE, tokens
y renovación), `views/LoginView.vue` (`/entrar`),
`views/AuthCallbackView.vue` (`/auth/callback`) y el guardia del router. Las rutas con
`meta.public` no piden sesión ni muestran la navegación. Sin esas variables todo sigue abierto.
Detalle en [autenticacion.md](autenticacion.md#configurar-la-web).

## Empresa activa

La web lista las empresas del usuario (`GET /api/organizations`; con login, solo aquellas de
las que es miembro), usa la elegida en la cabecera o en «Empresas y vehículos» y la recuerda en
`localStorage` (`juncan.orgId`). Según su tipo, Inicio
muestra el lado transportista (coincidencias de sus viajes abiertos) o el cargador (camiones para
sus mercancías). Cuando exista `GET /api/me`, `stores/session.ts` es el único sitio que cambia.

## Cómo se traducen los formularios a la API

- **Lugares**: la API pide cada parada con su posición. Sin geocodificador (decisión abierta del
  proveedor de mapas), los campos de lugar ofrecen las localidades de `utils/places.ts` y aceptan
  coordenadas «lat, lon». La dirección que se guarda es el texto escrito.
- **Publicar viaje**: alta (`POST …/trips`) y `publish`; si se marca «En curso», también `start`.
  El conductor (opcional) sale de `GET …/members` (primero los de rol `driver`, ver
  `driverCandidates`) y viaja como `driverId`; en el detalle del viaje se cambia con
  `PUT …/trips/{id}/driver`.
  Los palés y kg ya cargados son una carga propia de origen a destino con el volumen
  proporcional a las posiciones del vehículo. La flexibilidad en horas va a `departureFlexMin`.
- **Publicar mercancía**: una línea de palés; alta, `publish` y búsqueda de coincidencias, y lleva
  a «Mis envíos». La flexibilidad en días amplía la ventana de recogida por los dos lados y el
  final de la de entrega. La trampilla y las observaciones van en `notes`.
- **Distancias por tramo**: en línea recta entre paradas («aprox.»), igual que la ruta provisional
  del backend, hasta tener el proveedor de rutas.
- **Coincidencia**: se abre como `/coincidencias/:id?viaje=…` (transportista) o `?envio=…`
  (cargador) y se busca en la lista de ese viaje o mercancía.
- **Precio recomendado** (`components/PriceEstimateCard.vue`, E8-1): en la pantalla Coincidencia,
  el importe recomendado con «Cómo se calcula» (las líneas de la API) y «Usar este precio»
  (secundario), que lo pone en el importe de la oferta. Sin oferta pendiente de la otra parte,
  es también el importe de partida y la base de los importes sugeridos.
- **Negociación** (`api/offers.ts`, E8-2): la pantalla Coincidencia lee el historial de ofertas y
  ofrece lo que permite la API según la oferta pendiente. Sin oferta pendiente, «Enviar oferta»
  (naranja); con una de la otra parte, «Aceptar» (naranja, pide una segunda pulsación para
  confirmar), «Contraofertar» y «Rechazar»; con una propia, solo «Retirar». El importe se escribe
  en euros y viaja en céntimos; la justificación va en `conditions`. Los errores `422` del
  backend (oferta caducada, coincidencia cerrada, ya no cabe en el viaje…) se muestran tal cual.
  Con la coincidencia aceptada, «Ver la operación» lleva a su reserva
  (`GET …/bookings?matchId=`).
- **Operación en curso** (`/operaciones/:id`, `:id` = reserva, `api/bookings.ts`): lee la reserva
  y su seguimiento. Los pasos salen del estado de la reserva (`picked_up`, `delivered`), con la
  hora de su evento; «Pagada» sale del pago (`api/payments.ts`, E9-2), que puede llegar después
  de la recogida. La tarjeta del precio (`components/PaymentCard.vue`) da al cargador «Pagar»
  (naranja; lleva a Stripe Checkout y vuelve con `?pago=ok`, y mientras Stripe confirma la
  pantalla se refresca cada 3 s) y al transportista lo que recibirá tras la comisión. Sin Stripe
  configurado dice que el pago no está disponible. Con el seguimiento activo
  muestra la última posición del camión (enlace a OpenStreetMap hasta tener mapas, E6-1) y se
  refresca cada 30 s. Las pruebas de recogida y entrega (`ProofCard.vue`) descargan fotos y firma
  con el token (`requestBlob`) y las muestran como `blob:`. `IncidentsCard.vue` (E11-4) lista
  las incidencias y abre una nueva (secundario); `CancellationCard.vue` (E9-4) explica qué pasa
  con el dinero y cancela tras confirmar (rojo suave), solo antes de la recogida. Si el pago está
  retenido por una incidencia, la tarjeta del precio lo dice.
- **Incidencias** (`/operador/incidencias`, solo operadores): incidencias abiertas con la reserva
  y las partes; se resuelven con una explicación y «Se paga al transportista» o «Se reembolsa al
  cargador».

- **Condiciones legales** (`/condiciones`, `components/LegalAcceptance.vue`, `stores/legal.ts`,
  `api/legal.ts`): el guardia del router consulta una vez por sesión `GET /api/legal/status` y,
  si falta aceptar alguna versión, lleva aquí (sin navegación, `meta.bare`) y vuelve a la pantalla
  pedida al aceptar. Cada documento tiene su texto, su versión y su casilla; «Aceptar y continuar»
  (naranja) se activa con todas marcadas. Si la API responde `428` a mitad de sesión (el operador
  publicó otra versión), `api/client.ts` avisa al router y se vuelve a pedir. Con todo aceptado,
  la pantalla (enlace en el pie) muestra las versiones y cuándo se aceptaron. El operador publica
  versiones en `/operador/condiciones` (`views/LegalDocumentsView.vue`): parte del texto vigente,
  y «Publicar versión» pide una segunda pulsación porque obliga a todos a aceptarla.

- **Chat** (`components/ChatPanel.vue`, `api/chat.ts`, E10-1): en «Coincidencia» (sustituye al
  aviso de «disponible tras la reserva») y en «Operación en curso». Lee la conversación, envía por
  REST y recibe en tiempo real con `@stomp/stompjs` en `/ws` (Vite lo reenvía con `ws: true`); sin
  conexión consulta cada 15 s. Un mensaje es propio si su `senderOrgId` es la empresa activa. Los
  teléfonos de la otra parte aparecen en la cabecera cuando hay reserva. En los tests no se abre
  WebSocket.
- **Avisos** (`components/NotificationBell.vue`, `api/notifications.ts`, E10-2): campana en la
  cabecera con el número de no leídos (cada minuto), la lista (al pulsar uno, se marca leído y
  lleva a su `link`) y las casillas de email y push.

- **Cuenta de cobros** (`components/PayoutAccountCard.vue`, E9-1): en «Empresas y vehículos»,
  para transportistas. «Activar cobros con Stripe» (secundario) lleva al alta de Stripe, que
  vuelve a `/empresas?stripe=return` (o `?stripe=refresh` si el enlace caducó: se pide otro).
  Las páginas de Stripe se abren con `redirectTo` de `api/payments.ts`, que los tests sustituyen.
  Detalle en [pagos.md](pagos.md).

- **Backoffice** (`/operador/backoffice`, `/operador/metricas`, `/operador/verificacion` y
  `/operador/ajustes` y `/operador/condiciones`, solo
  operadores; `api/backoffice.ts`): pestañas comunes en `components/OperatorNav.vue` y un único
  enlace «Backoffice» en la navegación. «Viajes y mercancías abiertos» (E5-1, E5-2) filtra por
  corredor y fechas, muestra listas y un mapa esquemático (`components/OperatorMap.vue`, SVG en
  proyección equirrectangular hasta tener mapas, E6-1) y, con un viaje y una mercancía elegidos,
  «Crear coincidencia» (naranja). «Métricas del piloto» (E12-1) muestra los indicadores en
  tarjetas. «Ajustes» (`views/PlatformSettingsView.vue`, `api/settings.ts`) edita la comisión, la
  cancelación, el retraso del pago, el coste por km, margen y mínimo del precio y los días que se
  conservan las posiciones GPS («Privacidad»); los importes se
  editan en euros y se envían en céntimos, y cada campo cambiado puede volver a su valor por
  defecto. «Guardar cambios» es la acción principal (naranja).

## Endpoints que faltan para el frontend

Las filas marcadas «API lista» ya están en el backend (detalle en [api.md](api.md)) y falta usarlas en la web.

| Para | Falta | Hoy |
| --- | --- | --- |
| Saber la empresa del usuario | API lista: `GET /api/me` con sus membresías | Se elige de la lista |
| Abrir una coincidencia por enlace | API lista: `GET /api/organizations/{orgId}/matches/{matchId}` | Se busca en las del viaje o mercancía |
| Mapa con la recogida real | API lista: `pickupLocation`/`dropoffLocation` en `MatchResponse.shipment` | Marcador en el centro del tramo |
| Inicio del transportista | API lista: `GET /api/organizations/{orgId}/matches` | Una llamada por viaje abierto |
| Operación en curso y «Entrega» | Incidencias (E11-4) y mapa real (E6-1) | Recogida y entrega con prueba, GPS y pago con Stripe, contra la API |
| «Mi viaje» del conductor | API lista: `GET /api/me/trips` y `PUT …/trips/{id}/driver` | Viaje activo de la empresa |
| Llegada a una parada | API lista: `POST …/stops/{stopId}/arrive` y `/depart` | Solo lectura |
| Distancias y tiempos por tramo | Longitud y duración de cada tramo en `LegResponse` (con Amazon Location, E6-1) | Línea recta en el navegador |
