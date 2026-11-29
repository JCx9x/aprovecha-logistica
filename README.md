# JunCan

Plataforma de aprovechamiento logístico (repositorio `aprovecha-logistica`): los transportistas publican viajes con su capacidad
libre por tramos y los cargadores publican mercancía paletizada para encontrar viajes compatibles.

| Carpeta | Qué es |
| --- | --- |
| [`juncan/`](juncan) | API REST · Java 25 + Spring Boot 4 · PostgreSQL + PostGIS · Flyway |
| [`frontend/`](frontend) | Web · Vue 3 + Vite + TypeScript · Vue Router + Pinia |
| [`mobile/`](mobile) | App del conductor (iOS y Android) · Capacitor + Vue, reutiliza la web · [cómo compilar](docs/movil.md) |

## Arrancar todo con Docker (sin instalar Java ni Node)

Solo necesitas [Docker Desktop](https://www.docker.com/products/docker-desktop/).

```bash
docker compose up --build
```

- Web: http://localhost:5173 (recarga en caliente: edita `frontend/src` y se actualiza solo)
- API: http://localhost:8080 (salud en http://localhost:8080/actuator/health)
- PostgreSQL + PostGIS: `localhost:5432`, base `logistica`, usuario y contraseña `logistica`

El backend arranca con el perfil `local` (API abierta, sin login) y Flyway aplica las
migraciones de `juncan/src/main/resources/db/migration` al arrancar. Para probar el login sin
AWS, con Keycloak y usuarios de prueba:
`docker compose -f docker-compose.yml -f docker-compose.auth.yml up --build` (ver
[docs/autenticacion.md](docs/autenticacion.md#login-en-desarrollo-con-keycloak)).

Comandos útiles:

```bash
docker compose up --build backend   # reconstruir el backend tras cambiar código Java
docker compose up db                # solo la base de datos (para arrancar el backend desde el IDE)
docker compose logs -f backend      # ver logs
docker compose down                 # parar (añade -v para borrar también los datos)
```

## Desarrollo sin Docker

```bash
cd juncan && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local   # necesita JDK 25 y la BD levantada
cd frontend && npm install && npm run dev                              # necesita Node 22.18+ o 24
```

## Tests

```bash
cd juncan && ./mvnw verify                          # levanta PostGIS con Testcontainers (necesita Docker)
cd frontend && npm run build && npx vitest run && npm run lint
```
