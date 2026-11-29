# Análisis de viabilidad: plataforma de aprovechamiento logístico

> Fuente: documento "Análisis de viabilidad" (24 de noviembre de 2026). Copia de referencia; las cifras y fuentes son de esa fecha.

## Resumen ejecutivo

**Veredicto: viable como nicho, con riesgo alto de liquidez y una decisión legal pendiente que condiciona el producto.** Recomiendo seguir, pero validando demanda, precio y figura legal con un piloto manual antes de construir el motor completo.

1. **Hay mercado, pero el nicho es más estrecho de lo que parece.** El sector factura 17.870 M€ y tiene 61.716 empresas de pesado, pero el vacío que mide Eurostat (25,8 % de los km nacionales en la UE) es sobre todo camión completo de retorno. Los huecos parciales compiten con el grupaje y las redes de palé, no con un camión dedicado.
2. **La diferenciación es real pero copiable.** La capacidad por tramos en viajes en marcha no la ofrecen las bolsas (Timocom, Wtransnet, Trans.eu), pero estas tienen la base de usuarios y ya venden pagos garantizados. Ontruck probó una tesis muy parecida en España desde 2016 y conviene saber qué aprendió.
3. **La liquidez es el riesgo principal.** Casar huecos parciales exige coincidir en corredor, fecha y tramo. Convoy levantó más de 1.000 millones de dólares y cerró en 2023: la tecnología no basta sin clientes recurrentes.
4. **La figura legal no es un detalle.** Intermediar en la contratación exige autorización de operador de transporte (art. 119 LOTT), y el operador contrata en nombre propio y responde como porteador. Precio, contratación y pago en la app acercan la plataforma a esa figura.
5. **El plan valida tarde lo más arriesgado.** El piloto llega en el mes 4–8. Con comisión del 10 % sobre 280 €, cubrir un equipo mínimo exige unas 70 operaciones diarias, así que precio y volumen deben probarse primero.

**Próximos pasos:** piloto manual en un corredor en el mes 1–2, revisión jurídica en la fase 0, tarifas reales de grupaje y MVP recortado (secciones 7 y 9).

## 1. Qué propone la presentación

La idea es vender la capacidad libre de un tráiler que ya va a hacer un viaje, no publicar cargas sueltas. El transportista publica su viaje (previsto o en curso), el cliente publica su mercancía y la plataforma cruza ambos, propone un precio y permite contratar, seguir y cerrar la operación.

- **Diferencial declarado:** capacidad visual (palés, peso, volumen) calculada por tramos, porque cambia con cada recogida y entrega; y un precio de aprovechamiento editable (ejemplo ficticio: 280 € frente a 450 € de un camión dedicado).
- **MVP:** España, carretera, tráiler de lona, mercancía general paletizada, viajes previstos y en curso, matching por tramos, precio recomendado, chat, contratación y GPS solo durante la operación.
- **Fuera del MVP:** otras categorías (ADR, frío), tacógrafo, IA, Europa, telemática, eCMR y multi-parada compleja.
- **Plan:** seis fases (0 a 5) que suman entre 18 y 33 semanas, es decir, de 4 a 8 meses.
- **Primer entregable acordado con el socio:** prototipo navegable, modelo de datos y backlog priorizado. Quedan abiertos el stack, el routing para camiones, los pagos y la propiedad del código y las cuentas.

La presentación ya identifica bien los riesgos (capacidad real, datos de ruta, liquidez, responsabilidad legal, GPS y pagos). Lo que falta es un análisis de mercado, de competencia, de modelo de ingresos y de cómo arrancar el marketplace, que es lo que cubre este documento.

## 2. Mercado en España

El mercado es grande y está muy atomizado, lo que favorece la idea; pero el problema que la presentación ataca (huecos parciales en viajes ya cargados) es más pequeño y más disputado que el de los kilómetros en vacío.

