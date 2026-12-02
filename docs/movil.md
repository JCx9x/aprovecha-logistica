# App móvil del conductor (Capacitor)

App nativa para iOS y Android en `mobile/`. Es una app Vue 3 + Vite + TypeScript empaquetada
con [Capacitor 8](https://capacitorjs.com/docs) y consume la misma API que la web. Existe porque
una web no puede enviar el GPS con la pantalla apagada (sobre todo en iPhone), ni usar bien la
cámara o las notificaciones push.

## Por qué una carpeta aparte y no Capacitor dentro de `frontend/`

- El conductor necesita pocas pantallas y muy distintas de las del cargador o el transportista
  en escritorio («Mi viaje», recogida y entrega, fotos). Meter toda la web en la app obligaría a
  justificar en las tiendas permisos (GPS en segundo plano) para pantallas que no los usan.
- Los plugins nativos, `android/` e `ios/` no entran en el build ni en la imagen Docker de la web.
- Es el mismo patrón que tendrá el backoffice (segunda app Vue que reutiliza código de la web).

Lo que se reutiliza no se copia: la app importa directamente de `frontend/src` con el alias
`@web` (cliente de API, empresa activa en `stores/session.ts`, `composables/useTrip.ts`,
`utils/trip.ts`, componentes como `CapacityBar`, `TrailerGrid`, `AppIcon` o `BrandLogo` y paleta
en `assets/main.css`). El diseño sigue las maquetas móviles de
[diseno/movil/](diseno/README.md#maquetas-móviles).

## Login e invitaciones

La app abre Keycloak o Cognito en el navegador del sistema y recibe el resultado mediante los
enlaces `juncan://auth/callback` y `juncan://invite/<token>`. Los tokens se guardan con
`@aparajita/capacitor-secure-storage`, que usa Keychain en iOS y Android Keystore en Android.
Configura las variables `VITE_AUTH_*` documentadas en [autenticacion.md](autenticacion.md). Sin
configuración, se conserva el modo abierto local y se muestra un aviso.

Tras el login, si faltan por aceptar las condiciones legales vigentes, el guardia del router
lleva a `/condiciones` (`views/LegalView.vue`, con el componente `LegalAcceptance` de la web y sin
barra inferior); lo mismo si la API responde `428`. Ver [api.md](api.md#condiciones-legales).

## Estructura

```
mobile/
├── src/
│   ├── native/        # TODO el acceso a plugins nativos pasa por aquí (GPS, cámara, push)
│   ├── views/         # pantallas del conductor: «Mi viaje» (/) y «Entrega» (/entrega)
│   ├── router/
│   └── assets/app.css # solo ajustes de la app; la paleta viene de @web/assets/main.css
├── android/           # proyecto Android Studio (generado por Capacitor, se versiona)
├── ios/               # proyecto Xcode (generado por Capacitor, se versiona; Swift Package Manager)
├── capacitor.config.ts
└── android.Dockerfile # compila el APK solo con Docker
```

## Convenciones

- Las mismas que en [frontend.md](frontend.md) (Composition API, textos en español, paleta).
- **Plugins solo desde `src/native/`.** Las vistas llaman a funciones como `startTracking()` o
  `takeDeliveryNotePhoto()`, nunca al plugin. Así cambiar de plugin (p. ej. a uno comercial de
  GPS) toca un fichero, y cada función tiene alternativa web para probar en el navegador.
- **Código compartido con la web**: se importa con `@web/...`. Los ficheros de `frontend/src`
  que use la app tienen que importar con rutas relativas (`./client`), no con `@/`, porque en la
  app `@` apunta a `mobile/src`. Vite usa una sola copia de Vue (`resolve.dedupe`).
- Cada posición GPS se convierte a las unidades de `location_pings` en
  `src/native/location-ping.ts` (UTC, km/h, metros).
- `android/` e `ios/` se versionan; lo que regenera `npx cap sync` (web copiada,
  `capacitor.config.json`) está en sus `.gitignore`. Tras añadir o quitar un plugin, ejecuta
  `npm run sync` y sube los cambios de esas carpetas.

## Permisos nativos

| Función | Plugin | Android | iOS (`Info.plist`) |
| --- | --- | --- | --- |
| GPS en segundo plano | `@capacitor-community/background-geolocation` | Ubicación precisa + servicio en primer plano de tipo `location` con notificación fija | `NSLocationWhenInUse…`, `NSLocationAlwaysAndWhenInUse…`, `UIBackgroundModes: location` |
| GPS en primer plano / web | `@capacitor/geolocation` | (mismos permisos) | (mismos textos) |
| Fotos de albaranes | `@capacitor/camera` | Ninguno (usa la app de cámara) | `NSCameraUsageDescription`, `NSPhotoLibrary…` |
| Avisos push | `@capacitor/push-notifications` | `POST_NOTIFICATIONS` + Firebase | `UIBackgroundModes: remote-notification` + capacidad Push |

Los textos de permiso están en español y explican el uso real: Apple y Google revisan que el
GPS en segundo plano se justifique (seguimiento solo durante la operación, historia E11-1).

En Android, `capacitor.config.ts` activa `android.useLegacyBridge` (si no, las posiciones se
cortan a los 5 minutos en segundo plano) y `CapacitorHttp`, que hace que `fetch` vaya por HTTP
nativo: no se recorta en segundo plano y no necesita CORS.

## Qué necesitas para compilar

| Objetivo | Necesitas | Comando |
| --- | --- | --- |
| Probar en el navegador | Node 24 (o Docker) | `cd mobile && npm run dev` (GPS y cámara con alternativa web; push no) |
| APK de Android | **Solo Docker** | `docker build -f mobile/android.Dockerfile --output mobile/android-build .` |
| APK sin nada en local | Nada | Pestaña *Actions* de GitHub → workflow «App móvil (nativo)» → artefacto `app-debug-apk` |
| Android con depuración y emulador | Android Studio (incluye JDK 21 y Android SDK) | `cd mobile && npm run android` |
| iOS en simulador o iPhone | **Un Mac con Xcode 26+** (no hay forma de compilar iOS en Docker ni en Linux) | `cd mobile && npm run ios` |
| Comprobar que iOS compila | Nada | *Actions* → «App móvil (nativo)» → *Run workflow* con «Compilar también iOS» |
| Publicar en tiendas | Cuenta Google Play (25 $ una vez) y Apple Developer Program (99 $/año), a nombre de la sociedad | Firmado en Android Studio / Xcode (pendiente de automatizar) |

`npm install` en `mobile/` exige haberlo hecho antes en `frontend/` (la app compila ficheros de
`frontend/src`). Los scripts `npm run android|ios` hacen build, `cap sync` y abren el IDE.

### Instalar el APK en un móvil Android

1. Pasa `app-debug.apk` al teléfono (cable, Drive, correo…) y ábrelo.
2. Acepta «Instalar apps de origen desconocido» para esa app cuando lo pida.
3. Es un build de depuración: sirve para probar, no para la tienda.

### Apuntar a la API

- **Navegador** (`npm run dev`): Vite reenvía `/api` al backend, como en la web.
- **Móvil contra tu portátil (desarrollo)**: recarga en caliente. Con el backend y
  `npm run dev -- --host` en marcha:
  `CAP_SERVER_URL=http://<ip-del-portátil>:5173 npx cap run android`. La app carga desde Vite,
  que reenvía `/api` al backend. Nunca se publica un build con `CAP_SERVER_URL`.
- **APK contra un entorno desplegado**: `VITE_API_BASE_URL=https://…` al compilar (en Docker,
  `--build-arg VITE_API_BASE_URL=https://…`). Tiene que ser HTTPS.

### Activar los avisos push

Mientras no estén configurados, el botón «Activar avisos» informa de que no están disponibles
(registrar push sin Firebase cierra la app en Android). Para activarlos:

1. Crea un proyecto en Firebase con la app Android `es.juncan.conductor` y deja
   `google-services.json` en `mobile/android/app/` (no se versiona).
2. En iOS, activa en Xcode la capacidad *Push Notifications* (requiere Apple Developer Program)
   y sube la clave APNs a Firebase.
3. Compila con `VITE_PUSH_ENABLED=true`.

El token se recibe en `src/native/push.ts` y se guarda en el backend con
`POST /api/me/push-devices` (E10-2). En iOS hace falta el token de Firebase, no el de APNs: ver
[avisos.md](avisos.md#push-con-fcm).

## Datos

- «Mi viaje» muestra el viaje activo de la empresa (en ruta o, si no hay, el próximo publicado):
  planta del tráiler del tramo en curso, capacidad por tramo y paradas pendientes con lo que se
  recoge o entrega en cada una (`src/stop-activity.ts`). Hasta el login del conductor, la empresa
  se elige en la propia pantalla si hay varias.
- «Entrega» se centra en la siguiente parada y el progreso por paradas del viaje. Si esa parada
  es la recogida o la entrega de una reserva, pide su prueba: fotos (al menos una en la
  recogida), observaciones, y en la entrega nombre y firma de quien recibe
  (`components/SignaturePad.vue`, PNG). En la recogida, una casilla sin marcar por defecto pide
  el consentimiento para compartir la ubicación hasta la entrega. La prueba se envía a la API
  con la posición del momento (`currentPosition()`, opcional).
- Sin cobertura (`src/offline/`): toda prueba pasa por una cola guardada en IndexedDB
  (`proof-outbox.ts`, con las fotos y la firma como `Blob`) y se intenta enviar en el acto. Si no
  hay red, se queda guardada y «Entrega» la enseña en «Pendiente de enviar»; la parada se da por
  hecha en el móvil para seguir con la siguiente. `proof-sync.ts` reintenta al volver la conexión
  (`online`), al volver la app a primer plano y cada minuto mientras quede algo, en el orden en que
  se registraron. Cada prueba lleva un `clientRequestId` y su `recordedAt`, así que un reenvío no
  la duplica. Se reintenta sin respuesta, con `401` (tras volver a entrar), `408`, `429` y `5xx`;
  otro `4xx` la marca como no aceptada, se enseña con el motivo y el conductor la descarta. Si la
  app se abre sin cobertura, se enseña el último viaje cargado (`offline-trip.ts`) y la empresa
  recordada no se olvida.
- Seguimiento: la app pregunta sus sesiones activas (`GET …/tracking/sessions`) y solo con alguna
  arranca el GPS. Las posiciones se acumulan en `ping-uploader.ts` y se mandan cada 10 o cada
  30 s; sin cobertura se guardan (hasta 500) y se reintentan. Si la API responde que ya no hay
  seguimiento (tras la entrega), el GPS se para. El conductor puede detenerlo o reactivarlo
  mientras lleva la mercancía.

## Pendiente

- Dar de baja el token push al cerrar sesión y subir las fotos directamente a S3 con URL prefirmada cuando
  haya bucket (hoy van por la API).
- Login con Cognito en la app (INF-3) y viaje asignado al conductor (`driverId`, E1-5).
- Marcar llegada y salida de cada parada: falta el endpoint.
- Iconos, pantalla de arranque y firma para las tiendas.

## Iconos de la app

Los iconos de Android (`android/app/src/main/res/mipmap-*`, fondo en
`values/ic_launcher_background.xml`) e iOS (`AppIcon.appiconset`) salen del sello «JC» de
[diseno/marca/](diseno/README.md#marca-y-sellos). Si cambia la marca, regenera todos los tamaños
a partir de `favicon.svg`.
