# Backend (Java 25 + Spring Boot 4.2)

Proyecto Maven en `juncan/` (usa siempre el wrapper `./mvnw`). Requiere **JDK 25**: si el IDE
tiene configurado otro JDK para el proyecto, cámbialo antes de compilar.

## Estructura

```
juncan/src/main/java/logistica/juncan/
├── JuncanApplication.java
├── config/          # SecurityConfig, CorsConfig y otra configuración transversal
├── shared/          # ApiExceptionHandler, excepciones, GeoPoint y utilidades comunes
├── organizations/   # módulo: empresas
├── verification/    # documentos y revisión de empresas transportistas
├── fleet/           # módulo: vehículos (úsalo como ejemplo)
├── trips/           # módulo: viajes, paradas, cargas a bordo y tramos (TripCapacityService)
├── shipments/       # módulo: mercancías y sus líneas (ShipmentTotals)
├── matching/        # módulo: coincidencias viaje × mercancía (MatchingService) y ofertas
├── bookings/        # módulo: reservas (BookingService.confirm al aceptar una oferta), pruebas de
│                    #   recogida y entrega (DeliveryProofService), seguimiento GPS (TrackingService),
│                    #   cancelación (CancellationPolicy) e incidencias (IncidentService)
├── pricing/         # precio recomendado de una coincidencia (PriceFormula, PricingService, E8-1)
├── backoffice/      # operador: listas de viajes y mercancías, coincidencias manuales y
│                    #   métricas del piloto (PilotMetricsQueries, SQL de solo lectura)
├── chat/            # chat por coincidencia: REST, WebSocket STOMP en /ws (ver avisos.md)
├── notifications/   # avisos: bandeja, email (EmailSender) y push (PushSender) a partir de eventos
├── legal/           # condiciones legales versionadas y su aceptación expresa (LegalService)
├── settings/        # ajustes de la plataforma que cambia el operador (SettingsService, Setting);
│                    #   los demás módulos los leen de aquí en vez de con @Value
├── payments/        # cobro con Stripe Connect: cuenta Express, Checkout, webhooks y
│                    #   transferencia al transportista (ver pagos.md)
└── <modulo>/        # un paquete por dominio: bookings, payments, ...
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
  unicidad responden `409`. Una regla de negocio incumplida (carga que no cabe, cambio de estado
  no permitido…) lanza `BusinessRuleException` y responde `422` con el motivo en español.
- **Recursos de otra empresa**: se buscan siempre por `(id, orgId)` y, si no coinciden, `404`
  (no se revela que existen).
- **Enums en parámetros de consulta**: un `Converter<String, MiEnum>` (`@Component`) que acepte el
  valor de la BD, como `TripStatusConverter`.
- **Cambios de estado**: la tabla de transiciones vive en el enum (`TripStatus.canChangeTo`) y se
  exponen como acciones `POST /…/{id}/publish`, `/cancel`, etc.
- **Rutas REST**: en plural y anidadas cuando hay pertenencia
  (`/api/organizations/{orgId}/vehicles`). JSON en camelCase.
- **Permisos por empresa**: no los compruebes en cada controlador; `OrganizationAccessInterceptor`
  ya exige ser miembro en `/api/organizations/{orgId}/…`. Si añades rutas de empresa, cuélgalas de
  ese prefijo. Lo que ve la contraparte (vía coincidencias o reservas) sí lo filtra el servicio.
- **Documentos de verificación**: el módulo `verification` recibe multipart, valida el tipo y la
  caducidad y usa `VerificationDocumentStorage`. En local la implementación guarda el fichero en
  `app.verification.storage-dir`; se puede sustituir por S3 sin cambiar el servicio.
- **Pruebas de recogida y entrega**: igual que la verificación, los ficheros pasan por una
  interfaz (`DeliveryProofStorage`); la implementación local escribe en `app.proofs.storage-dir`
  y la extensión sale del tipo MIME validado, no del nombre que manda el móvil. Las fotos se
  sirven por la API a las dos partes; no hay URL públicas.
- **Posiciones GPS**: `location_pings` está particionada, así que se escribe con `JdbcTemplate`
  (`insert … on conflict do nothing`) y no con una entidad JPA. Solo se guardan dentro de una
  `tracking_sessions` activa. Al cerrar la sesión, `purge_after` = fin + el ajuste
  `trackingRetentionDays` (propiedad `juncan.tracking.retention-days`). `TrackingPurgeScheduler`
  (cada `juncan.tracking.purge-interval`, 1 h por defecto) llama a `TrackingService.purgeExpired`,
  que borra las posiciones de las sesiones cerradas cuyo `purge_after` ha pasado o cuyo fin es
  anterior al plazo vigente (si el operador lo acorta, vale también para lo ya cerrado) y marca la
  sesión con `purged_at`; la sesión se queda como registro del consentimiento (E11-6). Es una sola
  sentencia con `for update skip locked`, así que varias instancias no chocan.
- **Eventos entre módulos**: un módulo publica un `record` (`OfferEvent`, `BookingStatusChanged`,
  `PaymentReleased`, `ChatMessagePosted`) dentro de su transacción y los demás lo escuchan con
  `@TransactionalEventListener(AFTER_COMMIT)`. Lo que escriba un escuchador va en una
  transacción nueva (`REQUIRES_NEW`) y no puede deshacer la operación que lo provocó.
- **Proveedores externos sin AWS**: email y push pasan por interfaces (`EmailSender`,
  `PushSender`) con una implementación que solo escribe en el log cuando no hay configuración;
  igual que el almacenamiento de ficheros. Ver [avisos.md](avisos.md).
- **Condiciones legales**: `config/LegalAcceptanceInterceptor` responde `428` en `/api/**` a
  quien no haya aceptado la versión vigente (salvo `GET /api/me`, `/api/legal/**` y el operador).
  Los tests lo desactivan en `src/test/resources/config/application.properties` (que se suma al
  de `main`); si pruebas algo que dependa de ello, actívalo con
  `@SpringBootTest(properties = "juncan.legal.require-acceptance=true")`, como `LegalApiIntegrationTest`.
- **Usuario actual**: `organizations.CurrentUserService.currentUserId()` devuelve el id de
  `users` del `sub` del JWT y lo da de alta la primera vez; con el perfil `local` usa un usuario
  de desarrollo fijo (`cognito_sub = local-dev`).
- **Rangos `tstzrange`**: campo `String` con `@ColumnTransformer(write = "?::tstzrange")` para
  escribir el literal `[desde,hasta)` y `@Formula("lower(…)")` / `@Formula("upper(…)")` para
  leer los extremos como `OffsetDateTime` (ver `Shipment`). Tras el alta, `refresh()`.
- **Dinero** en céntimos (`int`/`long`), nunca `double`. Fechas como `Instant`/`OffsetDateTime`.
- **Geometrías**: Hibernate Spatial (`hibernate-spatial`) con tipos JTS (`Point`, `LineString`) en
  SRID 4326; en la entidad, `@JdbcTypeCode(SqlTypes.GEOGRAPHY)` +
  `columnDefinition = "geography(Point,4326)"`. En la API las posiciones viajan como
  `shared.GeoPoint` (`{"lat", "lon"}`), que también construye puntos y líneas JTS. Las
  consultas espaciales complejas (prefiltro de matching) se hacen en SQL nativo (función
  `candidate_trips`).
- **Negociación concurrente**: las operaciones sobre ofertas bloquean la coincidencia
  (`MatchRepository.findByIdForUpdate`, `PESSIMISTIC_WRITE`) y la migración `V2` añade un índice
  único parcial para que nunca haya dos ofertas `pending` en la misma coincidencia. La caducidad
  se aplica de forma perezosa (`OfferRepository.expirePending`) hasta que exista la tarea
  programada.
- **Capacidad y reservas**: la capacidad por tramo se regenera en la misma transacción que
  cambia paradas o cargas, y la confirmación de reserva bloquea el viaje
  (`TripService.addBookingLoad`: `refresh` con `PESSIMISTIC_WRITE`, que relee paradas y cargas).
  Las consultas de viajes solo traen `stops` en el join: traer también `loads` duplica las
  paradas; las cargas se inicializan aparte en el servicio. Detalle en [producto/modelo-de-datos.md](producto/modelo-de-datos.md).

## Tests

- `ApiIntegrationTest`: `@SpringBootTest` + MockMvc contra un PostGIS real en Testcontainers
  (`TestcontainersConfiguration`, necesita Docker) o contra la BD de `DB_URL` si está definida.
- Con seguridad activa, las peticiones se autentican con `jwt()` de `spring-security-test` y el
  `JwtDecoder` se sustituye por un mock. `jwt()` usa el `sub` `user`, propietario de las empresas
  que crea `TestData`; para probar permisos, otro `sub` (ver [autenticacion.md](autenticacion.md#tests)).
- Cada endpoint nuevo: al menos el caso feliz, la validación (400) y el no encontrado (404).
- Un fichero de test por módulo (`TripApiIntegrationTest`…); las altas repetidas (empresa,
  vehículo) están en `TestData`.
- Los tests comparten la BD: usa datos únicos (p. ej. CIF aleatorio) en lugar de suponer que
  está vacía.
