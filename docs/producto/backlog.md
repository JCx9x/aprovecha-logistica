# Backlog del MVP

> Fuente: documento "Modelo de datos y backlog del MVP" (noviembre de 2026). Esta es la copia versionada en el repositorio; si cambia, se actualiza aquí en un PR.

El backlog sigue las seis fases de la presentación con un cambio: el **piloto manual en un corredor arranca en la fase 0** y corre en paralelo a las fases 1 y 2, como recomendó el análisis de viabilidad. Así se valida liquidez y precio antes de construir el motor automático. La prioridad usa MoSCoW: **Must** es imprescindible para completar una operación real de principio a fin; **Should** mejora mucho la experiencia pero hay alternativa manual; **Could** se hace si sobra tiempo.

| Fase | Epics | Plazo orientativo (PPT) | Hito de salida |
|---|---|---|---|
| 0 · Definición | E0 Validación legal y piloto manual | 2–3 semanas | Figura legal decidida, corredor elegido, primeras operaciones manuales |
| 1 · Prototipo UX/UI | E1 Prototipo navegable | 2–4 semanas | Prototipo probado con transportistas y cargadores reales |
| 2 · Base funcional | INF Plataforma AWS · E2 Cuentas y empresas · E3 Vehículos y viajes · E4 Mercancías · E5 Backoffice | 4–6 semanas | El operador gestiona el piloto desde el backoffice, sin hojas de cálculo |
| 3 · Matching y mapas | E6 Rutas y capacidad por tramos · E7 Matching automático | 4–8 semanas | Las coincidencias del piloto salen del motor y el operador solo las revisa |
| 4 · Precio y contratación | E8 Precio y negociación · E9 Contratación y pago · E10 Chat y avisos | 3–6 semanas | Una operación se contrata y se paga dentro de la plataforma |
| 5 · GPS y piloto | E11 Operación y entrega · E12 Piloto y métricas | 3–6 semanas | Operaciones reales seguidas, entregadas, pagadas y medidas |

### Fase 0 · Definición y piloto manual

| ID | Historia | Prioridad | Criterio de aceptación |
|---|---|---|---|
| E0-1 | Como socios, queremos decidir si la plataforma es intermediaria, agencia u operador de transporte, para saber qué autorización LOTT necesitamos | Must | Informe del abogado con la figura elegida y los requisitos (art. 119 LOTT, Ley 15/2009, documento de control, DAC7) |
| E0-2 | Como socios, queremos elegir un corredor piloto con viajes recurrentes, para concentrar la liquidez | Must | Corredor definido con transportistas y cargadores contactados en ambos extremos |
| E0-3 | Como operador, quiero casar huecos a mano (teléfono, WhatsApp, hoja de cálculo), para medir si hay coincidencias reales antes de programar | Must | Registro de viajes ofrecidos, cargas pedidas, coincidencias y precios cerrados |
| E0-4 | Como socios, queremos unas condiciones generales y un modelo de contrato por operación, para que cada parte sepa su responsabilidad | Must | Textos revisados por el abogado y versionados (`terms_version`) |
| E0-5 | Como responsable técnico, quiero cerrar el modelo de datos y crear el repositorio y las cuentas de AWS y Stripe a nombre de la empresa, para que la propiedad quede clara | Must | Repositorio, dominio, dos cuentas AWS (pruebas y producción) y Stripe dados de alta a nombre de la sociedad |

### Fase 1 · Prototipo UX/UI

| ID | Historia | Prioridad | Criterio de aceptación |
|---|---|---|---|
| E1-1 | Como transportista, quiero publicar un viaje en cinco pasos (origen y destino, fecha, vehículo, paradas y desvío, publicar) | Must | Prototipo navegable en móvil; un conductor lo completa sin ayuda |
| E1-2 | Como cargador, quiero publicar una mercancía en cinco pasos (recogida y entrega, fecha, palés y peso, tipo, comparar) | Must | Prototipo navegable en web y móvil |
| E1-3 | Como transportista, quiero ver la capacidad libre por tramo de forma visual, no como una cifra | Must | Vista superior del tráiler y barra por tramo validadas con usuarios |
| E1-4 | Como usuario, quiero ver una coincidencia con precio recomendado y poder contraofertar | Must | Pantalla de coincidencia y negociación en el prototipo |
| E1-5 | Como conductor, quiero una pantalla «Mi viaje» con la siguiente parada y acciones grandes | Should | Prueba con al menos un conductor en cabina |

