# Pagos con Stripe Connect (E9-1, E9-2, E9-4, E11-4)

> **Solo modo de pruebas.** Hasta que el abogado valide la figura legal (intermediario, posible
> autorización de agencia de transporte; ver [producto/decisiones-abiertas.md](producto/decisiones-abiertas.md)),
> el backend **rechaza arrancar con una clave `live`** (`sk_live_…`). No lo cambies sin esa validación.

## Modelo

La plataforma **nunca custodia el dinero**: lo retiene Stripe. Se usa Stripe Connect con cuentas
**Express** para los transportistas y el modelo *separate charges and transfers*:

```
Cargador ──paga el precio──▶ Stripe (saldo de la plataforma, retenido)
                                  │  prueba de entrega (reserva → delivered)
                                  ▼
                 transferencia = precio − comisión ──▶ cuenta Express del transportista ──▶ su banco
                 la comisión se queda en el saldo de la plataforma
```

- **Por qué no un cargo con `application_fee`**: un cargo *destination* transfiere al momento y
  una autorización de tarjeta caduca a los pocos días, así que ninguno retiene hasta la entrega.
  Con cargos y transferencias separados, la comisión es lo que no se transfiere (el efecto es el
  mismo que un `application_fee`).
- La transferencia se vincula al cargo (`source_transaction`) y se agrupa por reserva
  (`transfer_group` = id de la reserva), así no depende del saldo disponible y se puede seguir en
  el panel de Stripe.
- Las comisiones de Stripe por el cobro las paga la plataforma (salen de su comisión).
- Stripe verifica la identidad y la cuenta bancaria del transportista (KYC) en su alta alojada.

## Flujo

1. **Alta del transportista (E9-1).** En «Empresas y vehículos», tarjeta «Cuenta de cobros»:
   «Activar cobros con Stripe» crea la cuenta Express (`POST …/payout-account/onboarding-link`)
   y lleva al alta de Stripe. Al volver (`/empresas?stripe=return`) la web consulta el estado; si
   el enlace caducó (`?stripe=refresh`) pide otro. La cuenta está **activa** cuando Stripe habilita
   las transferencias (`capabilities.transfers = active`) y los pagos a su banco (`payouts_enabled`).
2. **Aceptar una oferta.** Con los pagos activos, si el transportista no tiene la cuenta activa,
   aceptar responde `422` (criterio de E9-1). Sin claves de Stripe no se exige nada.
3. **Pago del cargador (E9-2).** En «Operación en curso», el cargador pulsa «Pagar» y va a
   Stripe Checkout (`POST …/bookings/{id}/payment/checkout`). La sesión dura 30 minutos y se
   reutiliza si vuelve a pulsar. Al pagar, el webhook `checkout.session.completed` deja el pago
   en `held` y la reserva en `paid`. La recogida no espera al pago (se admite desde `confirmed`).
4. **Entrega.** Cuando la reserva pasa a `delivered` (prueba de entrega, E11-3), el módulo
   `payments` escucha `BookingStatusChanged` tras el commit y **programa** la transferencia para
   dentro del retraso configurado (`payments.release_after`; 24 h por defecto, ajuste
   `payoutDelayHours` del operador), para dar margen a abrir una incidencia. Con 0 horas se
   transfiere en el momento. `PaymentReleaseScheduler` mira cada 5 minutos
   (`PAYOUT_RELEASE_CHECK_INTERVAL`) los pagos que ya tocan y crea la transferencia: el pago queda
   `released`. Cada pago se intenta una vez (`release_after` vuelve a `null`); si Stripe falla, la
   entrega no se deshace: el pago sigue `held` con el motivo en `failureReason` y el operador lo
   reintenta con `POST /api/operator/bookings/{id}/payment/release` (sin esperar al retraso).

Estados del pago (`payment_status`): `pending → held → released`, con `failed` (se puede volver
a pagar) y `refunded` (reembolsado al cargador por cancelación o incidencia, o reembolso total
desde el panel de Stripe con el webhook `charge.refunded`; lo devuelto está en `refunded_cents`).

## Incidencias (E11-4)

Cualquiera de las dos partes abre una incidencia desde «Operación en curso» (tipo y descripción)
mientras la reserva no esté cancelada ni cerrada. No cambia el estado de la reserva (un retraso no
impide entregar; el estado `incident` del enum no se usa), pero **retiene la transferencia**:

