# Backend (Java 25 + Spring Boot 4.2)

Proyecto Maven en `juncan/` (usa siempre el wrapper `./mvnw`). Requiere **JDK 25**: si el IDE
tiene configurado otro JDK para el proyecto, cámbialo antes de compilar.

## Estructura

```
juncan/src/main/java/logistica/juncan/
├── JuncanApplication.java
├── config/          # SecurityConfig, CorsConfig y otra configuración transversal
├── shared/          # ApiExceptionHandler, NotFoundException y utilidades comunes
├── organizations/   # módulo: empresas
├── fleet/           # módulo: vehículos (úsalo como ejemplo)
└── <modulo>/        # un paquete por dominio: trips, shipments, matching, ...
juncan/src/main/resources/
├── application.properties
├── application-local.properties   # perfil local (seguridad desactivada)
└── db/migration/    # migraciones Flyway (ver base-de-datos.md)
juncan/src/test/java/logistica/juncan/
├── ApiIntegrationTest.java            # tests de integración de la API (MockMvc)
├── JuncanApplicationTests.java        # arranque del contexto
├── TestcontainersConfiguration.java   # postgis/postgis:16-3.5, salvo que se defina DB_URL
└── TestJuncanApplication.java         # arranque local con Testcontainers (spring-boot:test-run)
```

Cada módulo sigue el mismo patrón (ejemplo con vehículos):

| Fichero | Responsabilidad |
| --- | --- |
| `Vehicle.java` | Entidad JPA. Constructor protegido para JPA, sin setters genéricos. |
| `VehicleType.java` | Enum Java que mapea un enum de PostgreSQL. |
| `VehicleRepository.java` | Spring Data JPA. |
| `VehicleService.java` | Lógica de negocio y transacciones (`@Transactional`). Aquí va la autorización. |
| `VehicleController.java` | REST. Solo traduce HTTP ⇄ DTO y delega en el servicio. |
| `VehicleDtos.java` | `record`s de petición (con Bean Validation) y de respuesta. Nunca se exponen entidades. |

## Convenciones

- **Inyección por constructor**, sin `@Autowired` en campos (`@RequiredArgsConstructor` de
  Lombok vale).
- **Lombok**: permitido para reducir código repetitivo (`@Getter`, `@RequiredArgsConstructor`).
  No uses `@Data` ni `@Setter` en entidades JPA.
- **Entre módulos**: llama al servicio del otro módulo, nunca a su repositorio. Referencias por
  `UUID`, no `@ManyToOne` entre módulos.
- **Enums de PostgreSQL**: constante Java en mayúsculas con el valor de la BD expuesto en JSON
  (`@JsonValue`); en la entidad, `@Enumerated(STRING)` + `@JdbcTypeCode(SqlTypes.NAMED_ENUM)`.
- **Columnas con valor por defecto en BD** (`created_at`): `insertable = false, updatable = false`
  y `refresh()` tras el alta si hay que devolverlas.
- **Errores**: lanza `NotFoundException` (u otra excepción de dominio) y deja que
  `ApiExceptionHandler` responda en formato RFC 9457 (`application/problem+json`). Las violaciones de
  unicidad responden `409`.
- **Rutas REST**: en plural y anidadas cuando hay pertenencia
  (`/api/organizations/{orgId}/vehicles`). JSON en camelCase.
- **Dinero** en céntimos (`int`/`long`), nunca `double`. Fechas como `Instant`/`OffsetDateTime`.
- **Geometrías**: Hibernate Spatial con tipos JTS (`Point`, `LineString`) en SRID 4326. Las
  consultas espaciales complejas (prefiltro de matching) se hacen en SQL nativo (función
  `candidate_trips`).
- **Capacidad y reservas**: la capacidad por tramo se regenera en la misma transacción que
  cambia paradas o cargas, y la confirmación de reserva bloquea el viaje
  (`SELECT … FOR UPDATE`). Detalle en [producto/modelo-de-datos.md](producto/modelo-de-datos.md).

## Tests

- `ApiIntegrationTest`: `@SpringBootTest` + MockMvc contra un PostGIS real en Testcontainers
  (`TestcontainersConfiguration`, necesita Docker) o contra la BD de `DB_URL` si está definida.
- Con seguridad activa, las peticiones se autentican con `jwt()` de `spring-security-test` y el
  `JwtDecoder` se sustituye por un mock.
- Cada endpoint nuevo: al menos el caso feliz, la validación (400) y el no encontrado (404).
- Los tests comparten la BD: usa datos únicos (p. ej. CIF aleatorio) en lugar de suponer que
  está vacía.