### Fase 2 · Base funcional

| ID | Historia | Prioridad | Criterio de aceptación |
|---|---|---|---|
| E2-1 | Como usuario, quiero registrarme con email o teléfono y crear o unirme a mi empresa | Must | Cognito con código por email o SMS; `users`, `organizations` y `memberships` creados; permisos por empresa comprobados en el backend |
| E2-2 | Como transportista, quiero subir mi autorización de transporte y seguro, para poder publicar viajes | Must | Documentos en bucket privado; no se publica hasta que el operador verifica |
| E2-3 | Como dueño de la empresa, quiero invitar a conductores y gestores con su rol | Should | Invitación por enlace; el rol limita lo que ve y hace |

E2-3 queda implementada para conductores: el propietario o gestor genera enlaces de un solo uso,
con email opcional y caducidad; al aceptarlos desde JunCan Conductor, el usuario pasa a ser miembro
con rol `driver`. La invitación de gestores queda fuera de este alcance.

Cada viaje tiene un conductor: se elige al publicarlo o desde el detalle del viaje (mientras no
esté completado ni cancelado), el conductor lo ve en «Mi viaje» y recibe el aviso
`trip_assigned` por la bandeja, email y push.
| E3-1 | Como transportista, quiero dar de alta mis tráileres con medidas, carga útil y posiciones | Must | Valores por defecto de lona 13,60 m editables |
| E3-2 | Como transportista, quiero publicar un viaje previsto o en curso con paradas propias y carga que ya llevo | Must | Se crean `trips`, `trip_stops` y `trip_loads` (propias); `trip_legs` refleja la capacidad libre |
| E3-3 | Como transportista, quiero guardar rutas habituales y republicarlas | Should | Publicar desde una ruta guardada en menos de 30 segundos |
| E4-1 | Como cargador, quiero describir mi mercancía con tipo de palé, cantidad, medidas y peso | Must | Totales de posiciones, kg y m³ calculados; avisos si excede un tráiler |
| E4-2 | Como cargador, quiero indicar ventanas de recogida y entrega y un precio orientativo | Must | Ventanas como `tstzrange`; precio opcional |
| E5-1 | Como operador, quiero ver todos los viajes y mercancías abiertos en una lista y un mapa | Must | Backoffice Vue con filtros por corredor y fecha |
| E5-2 | Como operador, quiero crear una coincidencia manual y proponerla a ambas partes | Must | `matches.origin = 'manual'`; ambas partes reciben aviso |
| E5-3 | Como operador, quiero verificar empresas y documentos | Must | Cambio de estado auditado en `audit_log` |
| INF-1 | Como responsable técnico, quiero la infraestructura base en AWS descrita con CDK en Java (red, RDS con PostGIS, ECS Fargate, Cognito, S3, CloudFront) | Must | Entorno de pruebas levantado desde cero con un comando; secretos en Secrets Manager |
| INF-2 | Como responsable técnico, quiero un pipeline que pruebe y despliegue backend y webs en cada merge | Must | GitHub Actions: tests con Testcontainers, imagen en ECR, despliegue en ECS y webs en S3 + CloudFront |
| INF-3 | Como desarrollador, quiero el esqueleto del monolito modular Spring Boot y las apps Vue con cliente generado desde OpenAPI | Must | Login con Cognito funcionando de punta a punta en web y app Capacitor; Flyway aplica V1 |

### Fase 3 · Matching y mapas

| ID | Historia | Prioridad | Criterio de aceptación |
|---|---|---|---|
| E6-1 | Como transportista, quiero que mi viaje se trace con una ruta apta para camión | Must | Amazon Location Service en modo camión (peso, altura, ejes); `trips.route` guardada simplificada |
| E6-2 | Como sistema, quiero recalcular la capacidad libre de cada tramo cuando cambian paradas o cargas | Must | `TripCapacityService` regenera `trip_legs`; test con el ejemplo Albacete–Córdoba–Sevilla–Cádiz (12 / 8 / 12) |
| E6-3 | Como sistema, quiero impedir que dos reservas ocupen el mismo hueco | Must | `confirm_booking` con bloqueo de fila; test de concurrencia con dos confirmaciones simultáneas |
| E7-1 | Como cargador, quiero ver viajes compatibles con mi mercancía ordenados por idoneidad | Must | Prefiltro PostGIS + desvío HERE de los mejores candidatos; respuesta en pocos segundos |
| E7-2 | Como transportista, quiero ver en el mapa las cargas compatibles con mi ruta y su desvío | Must | Mapa de oportunidades con km y minutos extra por carga |
| E7-3 | Como usuario, quiero recibir un aviso cuando aparece una coincidencia nueva | Should | Notificación push y email; sin duplicados por la misma pareja |
| E7-4 | Como operador, quiero revisar y descartar coincidencias automáticas antes de que salgan | Should | Modo «revisión previa» activable durante el piloto |