- Si al cumplirse el retraso tras la entrega hay una incidencia abierta, no se transfiere; el pago sigue
  `held` con «Transferencia retenida: hay una incidencia abierta» y `blockedByIncident = true`. El
  reintento manual del operador tampoco transfiere.
- El operador la resuelve en «Incidencias» (`/operador/incidencias`) con una explicación y una
  decisión:
  - **Se paga al transportista** (`release`): si no quedan otras abiertas y la reserva ya está
    entregada y ya pasó el retraso, se transfiere en ese momento; si no, cuando toque.
  - **Se reembolsa al cargador** (`refund`): reembolso del importe completo y el pago queda
    `refunded`; aunque después se entregue, no se transfiere. Si el dinero ya se había transferido,
    la API responde `422` (habría que revertir la transferencia a mano desde Stripe).

## Cancelación (E9-4)

Solo antes de la recogida (`confirmed` o `paid`); después, se abre una incidencia. Política:

| Quién cancela | Cuándo | Cargador recibe | Transportista recibe |
| --- | --- | --- | --- |
| Transportista | Siempre | Todo lo pagado | Nada |
| Cargador | Hasta `BOOKING_FREE_CANCELLATION_HOURS` (24) antes del inicio de la ventana de recogida | Todo lo pagado | Nada |
| Cargador | Más tarde | El precio menos la penalización | La penalización: `BOOKING_LATE_CANCELLATION_FEE_PERCENT` (20 %) del precio |

- La penalización se calcula y se guarda en la reserva al cancelar
  (`bookings.cancellation_fee_cents`); la plataforma no cobra comisión sobre ella.
- Tras el commit se hace el reembolso parcial o total del cobro (`refund` con idempotencia por
  pago) y, si hay penalización, la transferencia al transportista con `source_transaction` (un
  pago tiene como mucho una transferencia). Si el cargador aún no había pagado, se cierra la sesión
  de Checkout para que ya no pueda pagar; si aun así llega el pago, se le devuelve con la misma
  regla.
- Si Stripe falla, la cancelación no se deshace: el motivo queda en `failureReason` y el operador
  reintenta con `POST /api/operator/bookings/{id}/payment/refund`, que solo hace lo que falta
  (reembolso, penalización o los dos).

## Comisión

`BOOKING_FEE_PERCENT` (por defecto **5**, admite decimales como `6.5`) es el porcentaje del precio
pactado que se queda la plataforma, **a cargo del transportista**: el cargador paga el precio y el
transportista recibe el precio menos la comisión. Se calcula y se guarda en cada reserva al
aceptar la oferta (`bookings.platform_fee_cents`, redondeado al céntimo), así que cambiarlo solo
afecta a las reservas nuevas. Con `BOOKING_FEE_PERCENT=0` no hay comisión (p. ej. los primeros
meses para atraer oferta).

## Configuración

| Variable | Propiedad | Qué es |
| --- | --- | --- |
| `STRIPE_SECRET_KEY` | `juncan.payments.stripe.secret-key` | Clave secreta de **pruebas** (`sk_test_…`). Vacía = pagos desactivados |
| `STRIPE_WEBHOOK_SECRET` | `juncan.payments.stripe.webhook-secret` | Secreto de firma (`whsec_…`). Varios separados por comas (endpoint de la cuenta y de Connect) |
| `APP_WEB_URL` | `juncan.payments.web-base-url` | URL de la web a la que vuelve Stripe (por defecto `http://localhost:5173`) |
| `BOOKING_FEE_PERCENT` | `juncan.bookings.platform-fee-percent` | Comisión en % (por defecto 5) |
| `BOOKING_FREE_CANCELLATION_HOURS` | `juncan.bookings.cancellation.free-hours` | Horas antes de la recogida hasta las que el cargador cancela gratis (por defecto 24) |
| `BOOKING_LATE_CANCELLATION_FEE_PERCENT` | `juncan.bookings.cancellation.late-fee-percent` | Penalización de una cancelación tardía del cargador, en % del precio (por defecto 20; de 0 a 100) |

**Sin `STRIPE_SECRET_KEY` la aplicación funciona como antes**: las reservas se crean sin cobro,
no se pide cuenta al transportista, la web dice que el pago «todavía no está disponible» y el
webhook responde `404`. Nunca subas las claves al repositorio (regla 7 de `AGENTS.md`).

## Probar en local con claves de prueba

1. Crea una cuenta en [Stripe](https://dashboard.stripe.com/register) (no hace falta tener la
   sociedad constituida para el modo de pruebas) y, en modo de pruebas, activa **Connect**
   (Connect → Empezar, como plataforma o *marketplace*). Sin activar Connect, crear cuentas
   Express falla con un `502`.
