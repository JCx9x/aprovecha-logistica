# Maquetas de diseño (Stitch)

Referencia visual de las pantallas del MVP, generada en Google Stitch (proyecto «Plataforma
Logística B2B Tráiler») y exportada el 29/11/2026. Las reglas de diseño que mandan siguen en
[../producto/diseno-ui.md](../producto/diseno-ui.md); esta carpeta solo guarda las maquetas.

- `capturas/`: captura de cada pantalla (escritorio, reducida a 1280 px de ancho).
- `html/`: HTML exportado por Stitch (Tailwind por CDN). Ábrelo en el navegador para ver la
  maqueta; **no es código de la aplicación** ni se copia tal cual.
- `movil/`: las mismas pantallas en versión móvil (ver más abajo).
- [DESIGN.md](DESIGN.md): pautas del sistema de diseño «Logística B2B Conectada» de Stitch.

## Pantallas y vistas Vue

| Maqueta | Captura | Vista | Ruta |
| --- | --- | --- | --- |
| Inicio - Panel de control | [inicio.jpg](capturas/inicio.jpg) | `HomeView.vue` | `/` |
| Publicar viaje (asistente) | [publicar-viaje.jpg](capturas/publicar-viaje.jpg) | `PublishTripView.vue` | `/viajes/nuevo` |
| Publicar mercancía | [publicar-mercancia.jpg](capturas/publicar-mercancia.jpg) | `PublishShipmentView.vue` | `/envios/nuevo` |
| Detalle del viaje | [detalle-viaje.jpg](capturas/detalle-viaje.jpg) | `TripDetailView.vue` | `/viajes/:id` |
| Mapa de oportunidades | [mapa-oportunidades.jpg](capturas/mapa-oportunidades.jpg) | `OpportunityMapView.vue` | `/mapa` |
| Coincidencia | [coincidencia.jpg](capturas/coincidencia.jpg) | `MatchView.vue` | `/coincidencias/:id` |
| Operación en curso | [operacion-en-curso.jpg](capturas/operacion-en-curso.jpg) | `OperationView.vue` | `/operaciones/:id` |

Mientras no exista la API de viajes, cargas y emparejamiento, las vistas usan datos de ejemplo
de `frontend/src/demo/data.ts`.

## Dónde nos apartamos de la maqueta (y por qué)

- **Nombre y logotipo**: Stitch usa «FleteLibre» como marca de relleno; la web y la app usan
  el nombre definitivo, **JunCan** (logotipo todavía pendiente). Empresas y personas de las maquetas
  se sustituyen por nombres ficticios «… Ejemplo S.L.».
- **Verde = capacidad libre, siempre** (AGENTS.md, regla 6). En «Publicar viaje» la maqueta pinta
  el espacio libre en azul y en «Publicar mercancía» pinta en verde los palés que ocupará la
  carga: en la web el libre va en verde y lo ocupado no.
- **Naranja solo para la acción principal** (una por pantalla). Las maquetas repiten botones
  naranjas «Aceptar carga» en las listas; en la web son botones secundarios (azul
  `--color-primary-light`) y el naranja queda para «Publicar viaje», «Buscar transporte
  compatible», «Captar carga libre», «Aceptar y añadir a ruta» y «Aceptar». Un test lo comprueba.
- **Texto oscuro sobre naranja**: DESIGN.md propone texto blanco, pero no llega al contraste AA.
- **Mapas**: las maquetas usan mapas reales; la web muestra un esquema SVG hasta integrar el
  proveedor de mapas.
- **Iconos**: Stitch usa la fuente Material Symbols; la web usa iconos SVG propios de trazo
  1,5 px (`AppIcon.vue`) para no cargar fuentes externas.
- Se omiten datos sin respaldo en el modelo del MVP (tacógrafo, telemetría de neumáticos,
  CO₂…), salvo lo imprescindible para que la pantalla se entienda.

## Maquetas móviles

En [movil/](movil/) están las versiones móviles de las mismas 7 pantallas (exportadas el
29/11/2026, 390 px de ancho a 2×): `movil/capturas/` y `movil/html/`. Se aplican así:

- **Web en móvil** (≤ 768 px): cabecera compacta y navegación en barra inferior fija con icono
  (Inicio, Mapa, Viajes, Envíos, Empresa); en Inicio el viaje activo va antes que las
  oportunidades e incluye la planta del tráiler en miniatura; en Detalle del viaje la planta se
  dibuja en vertical (cabina arriba, 3 palés por fila). La planta es el componente compartido
  `TrailerGrid.vue`, que cambia de orientación según el ancho disponible.
- **App del conductor** (`mobile/`): solo las pantallas del conductor, como dice
  [../movil.md](../movil.md). «Mi viaje» toma de la maqueta *Inicio* la tarjeta del vehículo con
  la planta del tráiler y los próximos tramos; «Entrega» toma de *Operación en curso* el
  progreso, el seguimiento GPS, la prueba de entrega (fotos y QR de firma) y la incidencia.
  Barra inferior con esas dos pestañas.

Desviaciones propias de las maquetas móviles, además de las de arriba:

- La app del conductor no incluye *Publicar mercancía*, *Mapa de oportunidades* ni
  *Coincidencia* (son del cargador y del jefe de tráfico) ni la pestaña de mensajes.
- Se omiten métricas sin respaldo en el modelo del MVP (facturación, CO₂, km en vacío evitados,
  ejes del tractor) y los botones «Google Maps» / «Waze».
- En *Detalle del viaje* la maqueta colorea la planta por carga (azules); se mantiene gris =
  ocupado y verde = libre.

## Cómo actualizar las maquetas

Stitch expone un servidor MCP en `https://stitch.googleapis.com/mcp` que se autentica con la
cabecera `X-Goog-Api-Key`. La clave es personal: **no la escribas en el repositorio**; pásala
por variable de entorno al registrar el MCP en tu agente
(`claude mcp add stitch --transport http https://stitch.googleapis.com/mcp --header "X-Goog-Api-Key: $STITCH_API_KEY"`).
Con `list_screens` y `get_screen` se obtienen las URL de descarga del HTML y la captura de cada
pantalla; sustituye los ficheros de esta carpeta y revisa la tabla y las desviaciones.