### Fase 4 · Precio y contratación

| ID | Historia | Prioridad | Criterio de aceptación |
|---|---|---|---|
| E8-1 | Como usuario, quiero un precio recomendado de aprovechamiento con su explicación | Must | `price_estimates` guarda entradas y versión de fórmula; la pantalla muestra km extra, peajes y espacio |
| E8-2 | Como usuario, quiero editar el precio y contraofertar hasta llegar a un acuerdo | Must | `offers` con caducidad; solo una oferta pendiente por coincidencia |
| E8-3 | Como cargador, quiero ver el precio de referencia de un dedicado solo si hay datos fiables | Could | Se oculta si no hay datos; nunca se inventa un descuento |
| E9-1 | Como transportista, quiero conectar mi cuenta bancaria para cobrar | Must | Onboarding Stripe Connect Express; no se acepta oferta sin cuenta activa |
| E9-2 | Como cargador, quiero pagar al aceptar y que el transportista cobre al entregar | Must | Cobro al confirmar; transferencia al cerrar la entrega; comisión descontada; webhooks idempotentes |
| E9-3 | Como usuario, quiero aceptar las condiciones de la operación de forma expresa | Must | `bookings.terms_version` guardada con fecha y usuario. Hecho como aceptación expresa por persona de las condiciones de uso y la privacidad vigentes (`legal_acceptances`); falta el contrato por operación de E0-4 |
| E9-4 | Como usuario, quiero cancelar una reserva con reglas claras | Should | Política de cancelación aplicada al reembolso |
| E10-1 | Como usuario, quiero chatear con la otra parte desde la coincidencia | Must | WebSocket (STOMP) en Spring; mensajes ligados a `conversations`; el teléfono se muestra solo tras reservar |
| E10-2 | Como usuario, quiero recibir avisos de cada cambio de estado | Must | Push (FCM) y email (SES) para oferta, reserva, recogida, entrega e incidencia |

### Fase 5 · GPS y piloto

| ID | Historia | Prioridad | Criterio de aceptación |
|---|---|---|---|
| E11-1 | Como conductor, quiero activar el seguimiento solo durante la operación y saber cuándo está activo | Must | Consentimiento explícito; sesión empieza en la recogida y termina en la entrega; indicador visible |
| E11-2 | Como cargador, quiero ver dónde está mi mercancía mientras viaja | Must | Posición en mapa con hora de última actualización; no visible fuera de la sesión |
| E11-3 | Como conductor, quiero marcar recogida y entrega con fotos, firma y observaciones | Must | `delivery_proofs` con ubicación; funciona sin cobertura y sincroniza después |
| E11-4 | Como usuario, quiero abrir una incidencia que bloquee el pago hasta resolverla | Must | Incidencia abierta retiene la transferencia; el operador la resuelve |
| E11-5 | Como usuario, quiero valorar a la otra parte tras la entrega | Should | Valoración 1–5 visible en el perfil de empresa |
| E11-6 | Como sistema, quiero borrar las posiciones GPS al cumplir el plazo de retención | Must | Tarea programada; plazo fijado con el abogado (ajuste del backoffice, 30 días por defecto) |
| E12-1 | Como socios, queremos medir el piloto: viajes publicados, coincidencias, tasa de cierre, precio medio y tiempo hasta casar | Must | Panel en el backoffice con datos del corredor piloto |
| E12-2 | Como socios, queremos recoger opinión de cada operación | Should | Encuesta corta tras la entrega |

**Fuera del MVP** (ya preparado en el modelo): ADR, frigorífico, otros vehículos, tacógrafo, eCMR, multi-parada optimizada, IA y países europeos.