2. Copia la clave secreta de pruebas (Desarrolladores → Claves de API, `sk_test_…`).
3. Instala el [Stripe CLI](https://docs.stripe.com/stripe-cli) y reenvía los webhooks, los de tu
   cuenta y los de las cuentas conectadas, al backend:

   ```bash
   stripe login
   stripe listen \
     --forward-to localhost:8080/api/public/stripe/webhook \
     --forward-connect-to localhost:8080/api/public/stripe/webhook
   ```

   El CLI imprime un secreto `whsec_…` (el mismo para los dos reenvíos).
4. Arranca el backend con las claves (no las escribas en ficheros del repositorio):

   ```bash
   cd juncan
   STRIPE_SECRET_KEY=sk_test_… STRIPE_WEBHOOK_SECRET=whsec_… \
     ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
   ```

   Con Docker Compose, exporta las mismas variables antes de `docker compose up`: el servicio
   `backend` las recoge del entorno. El backend del compose escucha en `localhost:8081`, así que
   usa ese puerto en `stripe listen`.
5. En la web: crea un transportista, «Activar cobros con Stripe» y completa el alta con los
   [datos de prueba de Stripe](https://docs.stripe.com/connect/testing) (código SMS `000 000`,
   IBAN de pruebas `ES0700120345030000067890`, documento «Use test document»…).
6. Publica viaje y mercancía, negocia y acepta. Como cargador, en «Operación en curso» pulsa
   «Pagar» y usa la tarjeta `4242 4242 4242 4242` (cualquier fecha futura y CVC). Al volver, la
   reserva pasa a «Pagada».
7. Registra la recogida y la entrega desde la app del conductor: en el panel de Stripe verás la
   transferencia a la cuenta conectada por el precio menos la comisión.

Si el webhook no llega (sin `stripe listen`), la web consulta a Stripe al abrir la reserva y al
volver del alta, así que el estado se pone al día igualmente; la transferencia tras la entrega
no depende del webhook.

## Código

- Módulo `juncan/src/main/java/logistica/juncan/payments/`:
  - `StripeSettings`: configuración y bloqueo de claves `live`.
  - `StripeApi` (interfaz) y `StripeSdkApi` (SDK oficial `stripe-java`): las únicas llamadas a
    Stripe. Los tests sustituyen `StripeApi` por un mock.
  - `PayoutAccountService`: cuenta Express (E9-1) y `requireReadyToBeBooked`, que llama
    `OfferService.accept`.
  - `PaymentService`: Checkout, estados del pago, transferencia y reembolso;
    `PaymentReleaseListener` escucha tras el commit `BookingStatusChanged` (`delivered` →
    transferir, `cancelled` → reembolsar) e `IncidentResolved` (y, antes del commit, rechaza un
    reembolso de un pago ya transferido).
  - Las incidencias y la política de cancelación viven en el módulo `bookings`
    (`IncidentService`, `CancellationPolicy`); `payments` pregunta a `IncidentService` si hay una
    incidencia que retiene el pago.
  - `StripeWebhookController` (`POST /api/public/stripe/webhook`, sin JWT), `StripeWebhookParser`
    (verifica `Stripe-Signature`) y `StripeWebhookService` (idempotencia con
    `stripe_webhook_events`).
- Tablas (migración `V5`): `stripe_accounts`, columnas nuevas de `payments` y
  `stripe_webhook_events`; `V7` añade los reembolsos, la cancelación y las columnas de
  `incidents`. Ver [base-de-datos.md](base-de-datos.md).
- Web: `frontend/src/api/payments.ts`, `components/PayoutAccountCard.vue` (en «Empresas y
  vehículos»), `components/PaymentCard.vue`, `IncidentsCard.vue` y `CancellationCard.vue` (en
  «Operación en curso») y `views/IncidentReviewView.vue` (operador).

## Pendiente

- Validación legal antes de pasar a `live` (y facturación de la comisión con IVA).
- Plazo de reclamación tras la entrega: hoy se transfiere al registrar la entrega, así que una
  incidencia abierta después ya no retiene nada (ver [producto/decisiones-abiertas.md](producto/decisiones-abiertas.md)).
- Reembolso parcial al resolver una incidencia (hoy es todo o nada) y adjuntos en las incidencias.
- Avisos al abrir y resolver una incidencia (E10-2).
- Permisos por rol dentro de la empresa (hoy cualquier miembro puede abrir el alta o pagar).
