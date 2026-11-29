# Visión y alcance del MVP

## Qué es

Una plataforma B2B que vende **la capacidad libre de un tráiler que ya va a hacer un viaje**, no
cargas sueltas. El transportista publica su viaje (previsto o en curso) y la plataforma calcula
su capacidad libre **por tramo** (palés, kg y m³), porque cambia con cada recogida y entrega. El
cargador publica su mercancía paletizada y la plataforma propone viajes compatibles con un
**precio de aprovechamiento** editable y negociable. La operación se contrata, se paga y se
sigue dentro de la plataforma.

**Usuarios**: conductores autónomos y pequeñas flotas (oferta), cargadores con envíos de 2 a 8
palés (demanda) y el operador de la plataforma (backoffice).

## Alcance del MVP

- España, transporte por carretera, tráiler de lona, mercancía general paletizada.
- Viajes previstos y en curso, con paradas propias y carga que ya lleva el transportista.
- Matching por tramos (palés, kg y m³) con desvío máximo.
- Precio recomendado editable y negociable, con su desglose.
- Chat, contratación con pago retenido hasta la entrega y GPS solo durante la operación.

**Fuera del MVP, sin cerrar la puerta**: ADR, frigorífico, otros vehículos, tacógrafo, eCMR,
multi-parada optimizada, IA y otros países. Los campos `vehicle_type`, `goods_category` y
`country_code` existen desde el principio para que ampliar no obligue a rehacer tablas.

## Cómo se va a construir

El [backlog](backlog.md) tiene seis fases (0 a 5). El **piloto manual en un corredor arranca en
la fase 0** y corre en paralelo al prototipo y a la base funcional, para validar liquidez y
precio antes de construir el motor automático. El **backoffice va primero**: el operador tiene
que poder crear coincidencias y reservas a mano antes de que exista el matching automático.

## Riesgos que condicionan el producto

Resumen del [análisis de viabilidad](analisis-viabilidad.md):

- **Liquidez**: casar huecos parciales exige coincidir en corredor, fecha y tramo. Por eso se
  concentra el piloto en uno o dos corredores con oferta y demanda ancla.
- **Figura legal**: intermediar en la contratación de transporte exige autorización de operador
  (art. 119 LOTT). Contratar, fijar precio y cobrar en la app acercan la plataforma a esa
  figura; el modelo de datos es neutro hasta que se decida (ver
  [decisiones abiertas](decisiones-abiertas.md)).
- **Competencia real del precio**: el grupaje y las redes de palé, no un camión dedicado.
- **Desintermediación**: el pago en la app con garantía y el pago rápido al transportista son
  la principal defensa.

## Documentos relacionados

- [Modelo de datos](modelo-de-datos.md) y [esquema borrador](schema_borrador.sql)
- [Backlog por fases](backlog.md)
- [Decisiones abiertas](decisiones-abiertas.md)
- [Diseño de la interfaz](diseno-ui.md)
- [Análisis de viabilidad completo](analisis-viabilidad.md)
