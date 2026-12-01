# Arquitectura

## Visión general

```
 Navegador (Vue 3)  ──HTTPS──▶  API Spring Boot (ECS Fargate)  ──▶  PostgreSQL 16 + PostGIS (RDS)
        │                              │
        └── login ──▶ Amazon Cognito ◀─┘ valida JWT
                                       ├──▶ S3 (documentos, fotos, firmas)
                                       ├──▶ Amazon Location Service (rutas de camión, datos HERE)
                                       └──▶ Stripe Connect (cobros y pagos a transportistas)
```

- **Monolito modular**: una sola aplicación Spring Boot (`juncan/`) dividida en módulos por
  dominio (paquetes bajo `logistica.juncan`). Los módulos se comunican a través de sus servicios
  públicos y se referencian por id (`UUID`), sin relaciones JPA entre módulos.
- **Frontend** separado (SPA en `frontend/`) que consume la API REST bajo `/api`.
- **Backoffice del operador**: segunda app Vue con componentes compartidos (fase 2).
- **App del conductor** (`mobile/`): Vue + Capacitor para iOS y Android, porque una web no puede
  enviar el GPS en segundo plano en iPhone. Reutiliza código de `frontend/src` y consume la misma
  API. Detalle en [movil.md](movil.md). Mientras no tenga las pantallas de la operación, el
  conductor marca "recogido/entregado" desde la web en el móvil.
- **Infraestructura como código**: AWS CDK en Java (pendiente, historias INF-1 a INF-3 del
  [backlog](producto/backlog.md)).

## Stack

| Capa | Elección | Motivo |
| --- | --- | --- |
| Web de cargador y transportista | Vue 3 + Vite + TypeScript, Pinia, Vue Router, MapLibre GL | MapLibre funciona con los mapas de Amazon Location |
| Backoffice del operador | Segunda app Vue, componentes compartidos | Mismo código y mismo cliente de API |
| App del conductor | Vue 3 + Capacitor 8 (iOS y Android), `@capacitor-community/background-geolocation`, cámara y push oficiales | Reutiliza el código y la paleta de la web; sin Ionic para no mezclar dos sistemas de diseño |
| Backend | Java 25, Spring Boot 4.2, Spring Data JPA (+ Hibernate Spatial cuando haga falta), Flyway | Monolito modular, no microservicios |
| Base de datos | Amazon RDS for PostgreSQL 16 con PostGIS | PostGIS está soportado en RDS |
| Autenticación | Amazon Cognito + Spring Security como *resource server* JWT | No guardamos contraseñas; los roles por empresa están en nuestra BD |
| Archivos | Amazon S3 privado con URLs prefirmadas | Documentos, fotos y firmas sin pasar por el backend |
| Rutas, geocodificación y mapas | Amazon Location Service en modo camión (datos HERE) | Alternativa: API de HERE directa desde Java |
| Tiempo real (chat, GPS en vivo) | WebSocket con STOMP en Spring (broker simple; relay a Amazon MQ si hay varias instancias) | Ver [avisos.md](avisos.md) |
| Avisos | Firebase Cloud Messaging (push) y Amazon SES por SMTP (email); Mailpit en local | FCM es el estándar con Capacitor; SES por SMTP evita depender del SDK de AWS |
| Pagos | Stripe Connect (SDK Java + webhooks) | Ver [decisiones abiertas](producto/decisiones-abiertas.md) |
| Tareas programadas | Spring `@Scheduled` con ShedLock; SQS si el matching pesa | Purga de GPS, caducidad de ofertas |
| Despliegue | Contenedor en ECS Fargate tras un ALB; webs en S3 + CloudFront; imágenes en ECR | Sin servidores que mantener |
| CI/CD y observabilidad | GitHub Actions; CloudWatch | |

**Notas de entorno**

- **Región**: datos en la UE por RGPD. Antes de fijarla, comprobar que Amazon Location y el
  resto de servicios están disponibles (p. ej. `eu-south-2` España o `eu-west-3` París).
- **Prueba de rutas**: antes de la fase 3, validar con 2 o 3 rutas reales del corredor piloto que
  Amazon Location devuelve bien las restricciones de camión (peso, altura, ejes) en España.
