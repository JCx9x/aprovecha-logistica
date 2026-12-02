# Decisiones abiertas

> Fuente: documento "Modelo de datos y backlog del MVP" (noviembre de 2026). Esta es la copia versionada en el repositorio; si cambia, se actualiza aquí en un PR.

Decisiones de negocio y técnicas que afectan al modelo y todavía no están cerradas. Cuando se cierre una, anótala aquí con la fecha y lo decidido.

| Decisión | Quién | Por qué afecta al modelo | Propuesta por defecto |
|---|---|---|---|
| Figura legal (intermediario, agencia u operador) | Socio + abogado | Cambia quién firma el contrato con el cargador y quién factura | Modelo neutro: `bookings` admite las tres; se fija en fase 0 |
| Quién custodia el dinero entre el cobro y la entrega | Socio + abogado | Retener fondos de terceros puede requerir licencia de pagos; Stripe Connect lo cubre según el tipo de cuenta | Stripe Connect Express con *separate charges and transfers*: implementado solo en modo de pruebas ([pagos.md](../pagos.md)); el backend no arranca con claves `live` hasta validarlo |
| Unidad de capacidad | JC + socio | Posiciones de suelo vs metros lineales vs palés apilados | Posiciones de europalé + kg + m³, sin doble apilado |
| Plazo de retención del GPS | Abogado | Define `purge_after` y la política de privacidad | Borrado automático a los 30 días del fin del seguimiento; el operador cambia el plazo en los ajustes del backoffice (1–365 días). Falta que el abogado fije el valor |
| Parámetros del precio recomendado | Socio | Fórmula `coste-v1` en `price_estimates` (ver [api.md](../api.md#precio-recomendado-e8-1)) | 1,79 €/km, factor de carretera 1,25, 15 € por parada, 10 % de margen y 50 € de mínimo (coste por km, margen y mínimo se cambian en los ajustes del backoffice); calibrarlos con las tarifas de grupaje del corredor piloto |
| Comisión de la plataforma | Socio | Campo `platform_fee_cents`; afecta al precio mostrado | Porcentaje fijo sobre el precio pactado, a cargo del transportista (se descuenta de lo que recibe). Ajuste del operador en el backoffice: 5 % por defecto (las bolsas de carga digitales cobran entre un 5 y un 10 %); 0 para no cobrar los primeros meses |
| Una mercancía en varios viajes | JC | Hoy `bookings.shipment_id` es único entre las reservas no canceladas | No en el MVP; quitar el índice único si el piloto lo pide |
| Política de cancelación | Socio + abogado | Penalización guardada en `bookings.cancellation_fee_cents`; va en las condiciones generales | Transportista: el cargador recupera todo. Cargador: gratis hasta 24 h antes de la recogida; después pierde el 20 % del precio, que cobra el transportista (ajustes del operador en el backoffice). Falta penalizar al transportista que cancela tarde |
| Texto de las condiciones de uso y de la política de privacidad | Abogado | Versionado en `legal_documents`; cada versión nueva obliga a aceptarla otra vez | Textos provisionales `borrador-2026-11` (V12). El texto definitivo se publica en el backoffice («Condiciones legales») sin desplegar. Falta decidir cuánto se conservan las aceptaciones y si las de un conductor invitado necesitan algo más |
| Proveedor de rutas y región AWS | JC | Calidad de las restricciones de camión en España y dónde viven los datos | Amazon Location en una región UE; HERE directo si la prueba de rutas falla |
| Plugin de GPS en segundo plano para Capacitor | JC | Fiabilidad del seguimiento con la app cerrada o la pantalla apagada | Integrado el gratuito (`@capacitor-community/background-geolocation`) tras `mobile/src/native/tracking.ts`; probarlo frente a uno comercial en la fase 1 con un móvil Android y un iPhone |
| Identificador de la app móvil | JC + socio | El identificador (`es.juncan.conductor`) no se puede cambiar tras publicar en las tiendas | En `mobile/capacitor.config.ts`; confirmarlo con el dominio definitivo antes de la primera publicación |

## Decisiones cerradas

| Fecha | Decisión | Lo decidido |
|---|---|---|
| 2026-12-01 | Plazo de reclamación tras la entrega | Se transfiere al transportista 24 h después de la entrega (ajuste `payoutDelayHours`); una incidencia abierta en ese plazo retiene el pago. La comisión, la cancelación y los parámetros del precio también son ajustes del operador |
| 2026-11-29 | Nombre de la plataforma y de la app | **JunCan** (app del conductor: «JunCan Conductor», identificador `es.juncan.conductor`). El repositorio mantiene el nombre `aprovecha-logistica` |

**Siguientes pasos:** revisar el modelo y el backlog con el socio, cerrar la figura legal y el corredor piloto (E0-1 y E0-2), y empezar el prototipo de la fase 1 sobre estas entidades.
