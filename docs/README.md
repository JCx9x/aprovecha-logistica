# Documentación

Punto de entrada para personas y agentes. Las reglas comunes para agentes están en
[`AGENTS.md`](../AGENTS.md) (Claude Code las carga desde [`CLAUDE.md`](../CLAUDE.md)).

## Técnica

| Documento | Contenido |
| --- | --- |
| [arquitectura.md](arquitectura.md) | Visión general, stack, módulos, seguridad y configuración |
| [backend.md](backend.md) | Estructura y convenciones Java/Spring, tests |
| [api.md](api.md) | Endpoints REST implementados y formatos comunes |
| [avisos.md](avisos.md) | Chat por coincidencia (STOMP) y avisos por bandeja, email (SMTP/Mailpit) y push (FCM) |
| [pagos.md](pagos.md) | Cobro con Stripe Connect (modo de pruebas): modelo, comisión, claves y Stripe CLI en local |
| [autenticacion.md](autenticacion.md) | Cognito (y Keycloak en desarrollo): cómo se valida el token, permisos por empresa, crear el user pool y probar |
| [base-de-datos.md](base-de-datos.md) | Migraciones Flyway, unidades, PostGIS y conceptos clave |
| [frontend.md](frontend.md) | Estructura y convenciones Vue |
| [diseno/](diseno/README.md) | Maquetas de Stitch de las pantallas del MVP |
| [movil.md](movil.md) | App del conductor con Capacitor: permisos nativos y qué hace falta para compilar Android e iOS |
| [flujo-de-trabajo.md](flujo-de-trabajo.md) | Ramas, commits, PR y cómo mantener esta documentación |

## Producto

| Documento | Contenido |
| --- | --- |
| [producto/vision-y-alcance.md](producto/vision-y-alcance.md) | Qué es la plataforma, alcance del MVP y riesgos |
| [producto/modelo-de-datos.md](producto/modelo-de-datos.md) | Entidades, estados, diagrama ER, capacidad por tramos y matching |
| [producto/schema_borrador.sql](producto/schema_borrador.sql) | Esquema SQL borrador (27 tablas, PostgreSQL 16 + PostGIS) |
| [producto/backlog.md](producto/backlog.md) | Epics e historias por fases con prioridad MoSCoW |
| [producto/decisiones-abiertas.md](producto/decisiones-abiertas.md) | Decisiones pendientes y propuesta por defecto |
| [producto/diseno-ui.md](producto/diseno-ui.md) | Principios visuales, paleta y pantallas |
| [producto/analisis-viabilidad.md](producto/analisis-viabilidad.md) | Mercado, competencia, modelo de negocio, marco legal y riesgos |