- **Entornos**: dos cuentas AWS (pruebas y producción) bajo AWS Organizations, a nombre de la
  sociedad.
- **Contrato de API**: el backend publica OpenAPI y las apps Vue generan su cliente TypeScript.

## Módulos del backend

Corresponden a las tablas de [producto/modelo-de-datos.md](producto/modelo-de-datos.md).

| Módulo (paquete) | Tablas |
| --- | --- |
| `organizations` | organizations, users, memberships, verification_documents |
| `fleet` | vehicles, saved_routes |
| `trips` | trips, trip_stops, trip_loads, trip_legs |
| `shipments` | shipments, shipment_items |
| `matching` | matches, price_estimates, offers |
| `bookings` | bookings, booking_events, delivery_proofs, incidents, reviews |
| `payments` | payments |
| `tracking` | tracking_sessions, location_pings (fase 5) |
| `messaging` | conversations, messages, notifications |
| `shared` | audit_log, errores y utilidades comunes |

Orden previsto de construcción: empresas y usuarios → vehículos y rutas → viajes y tramos →
mercancías → matching y precio → reserva y pago → seguimiento.

## Seguridad

- La API es un *resource server* OAuth2: cada petición a `/api/**` lleva un JWT de Cognito (en desarrollo, opcionalmente de Keycloak).
- Públicos: `/actuator/health`, `/actuator/info` y `/api/public/**`.
- Configuración en `config/SecurityConfig` y `config/CorsConfig`.
- Perfil `local` (`application-local.properties`): `app.security.enabled=false` deja la API
  abierta mientras no exista el user pool. **Nunca** se usa en un entorno desplegado.
- La autorización por empresa (quién ve qué) sale del `sub` del JWT → `users.cognito_sub` →
  `memberships`: `OrganizationAccessInterceptor` exige ser miembro en todas las rutas
  `/api/organizations/{orgId}/…` (`403` si no) y los servicios limitan a la contraparte a lo
  compartido. El grupo `operators` accede a todo.
- Detalle, creación del user pool y pruebas en [autenticacion.md](autenticacion.md).

## Configuración

La configuración dependiente del entorno entra por variables de entorno referenciadas desde
`juncan/src/main/resources/application.properties`. Los valores por defecto solo sirven para
desarrollo local. Si añades una variable, documéntala aquí.

| Variable | Uso |
| --- | --- |
| `DB_URL` | JDBC de PostgreSQL (si está definida, los tests la usan en vez de Testcontainers) |
| `DB_USER` / `DB_PASSWORD` | Credenciales de la BD |
| `OIDC_ISSUER_URI` | Emisor de los JWT: `https://cognito-idp.<región>.amazonaws.com/<pool-id>` (en desarrollo, Keycloak) |
| `OIDC_CLIENT_ID` | Cliente de aplicación; si se define, el token tiene que ser de ese cliente |
| `OIDC_JWK_SET_URI` | Opcional: claves públicas si no se descargan desde el emisor (Keycloak en `docker compose`) |
| `APP_SECURITY_ENABLED` | `false` solo en local |
| `APP_CORS_ORIGINS` | Orígenes permitidos, separados por comas |
| `API_PROXY_TARGET` | (frontend, compose) destino del proxy de Vite, p. ej. `http://backend:8080` |
| `APP_VERIFICATION_STORAGE_DIR` | Directorio local temporal para documentos de verificación; en producción se sustituirá por un adaptador S3 |
| `VITE_AUTH_PROVIDER` / `VITE_AUTH_URL` / `VITE_AUTH_CLIENT_ID` | (frontend, al compilar) login con Cognito o Keycloak; sin ellas la web no pide login (ver [autenticacion.md](autenticacion.md#configurar-la-web)) |
| `VITE_API_BASE_URL` | (frontend y app móvil, al compilar) base absoluta de la API; en la app nativa, obligatoria y HTTPS |
| `VITE_PUSH_ENABLED` | (app móvil, al compilar) `true` cuando Firebase y APNs están configurados |
| `CAP_SERVER_URL` | (app móvil, solo desarrollo) URL del Vite del portátil para recarga en caliente en el móvil |
