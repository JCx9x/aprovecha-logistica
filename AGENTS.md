# AGENTS.md

Instrucciones para agentes de IA (Codex, Claude Code y cualquier otro) que trabajen en este
repositorio. Es la **fuente común**: `CLAUDE.md` la importa, así que lo que valga para todos los
agentes se escribe aquí y el detalle va en `docs/`. No copies contenido entre ficheros: enlaza.

## Qué es el proyecto

**JunCan** es una plataforma B2B de aprovechamiento logístico. Los transportistas publican viajes (previstos o en
curso) con su capacidad libre por tramo (palés, kg, m³); los cargadores publican mercancía
paletizada y la plataforma propone viajes compatibles con un precio de "aprovechamiento".
MVP: España, carretera, tráiler de lona y carga general paletizada.
Contexto de producto en [docs/producto/](docs/producto/).

## Mapa del repositorio

- `juncan/` — backend: Java 25 + Spring Boot 4.2 (Maven, `./mvnw`). Paquete raíz
  `logistica.juncan`. Configuración en `src/main/resources/application.properties` (perfil
  `local` en `application-local.properties`).
- `juncan/src/main/resources/db/migration/` — migraciones Flyway (PostgreSQL 16 + PostGIS).
- `frontend/` — web en Vue 3 + Vite + TypeScript, con Vue Router y Pinia.
- `mobile/` — app del conductor (iOS y Android) con Capacitor; reutiliza `frontend/src` con el
  alias `@web`. Proyectos nativos en `mobile/android/` y `mobile/ios/`.
- `docker-compose.yml` — entorno local: `db` (PostGIS), `backend` (build de `juncan/`),
  `frontend` (Vite en :5173) y `mailpit` (correos de los avisos en :8025). `docker-compose.auth.yml` se superpone para probar el login con
  Keycloak (realm de desarrollo en `keycloak/`).
- `.github/workflows/ci.yml` — CI de backend, frontend y app móvil; `mobile-native.yml` compila
  el APK de Android (y iOS a mano).
- `docs/` — documentación. Lee el documento de la zona antes de tocarla
  (índice en [docs/README.md](docs/README.md)):
  - [docs/arquitectura.md](docs/arquitectura.md): visión general, módulos, stack y despliegue en AWS.
  - [docs/backend.md](docs/backend.md): estructura y convenciones Java/Spring.
  - [docs/api.md](docs/api.md): endpoints REST implementados.
  - [docs/avisos.md](docs/avisos.md): chat entre las partes (WebSocket STOMP) y avisos por email y push con proveedores intercambiables.
  - [docs/pagos.md](docs/pagos.md): cobro con Stripe Connect (solo modo de pruebas) y cómo probarlo en local.
  - [docs/autenticacion.md](docs/autenticacion.md): Cognito (Keycloak en desarrollo), permisos por empresa y cómo configurarlo.
  - [docs/base-de-datos.md](docs/base-de-datos.md): migraciones, unidades y PostGIS.
  - [docs/frontend.md](docs/frontend.md): estructura, paleta y convenciones Vue.
  - [docs/diseno/](docs/diseno/README.md): maquetas de Stitch de las pantallas y su vista Vue.
  - [docs/movil.md](docs/movil.md): app móvil con Capacitor, permisos nativos y cómo compilar.
  - [docs/flujo-de-trabajo.md](docs/flujo-de-trabajo.md): ramas, commits, PR y checklist.
  - [docs/producto/](docs/producto/): modelo de datos, backlog, decisiones abiertas y viabilidad.

Si una ruta de esta lista todavía no existe en tu rama, la está añadiendo otro PR: no la
inventes, pregunta o espera a que se fusione.

## Comandos

```bash
docker compose up -d                                   # todo el entorno local (db, backend, frontend)
docker compose up -d db                                # solo la base de datos
docker compose -f docker-compose.yml -f docker-compose.auth.yml up -d --build   # con login (Keycloak)
cd juncan && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local   # API en :8080, sin seguridad
cd juncan && ./mvnw spring-boot:test-run               # API con PostGIS en Testcontainers (sin compose)
cd juncan && ./mvnw verify                             # tests (Testcontainers: necesita Docker)
cd juncan && DB_URL=jdbc:postgresql://localhost:5432/logistica ./mvnw verify   # tests contra una BD ya arrancada
cd frontend && npm install && npm run dev              # web en :5173
cd frontend && npm run build && npx vitest run && npm run lint   # comprobaciones del frontend
cd frontend && npm run format                          # Prettier
cd mobile && npm install && npm run dev                # app móvil en el navegador (antes, npm install en frontend/)
cd mobile && npm run build && npx vitest run && npm run lint   # comprobaciones de la app móvil
docker build -f mobile/android.Dockerfile --output mobile/android-build .   # APK de Android solo con Docker
```

## Reglas que no se negocian

1. **Nunca edites una migración Flyway ya fusionada en `main`.** Cualquier cambio de esquema va
   en una migración nueva `V<n+1>__descripcion.sql`.
2. **Hibernate no crea tablas** (`spring.jpa.hibernate.ddl-auto=validate`). Si añades o cambias
   una entidad, la migración tiene que existir y encajar; los tests de integración lo comprueban.
3. **Unidades**: distancias en metros, pesos en kg, volúmenes en m³, importes en **céntimos de
   euro (`int`/`long`)**, tiempos en `timestamptz` (UTC). Nunca `double` ni `float` para dinero.
4. **Autorización en la capa de servicio**: una empresa solo ve sus filas; la contraparte solo
   accede a través de `matches`/`bookings` compartidos. No hay RLS en la base de datos.
5. **Idioma**: textos de la interfaz en español de España. Código, identificadores, tablas y
   endpoints en inglés. Comentarios, documentación, commits y PR en español.
6. **Colores con significado**: el verde (`--color-free`) significa siempre "capacidad libre" y
   el naranja (`--color-accent`) se reserva para la acción principal de cada pantalla.
7. **Sin secretos en el repositorio** (`.env`, credenciales de AWS, claves de Stripe). La
   configuración entra por variables de entorno.
8. **No toques lo que no te piden.** Un PR = un cambio acotado; nada de refactors de paso.

## Antes de dar algo por terminado

- Backend: `./mvnw verify` en verde. Endpoints nuevos con test de integración.
- Frontend: build, tests y lint sin errores. Si tocas `frontend/src`, comprueba también que
  `mobile/` sigue compilando (importa de ahí).
- App móvil: build, tests y lint sin errores; si añades un plugin, `npm run sync` y sube los
  cambios de `android/` e `ios/`.
- Si cambias comportamiento, arquitectura o convenciones, actualiza el `docs/` correspondiente
  en el mismo PR. Si cambia el modelo de datos o el alcance, actualiza `docs/producto/`.
- Si no has podido ejecutar algo (p. ej. no hay Docker), dilo explícitamente en el PR.
