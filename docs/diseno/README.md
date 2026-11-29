# Maquetas de diseño (Stitch)

Referencia visual de las pantallas del MVP, generada en Google Stitch (proyecto «Plataforma
Logística B2B Tráiler») y exportada el 29/11/2026. Las reglas de diseño que mandan siguen en
[../producto/diseno-ui.md](../producto/diseno-ui.md); esta carpeta solo guarda las maquetas.

- `capturas/`: captura de cada pantalla (escritorio, reducida a 1280 px de ancho).
- `html/`: HTML exportado por Stitch (Tailwind por CDN). Ábrelo en el navegador para ver la
  maqueta; **no es código de la aplicación** ni se copia tal cual.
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

- **Nombre y logotipo**: Stitch usa «FleteLibre» como marca de relleno; la web mantiene
  `[Nombre]` hasta que se decida (ver decisiones abiertas). Empresas y personas de las maquetas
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

## App del conductor

Todas las maquetas son de escritorio. Las vistas web son responsive (el conductor usa la web
desde el móvil); cuando haya maquetas de móvil se aplicarán también a la app de `mobile/`.

## Cómo actualizar las maquetas

Stitch expone un servidor MCP en `https://stitch.googleapis.com/mcp` que se autentica con la
cabecera `X-Goog-Api-Key`. La clave es personal: **no la escribas en el repositorio**; pásala
por variable de entorno al registrar el MCP en tu agente
(`claude mcp add stitch --transport http https://stitch.googleapis.com/mcp --header "X-Goog-Api-Key: $STITCH_API_KEY"`).
Con `list_screens` y `get_screen` se obtienen las URL de descarga del HTML y la captura de cada
pantalla; sustituye los ficheros de esta carpeta y revisa la tabla y las desviaciones.