| Indicador | Dato | Año | Fuente |
|---|---|---|---|
| Facturación del transporte de mercancías por carretera | 17.870 M€ (+2,4 %) | 2024 | [trans.info, citando DBK](https://trans.info/es/transporte-por-carretera-414502) |
| Actividad por carretera | 272.600 M tkm (+0,4 %), 1.700 M t | 2025 | [Upply](https://market-insights.upply.com/en/spain-2025-review-of-land-freight-transport) |
| Cuota de la carretera en el transporte terrestre | ≈ 96 % de las tkm | 2025 | [trans.info](https://trans.info/es/espana-pierde-miles-de-transportistas-498338) |
| Empresas activas de transporte de mercancías | 152.871 (−2,3 % anual) | inicio 2026 | [trans.info](https://trans.info/es/espana-pierde-miles-de-transportistas-498338) |
| Empresas con autorización de pesado | 61.716 (−4,3 % anual) | inicio 2026 | [trans.info](https://trans.info/es/espana-pierde-miles-de-transportistas-498338) |
| Déficit de conductores | ≈ 30.000; edad media ≈ 55 años | 2026 | [trans.info](https://trans.info/es/espana-pierde-miles-de-transportistas-498338) |
| Coste unitario de un articulado de carga general | 1,52 €/km en vacío; 1,79 €/km en carga | T1 2026 | [trans.info, Observatorio de Costes](https://trans.info/es/costes-al-alza-y-caida-de-la-actividad-en-el-transporte-por-carretera-en-espana-en-el-primer-trimestre-de-2026-486232) |
| Coste anual de explotación de un articulado | 182.809 € (+17,6 %); gasóleo = 36,2 % del coste | T1 2026 | [trans.info](https://trans.info/es/costes-al-alza-y-caida-de-la-actividad-en-el-transporte-por-carretera-en-espana-en-el-primer-trimestre-de-2026-486232) |
| Kilómetros en vacío en la UE | 21,6 % del total; 25,8 % en nacional; 12,6 % en internacional | 2024 | [Eurostat](https://ec.europa.eu/eurostat/statistics-explained/index.php?title=Road_freight_transport_by_journey_characteristics&stable=1) |

Lo que implican estos datos para la plataforma:

- **El vacío es sobre todo nacional y de retorno.** Una cuarta parte de los kilómetros nacionales se hace sin carga (media UE; el dato específico de España está en la tabla road_go_ta_tott de Eurostat y conviene sacarlo antes de la reunión). Ese vacío es un camión entero libre, no un hueco de 4 palés. Las bolsas de carga ya lo atacan.
- **El hueco parcial es otro mercado.** Los palés sueltos hoy se mueven por redes de paquetería industrial y grupaje (redes de palé como Palletways o Palibex, agencias de grupaje regionales). El competidor real del «280 €» no es un camión dedicado de 450 €, sino la tarifa de grupaje para 2 a 6 palés, que suele ser más baja. Esto hay que validarlo con tarifas reales.
- **Los costes suben y los márgenes se estrechan.** Con el coste anual +17,6 % y el gasóleo +42,6 % en el T1 2026, el transportista tiene incentivo para rellenar huecos, pero poco margen para aceptar precios de aprovechamiento muy bajos.
- **El sector se concentra.** Desaparecen más de 2.700 empresas de pesado al año. El usuario objetivo (autónomo y pequeña flota) disminuye y envejece, lo que pesa en la adopción de una app.
- **Dato que falta:** reparto de empresas por número de vehículos (DBK lo publica en su estudio de pago, tabla 12) y peso del grupaje en el mercado. Son las dos cifras que más cambian el tamaño real del nicho.

## 3. Competencia

Ningún competidor grande vende exactamente «capacidad por tramos en un viaje ya en marcha», pero tres familias de actores ya cubren las necesidades que hay debajo, y cualquiera de ellas puede copiar la vista de capacidad si funciona.

| Actor | Tipo | Cómo cobra | Escala declarada | Solapamiento |
|---|---|---|---|---|
| [Timocom](https://tuapppara.com/aplicaciones/comparativa-bolsas-carga-camiones/) | Bolsa de cargas europea | Cuota mensual, precio bajo presupuesto | > 156.000 usuarios, > 58.000 socios verificados | Alto en camión completo y retornos |
| [Wtransnet](https://tuapppara.com/aplicaciones/comparativa-bolsas-carga-camiones/) (grupo Alpega) | Bolsa de cargas con fuerte base en España | Suscripción por tarifa (autónomo, transportista); garantía de cobro con Coface | > 11.500 empresas asociadas | Alto: es la referencia del transportista español |
| [Trans.eu](https://hackceleration.com/es/labs/mejor/bolsa-de-cargas-transportistas) | Bolsa de cargas con pagos | 125 €/mes por transportista; SafePay con comisión de hasta 10 % si se usa | 25.000 transportistas verificados | Alto, y ya monetiza la garantía de pago |
| [Teleroute](https://tuapppara.com/aplicaciones/comparativa-bolsas-carga-camiones/) (grupo Alpega) | Bolsa de cargas | Suscripción | > 70.000 miembros | Medio |
| [Cargopedia](https://hackceleration.com/es/labs/mejor/bolsa-de-cargas-transportistas) | Bolsa de cargas low cost | Gratis o 60–115 € por 6–12 meses | 159.000 registrados, 25.000 activos semanales | Medio; marca el suelo de precio |
| [sennder](https://trans.info/es/el-fundador-de-sennder-tiene-motivos-para-estar-contento-completada-la-fusion-con-la-division-de-c-h-robinson-404778) | Transitario digital (camión completo) | Margen por viaje como operador | > 40.000 camiones; compró la española [Innroute](https://www.freightwaves.com/news/german-logistics-startup-sennder-acquires-spanish-rival-innroute) en 2019 y la división europea de C.H. Robinson en 2025 | Bajo en palés, alto en cargadores grandes |
| [Ontruck](https://www.alimarket.es/logistica/noticia_amp/225410/ontruck--una-nueva-bolsa-de-carga-para-mercancia-paletizada) | Plataforma digital de mercancía paletizada | Margen por envío como operador | Levantó ≈ 36 M€ y compró Briver a Wtransnet ([The Loadstar](https://theloadstar.com/digital-road-freight-platform-ontruck-buys-spanish-broker-briver)); estado actual sin verificar | Muy alto: es el antecedente español más parecido |
| Redes de palé y grupaje | Red física con hubs | Tarifa por palé y zona | Cobertura nacional consolidada | Muy alto: es la alternativa real del cliente |

**Dónde hay diferenciación de verdad.** La capacidad por tramos y el viaje «en curso» son nuevos frente a las bolsas, que publican ofertas estáticas de carga o de camión. La vista visual del tráiler es una mejora de interfaz, no una barrera: Wtransnet o Trans.eu podrían añadirla en meses.

**Dónde no la hay.** Chat, contratación, garantía de pago y seguimiento ya existen en Trans.eu y en los transitarios digitales. El precio recomendado tampoco es nuevo: los transitarios digitales cotizan al instante.

**Lección de Ontruck.** Ontruck arrancó en 2016 con palés en Madrid y Barcelona, en un radio de 150 km, prometiendo hasta un 50 % menos de precio ([Alimarket](https://www.alimarket.es/logistica/noticia_amp/225410/ontruck--una-nueva-bolsa-de-carga-para-mercancia-paletizada)). Es casi la misma tesis. Antes de la reunión conviene saber qué fue de ella y por qué, porque es el mejor dato disponible sobre este nicho en España.

## 4. Modelo de negocio y monetización

La presentación no dice cómo gana dinero la plataforma, y es la decisión que más condiciona el producto, el marco legal y la financiación. Hay cuatro opciones realistas:

| Modelo | Cómo funciona | A favor | En contra | Ejemplo |
|---|---|---|---|---|
| Comisión por operación | Se cobra un % del precio al contratar, al cargador, al transportista o a ambos | Alinea ingresos con valor; sin barrera de entrada | Ingresos pequeños por operación; riesgo de que las partes cierren fuera (desintermediación) | SafePay de Trans.eu (hasta 10 %) |
| Suscripción | Cuota mensual por usuario o empresa | Ingresos previsibles | Nadie paga una suscripción sin liquidez; compite con bolsas de 0–125 €/mes | Timocom, Wtransnet, Cargopedia |
| Operador con margen | La plataforma contrata en nombre propio con ambos lados y gana el diferencial | Margen mayor (Convoy rondaba 18 % bruto); controla calidad y precio | Exige autorización de operador, capital circulante y asume responsabilidad de porteador | sennder, Ontruck, Convoy |
| Software para flotas | Herramienta de planificación de capacidad que la flota usa con sus propios clientes | No depende de liquidez del marketplace | Otro producto, otro cliente | TMS ligeros |

**Orden de magnitud con comisión.** Supuestos ilustrativos, no datos: precio medio de 280 € (el ejemplo de la presentación), comisión del 10 %, coste de pasarela y gestión de pago de unos 5 € por operación y un equipo mínimo de 400.000 € al año.

```math
\text{Operaciones/año} = \frac{400.000}{280 \times 0{,}10 - 5} \approx 17.400
```

Son unas 70 operaciones contratadas cada día laborable, solo para cubrir el equipo. Con el 15 % bajan a unas 45 al día. La cifra no descarta el proyecto, pero deja claro que con comisión sobre envíos de 2 a 6 palés hace falta mucho volumen recurrente, y que el ticket medio importa más que el número de usuarios.

**Recomendación.** Para el piloto, comisión cobrada al cargador y gratis para el transportista, porque la oferta (transportistas) es el lado difícil de atraer y ya paga bolsas de carga. A medio plazo, la vía con más margen es actuar como operador para cargadores recurrentes, lo que obliga a decidir pronto la figura legal (sección 6). La suscripción solo tiene sentido cuando haya liquidez demostrada en algunas rutas.

## 5. Liquidez del marketplace y arranque del piloto

La liquidez es el riesgo número uno, y este modelo la necesita más que una bolsa de cargas: para casar un hueco parcial tienen que coincidir corredor, fecha, desvío aceptable, tipo de mercancía y capacidad en ese tramo. Cada filtro añadido divide las coincidencias posibles.

**Lo que enseña Convoy.** Convoy levantó más de 1.000 millones de dólares, llegó a 800 millones de ingresos brutos en 2021 con un margen bruto del 17,7–18,1 % y cerró en 2023 ([FreightWaves](https://www.freightwaves.com/news/death-from-overfunding-an-obituary-for-convoy)). Cuando dejó de subvencionar a los cargadores perdió volumen; la intermediación tiene pocos efectos de red y bajo coste de cambio, y los cargadores se van con quien sea más barato ([FreightWaves](https://www.freightwaves.com/news/convoy-shutdown-trucking-startup)). La tecnología no sustituyó a una base de clientes fiel.

**Cómo arrancar sin quemar dinero:**

1. **Empezar por la oferta que ya existe.** Fichar de 5 a 10 flotas pequeñas que hagan rutas regulares en 1 o 2 corredores (por ejemplo, el de la presentación, Levante–Andalucía). Sus viajes recurrentes dan capacidad predecible.
2. **Asegurar demanda ancla.** Cerrar con 3 a 5 cargadores con flujos recurrentes de 2 a 8 palés en esos corredores antes de lanzar. Un cargador recurrente vale más que cien cargas sueltas.
3. **Dar valor sin marketplace.** Que la vista de capacidad por tramos le sirva al transportista para planificar sus propias cargas aunque no haya coincidencias. Así tiene motivo para publicar viajes desde el primer día.
4. **Casar a mano al principio.** Durante el piloto, una persona de operaciones revisa coincidencias y llama a las partes. Se aprende qué reglas de matching y de precio funcionan antes de automatizarlas.
5. **Alimentar con fuentes externas.** Valorar importar viajes de las flotas desde su TMS u hoja de cálculo para no depender de que publiquen en la app.

**Indicadores del piloto (definir objetivo antes de empezar):**

| Indicador | Qué mide |
|---|---|
| % de viajes publicados con al menos una coincidencia válida | Densidad del corredor |
| % de coincidencias que acaban contratadas | Calidad del matching y del precio |
| Operaciones contratadas por semana y corredor | Tracción real |
| Precio contratado frente a tarifa de grupaje equivalente | Si el «precio de aprovechamiento» compite de verdad |
| % de clientes que repiten en 30 días | Retención y riesgo de desintermediación |
| Incidencias por cada 100 operaciones | Si la capacidad calculada coincide con la real |

## 6. Marco legal y responsabilidad

En España, quien intermedia en la contratación de transporte de mercancías necesita autorización de operador de transporte, y la figura que elija la plataforma decide su responsabilidad, su modelo de ingresos y su necesidad de capital. Esto tiene que revisarlo un abogado especializado antes de la fase 4; lo que sigue es una lectura de las normas, no asesoramiento legal.

**Lo que dice la LOTT (Ley 16/1987, texto modificado por la Ley 9/2013):**

- **Art. 119.1:** quien pretenda «intermediar en la contratación de transportes de mercancías por carretera» debe obtener una autorización de operador de transporte. La redacción es amplia y no exime expresamente a las plataformas digitales ([BOE, Ley 9/2013](https://www.boe.es/eli/es/l/2013/07/04/9)).
- **Art. 119.2:** la autorización exige requisitos análogos a los del transporte público de mercancías (establecimiento, honorabilidad, capacidad financiera y competencia profesional).
- **Art. 119.3:** el operador debe contratar en nombre propio con el cargador y con el transportista. Es decir, no puede limitarse a «poner en contacto» si actúa como operador.
- **Art. 22.1:** solo un transportista autorizado o un operador pueden contratar servicios de transporte como porteador ([LOTT consolidada](https://www.boe.es/buscar/pdf/1987/BOE-A-1987-17803-consolidado.pdf)).
- **Art. 140.2:** contratar como porteador o facturar en nombre propio transporte sin el título exigido es infracción muy grave.

**Las tres figuras posibles:**

| Figura | Qué hace la plataforma | Autorización | Responsabilidad | Encaje con el producto |
|---|---|---|---|---|
| Tablón o servicio de la sociedad de la información | Solo publica viajes y cargas; las partes contratan y facturan entre sí | Discutible: puede considerarse intermediación si cobra por operación | Mínima | Malo: el precio recomendado, la contratación y el pago en la app la acercan a intermediaria |
| Operador de transporte | Contrata en nombre propio con ambos lados y factura el servicio | Sí, autorización de operador | Responde ante el cargador como porteador (pérdidas, averías, retrasos) | Bueno: encaja con contratar, fijar precio y gestionar incidencias |
| Software para el transportista | El transportista vende su capacidad a sus clientes con la herramienta | No | Del transportista | Parcial: renuncia al marketplace |

**Otras obligaciones que afectan al MVP:**

- **Plazos de pago.** La Ley 13/2021 convirtió en infracción de la LOTT superar el plazo máximo legal de pago de 60 días de la Ley 3/2004 (arts. 140.40 y 141.26), con multas que pueden llegar a 30.000 € ([BOE, Ley 13/2021](https://boe.es/buscar/pdf/2021/BOE-A-2021-16029-consolidado.pdf)). Pagar rápido al transportista es también un argumento comercial.
- **Documento de control.** En España cada transporte público de mercancías debe llevar un documento de control con cargador, transportista, origen, destino y mercancía. Aunque el eCMR quede fuera, el MVP debería generar ese documento al contratar (a confirmar normativa vigente).
- **Responsabilidad por la mercancía.** La Ley 15/2009 de contrato de transporte terrestre fija la responsabilidad del porteador y un límite por kilo. No se ha revisado en este análisis; hay que comprobar límites y seguros (RC y mercancía) antes de operar.
- **Pagos.** Cobrar al cargador y retener el dinero para pagar al transportista es un servicio de pago regulado. Lo razonable es usar un proveedor autorizado de pagos para marketplaces en lugar de custodiar fondos propios.
- **GPS y RGPD.** La ubicación de un conductor identificado es un dato personal. Hace falta base jurídica (contrato), finalidad limitada a la operación, retención corta, información al conductor y, si el conductor es asalariado, respetar las garantías del art. 90 de la LOPDGDD. La decisión de la presentación de limitar el GPS a la operación va en la buena dirección.
- **Información fiscal de plataformas (DAC7).** Las plataformas que facilitan servicios entre terceros pueden tener obligación de informar a Hacienda de los ingresos de los vendedores. Hay que confirmar si aplica a este caso.

**Recomendación.** Diseñar desde el principio para operar como operador de transporte (o asociarse con uno que ya tenga autorización durante el piloto), en lugar de construir un «tablón» que luego haya que rehacer. La revisión jurídica debería estar en la fase 0, no en la 4.

## 7. Revisión crítica del MVP, la tecnología y los plazos

El plan construye todo el producto antes de probar si hay demanda: el piloto real llega en la fase 5, entre el mes 4 y el 8. Lo más arriesgado (liquidez y precio) se valida al final, y lo más seguro (registro, administración) al principio.

**Plazos.** Las fases suman 18–33 semanas sin contar la revisión jurídica, la búsqueda de cargadores ni la integración de pagos, que no aparecen en el plan. Con un equipo de 2–3 personas, 8 meses es más probable que 4. La propia presentación advierte que dependen del equipo y de los datos.

**Recortes que propongo para el primer MVP:**

| Elemento de la presentación | Propuesta | Por qué |
|---|---|---|
| Viajes en curso | Solo viajes previstos con al menos 24 h de antelación | Casar en tiempo real exige densidad que el piloto no tendrá |
| Negociación de precio | Precio propuesto + aceptar o una contraoferta | La negociación abierta alarga el cierre y complica el producto |
| Chat propio | Botón de llamada o WhatsApp con el contacto | El sector ya trabaja así; el chat no diferencia |
| GPS continuo | Estados manuales (recogido, en ruta, entregado) + enlace de ubicación opcional | Reduce trabajo, batería y riesgo de privacidad |
| Vista visual del tráiler en 2D | Mantener, pero calcular con metros lineales, número de palés y peso, con margen de seguridad | Validar ejes y distribución real es complejo; mejor reglas conservadoras |
| Precio de referencia «dedicado» | No mostrarlo hasta tener datos reales | Un comparativo inventado erosiona la confianza (la propia presentación lo advierte) |
| Pago en la app | Mantener, con proveedor de pagos para marketplaces | Evita que las partes cierren fuera y da garantía al transportista |

**Puntos técnicos a decidir con el socio:**

- **Capacidad por tramos.** Es el núcleo y es factible: un viaje se modela como una lista de paradas y cada tramo tiene capacidad restante (palés, metros lineales, kg). Hay que añadir una regla que la presentación no menciona: el orden de carga. Lo que se recoge en Córdoba y se entrega en Sevilla tiene que ser accesible; en lona, la carga lateral ayuda, pero debe ser un dato del vehículo.
- **Routing de camiones.** Un mapa de coches no vale. Opciones: APIs comerciales con perfil de camión (HERE, PTV, TomTom) o motores abiertos con perfil de pesados (GraphHopper, Valhalla). Para el MVP, una API comercial ahorra meses; hay que pedir precio por llamada.
- **Precio.** Empezar con una fórmula transparente basada en coste: kilómetros y minutos extra del desvío × coste por km (1,79 €/km en carga según el Observatorio, T1 2026) + manipulación + margen, con un suelo mínimo. Los modelos con datos de mercado vendrán después.
- **Propiedad.** Repositorio, dominio, cuentas de proveedores y licencias a nombre de la sociedad desde el día 1, con contrato que asigne la propiedad intelectual del código. La presentación ya lo señala; conviene cerrarlo por escrito en la primera reunión.

## 8. Riesgos y mitigaciones

Los riesgos que más pueden tumbar el proyecto son comerciales (liquidez, precio frente al grupaje, desintermediación), no técnicos. La presentación cubre bien los técnicos y legales; añado los que faltan.

| Riesgo | Por qué importa | Mitigación | En la presentación |
|---|---|---|---|
| Falta de liquidez | Sin coincidencias, nadie vuelve a la app | Pocos corredores, oferta y demanda ancla, matching manual al inicio | Sí |
| El precio no compite con el grupaje | El cliente compara con una red de palé, no con un camión dedicado | Recoger tarifas reales de grupaje en los corredores piloto antes de la fase 4 | No |
| Desintermediación | Tras la primera operación, cargador y transportista pueden tratar directamente | Pago en la app con garantía, pago rápido al transportista, seguro incluido, comisión moderada | No |
| Figura legal mal elegida | Operar sin autorización es infracción; cambiar de figura obliga a rehacer contratos y flujos | Revisión jurídica en la fase 0 | Sí, parcialmente |
| Capacidad calculada ≠ capacidad real | Una carga que no cabe o sobrecarga un eje genera incidencias y multas | Reglas conservadoras, confirmación del transportista, registro de incidencias | Sí |
| Copia por parte de las bolsas | Wtransnet, Trans.eu o Timocom tienen la base de usuarios | Ganar en un nicho concreto (corredores, cargadores recurrentes) antes de que importe | No |
| Adopción digital del autónomo | Usuario envejecido y con poco tiempo | Publicación en menos de 1 minuto, rutas guardadas, alta asistida por teléfono | Sí, en diseño |
| Fraude e impagos | Suplantación de transportistas y cargadores morosos son habituales en el sector | Verificar CIF y autorización de transporte, pago por adelantado o garantizado | Sí |
| Ciclo de costes | Con costes +17,6 % anual, el transportista tiene poco margen para precios bajos | Precio basado en coste con suelo; no prometer descuentos fijos | Parcialmente |
| Dependencia del socio técnico | Si el código y las cuentas no son de la sociedad, el proyecto queda cautivo | Contrato de propiedad intelectual y accesos desde el día 1 | Sí |

## 9. Recomendaciones y preguntas para la reunión con el socio

Mi recomendación es seguir adelante, pero cambiando el orden: validar demanda y figura legal en paralelo al prototipo, y no construir la base funcional completa hasta tener cargadores y transportistas comprometidos en un corredor.

**Recomendaciones:**

1. **Lanzar un piloto manual en el mes 1–2.** Con el prototipo navegable, una hoja de cálculo y una persona de operaciones, cerrar 20–30 operaciones reales en un corredor. Eso valida precio, liquidez e incidencias antes de escribir el motor de matching.
2. **Mover la revisión jurídica a la fase 0** y decidir entre operador propio, socio con autorización o herramienta para el transportista.
3. **Recoger tarifas reales de grupaje** en los corredores piloto y comparar con el precio de aprovechamiento.
4. **Investigar qué pasó con Ontruck** y hablar con 2 o 3 personas que trabajaran allí o con sus clientes.
5. **Recortar el MVP** como en la sección 7: viajes previstos, precio con una contraoferta, sin chat propio ni GPS continuo.
6. **Definir el modelo de ingresos** (comisión al cargador para el piloto) y el objetivo de operaciones diarias que lo hace sostenible.
7. **Cerrar por escrito la propiedad** del código, el repositorio, el dominio y las cuentas.

**Preguntas para llevar a la reunión:**

- [ ] ¿Quién es el usuario inicial: autónomos, flotas de 5–30 camiones o cargadores? ¿Tenemos ya nombres concretos?
- [ ] ¿Qué corredor o corredores usamos para el piloto, y por qué?
- [ ] ¿La plataforma será operador de transporte, se asocia con uno o solo da software?
- [ ] ¿Cuánto cuesta construir el MVP con el equipo disponible, y cuántos meses de caja tenemos?
- [ ] ¿Qué stack y qué proveedor de routing de camiones usamos, y cuánto cuesta por llamada?
- [ ] ¿Qué proveedor de pagos para marketplaces usamos y quién asume el riesgo de impago?
- [ ] ¿Qué métrica nos dice al final del piloto que seguimos o paramos?
- [ ] ¿Quién es dueño del código y de las cuentas, y cómo se reparte la propiedad entre socios?

**Entregable de la reunión.** Mantener el que propone la presentación (prototipo navegable, modelo de datos y backlog priorizado) y añadir dos: la decisión sobre la figura legal y el plan del piloto manual con su corredor, sus participantes y su métrica de éxito.

## Fuentes

- [trans.info: el transporte por carretera en 2024](https://trans.info/es/transporte-por-carretera-414502) (julio 2025)
- [trans.info: España pierde miles de transportistas](https://trans.info/es/espana-pierde-miles-de-transportistas-498338) (agosto 2026)
- [trans.info: costes y actividad en el T1 2026](https://trans.info/es/costes-al-alza-y-caida-de-la-actividad-en-el-transporte-por-carretera-en-espana-en-el-primer-trimestre-de-2026-486232) (junio 2026)
- [trans.info: referencia oficial de costes para vehículos de 44 t](https://trans.info/es/espana-aprueba-referencia-oficial-de-costes-para-vehiculos-de-44-toneladas-447216) (diciembre 2025)
- [Upply: Spain 2025 review of land freight transport](https://market-insights.upply.com/en/spain-2025-review-of-land-freight-transport) (julio 2026)
- [Eurostat: road freight transport by journey characteristics](https://ec.europa.eu/eurostat/statistics-explained/index.php?title=Road_freight_transport_by_journey_characteristics&stable=1)
- [TuAppPara: comparativa de bolsas de carga](https://tuapppara.com/aplicaciones/comparativa-bolsas-carga-camiones/) (julio 2026)
- [Hack'celeration: mejor bolsa de cargas para transportistas](https://hackceleration.com/es/labs/mejor/bolsa-de-cargas-transportistas) (2026)
- [Alimarket: OnTruck, bolsa de carga para mercancía paletizada](https://www.alimarket.es/logistica/noticia_amp/225410/ontruck--una-nueva-bolsa-de-carga-para-mercancia-paletizada) (octubre 2016)
- [The Loadstar: Ontruck compra Briver](https://theloadstar.com/digital-road-freight-platform-ontruck-buys-spanish-broker-briver)
- [FreightWaves: sennder compra Innroute](https://www.freightwaves.com/news/german-logistics-startup-sennder-acquires-spanish-rival-innroute) (septiembre 2019)
- [trans.info: sennder completa la operación con C.H. Robinson](https://trans.info/es/el-fundador-de-sennder-tiene-motivos-para-estar-contento-completada-la-fusion-con-la-division-de-c-h-robinson-404778) (febrero 2025)
- [FreightWaves: Death from overfunding, an obituary for Convoy](https://www.freightwaves.com/news/death-from-overfunding-an-obituary-for-convoy) (octubre 2023)
- [FreightWaves: Convoy's shutdown exposes the desperate state of trucking](https://www.freightwaves.com/news/convoy-shutdown-trucking-startup) (octubre 2023)
- [BOE: LOTT, Ley 16/1987, texto consolidado](https://www.boe.es/buscar/pdf/1987/BOE-A-1987-17803-consolidado.pdf)
- [BOE: Ley 9/2013, que modifica la LOTT](https://www.boe.es/eli/es/l/2013/07/04/9)
- [BOE: Ley 13/2021, de 1 de octubre](https://boe.es/buscar/pdf/2021/BOE-A-2021-16029-consolidado.pdf)

No revisados directamente y marcados en el texto como pendientes: Ley 15/2009 de contrato de transporte, normativa del documento de control, DAC7 y el dato de vacíos específico de España.
