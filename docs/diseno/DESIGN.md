# Sistema de diseño «Logística B2B Conectada» (Stitch)

> Copia literal de las pautas del sistema de diseño del proyecto de Stitch, exportada el
> 29/11/2026. Es material de referencia: las reglas que mandan están en
> [../producto/diseno-ui.md](../producto/diseno-ui.md) y los ajustes en [README.md](README.md).

## Brand & Style

El sistema de diseño está concebido para una plataforma logística B2B española enfocada en la optimización y contratación de capacidad libre en camiones en tránsito. La propuesta de valor radica en la rapidez operativa, la reducción de costes y la eliminación de viajes en vacío mediante una interfaz fiable, estructurada y sin fricción.

### Personalidad y Audiencia
- **Público objetivo:** Gestores de tráfico, empresas de transporte terrestre, agencias de carga, operadores logísticos y cargadores industriales en España.
- **Tono y carácter:** Técnico, pragmático, riguroso y resolutivo. Comunica eficiencia económica y puntualidad sin adornos innecesarios.
- **Respuesta emocional:** Tranquilidad operativa, claridad inmediata en el estado de las cargas y certeza transaccional en segundos.

### Estilo Visual
- **Enfoque:** SaaS logístico moderno con estética plana (*flat design* estructurado), de alta densidad informativa y jerarquía nítida.
- **Atmósfera:** Fondos neutros fríos de descanso visual, paneles blancos delimitados por microbordes y una paleta semántica estricta que convierte la disponibilidad de volumen y metros lineales en información visible al instante.
- **Iconografía:** Trazado lineal minimalista de 1.5px de grosor (estilo Lucide/Heroicons), geométrico y funcional, siempre acompañado de texto descriptivo en acciones críticas.

## Layout & Spacing

El diseño implementa una base modular estricta de **8px**, donde cada distancia, altura de control y separación estructural es múltiplo exacto de 8 (con soporte de 4px para elementos atómicos como tags o botones compactos).

### Sistema de Rejilla y Contenedores
- **Estructura Desktop (≥ 1280px):** Rejilla fluida de 12 columnas. El ancho máximo del contenedor principal es de `1440px`. Las barras laterales de filtros de búsqueda tienen un ancho estático de `280px` o `320px`, dejando el resto fluido para el feed de fletes o mapa interactivo.
- **Estructura Tablet (768px - 1279px):** Rejilla de 8 columnas. Los filtros pasan a ser un cajón desplegable (*drawer*) o barra horizontal colapsable.
- **Estructura Mobile (≤ 767px):** Rejilla de 4 columnas con márgenes laterales de `1rem` (16px). Disposición vertical de tarjetas de carga y resumen de camión.

### Filosofía de Densidad
Se prioriza una densidad media-alta: los paneles de listado reducen la separación vertical para permitir visualizar un mínimo de 4 a 6 oportunidades de carga en pantalla sin realizar scroll continuado.

## Elevation & Depth

Este sistema adopta deliberadamente un **estilo plano riguroso (*flat modern*)**, prescindiendo de sombras caídas difuminadas, desenfoques y gradientes decorativos que sobrecargan la vista en software transaccional.

### Técnicas de Separación
1. **Contorno Sutil (*Subtle Borders*):** La profundidad visual se define mediante bordes precisos de 1px con el color `#E2E8F0` sobre fondos `#FFFFFF`.
2. **Superposición Tonal:** Para indicar jerarquía en contenedores apilados, se emplean fondos alternados:
   - Fondo general de la aplicación: `#F6F8FA`.
   - Tarjetas, modales y barras de herramientas: `#FFFFFF`.
   - Celdas de tabla alternas y áreas de arrastre de documentos: `#F1F5F9`.
3. **Elevación de Interacción (Hover y Focus):** En lugar de elevar elementos mediante sombras volumétricas, las tarjetas interactivas reaccionan cambiando su borde a `#1F6F8B` (1px o 2px) o mediante un sutil cambio de fondo a `#F8FAFC`.
4. **Modales y Diálogos Flotantes:** Los menús contextuales y ventanas de reserva utilizan un borde continuo `#CBD5E1` junto con un telón de fondo semitransparente neutro (`rgba(15, 23, 42, 0.4)`) sin efectos de desenfoque de fondo (*backdrop blur*).

## Components

Instrucciones para la construcción uniforme de componentes clave de la plataforma.

### 1. Botones
- **Primario (Llamada a la Acción):** Fondo naranja `#F28C28`, texto `#FFFFFF`, peso `600`, radio 8px. Hover: `#D9771C`. Foco: anillo exterior de 2px en `#F28C28` con separación de 2px. Reservado únicamente para acciones principales (ej. "Contratar Capacidad", "Confirmar Reserva").
- **Secundario:** Fondo `#1F6F8B`, texto `#FFFFFF`. Hover: `#18586F`. Utilizado para acciones de soporte directo ("Modificar ruta", "Ver albarán").
- **Esquema (*Outline* / Terciario):** Fondo `#FFFFFF`, borde 1px `#CBD5E1`, texto `#0E3A53`. Hover: fondo `#F1F5F9` y borde `#0E3A53`. Para acciones secundarias neutras ("Volver", "Descargar CMR").
- **Destructivo:** Fondo `#D64545`, texto `#FFFFFF`. Hover: `#BA3838`. Para rechazos de flete y cancelaciones.

### 2. Indicador de Capacidad del Camión (Componente de Dominio)
- Visualizador lineal o cuadrícula del semirremolque dividida en módulos de palés (hasta 33 europalés) o metros lineales (13.6 m).
- **Segmentos Libres:** Fondo `#2BB673` con etiqueta en blanco o contorno verde. Comunica el espacio listo para cargar.
- **Segmentos Ocupados:** Fondo `#94A3B8` plano, sin bordes llamativos, indicando volumen bloqueado.
- **Resumen Numérico:** Insignia compacta con `body-sm` en negrita: p. ej., `14/33 Palés Libres (42%)`.

### 3. Tarjetas de Ruta y Carga
- Contenedor con fondo `#FFFFFF`, borde perimetral de 1px `#E2E8F0` y radio de 8px.
- **Estructura Interna:**
  - Cabecera: Origen → Destino con fecha/hora de salida y tipo de vehículo.
  - Zona Media: Barra de progreso de capacidad disponible (`#2BB673` vs `#94A3B8`).
  - Pie: Tarifa por metro/palé o total en `headline-sm` (`#0E3A53`) y botón primario compacto a la derecha.

### 4. Campos de Formulario y Filtros
- Altura fija de 40px (densidad óptima de escritorio) y 48px en móvil.
- Fondo `#FFFFFF`, borde 1px `#CBD5E1`, radio 8px, texto `#0F172A`.
- Placeholder en `#94A3B8`.
- Estado activo (*focus*): borde `#1F6F8B` con línea de 1.5px, sin sombras expansivas.
- Selector de fechas y códigos postales con prefijos iconográficos alineados a la izquierda.

### 5. Chips y Filtros Rápidos
- Fondo `#FFFFFF`, borde de 1px `#E2E8F0`, radio 8px, texto `#475569`.
- Estado seleccionado: fondo `#0E3A53`, texto `#FFFFFF`, borde `#0E3A53`.
- Variantes semánticas para requerimientos especiales: Frigorífico, Plataforma elevadora, Carga lateral, ADR.

### 6. Casillas de Verificación (*Checkboxes*) y Opciones (*Radios*)
- Tamaño 18x18px. Borde de 1.5px `#94A3B8`, radio de 4px para casillas y 50% para radios.
- Estado seleccionado: fondo `#1F6F8B`, icono de marca de verificación blanco centrado.

### 7. Tablas de Fletes Disponibles
- Cabecera fija con fondo `#0E3A53`, texto `#FFFFFF`, altura 44px, tipografía `label-md`.
- Filas con altura de 52px, borde inferior de 1px `#E2E8F0`. Alternancia de color de fila opcional (`#FFFFFF` y `#F8FAFC`).
- Alineación: texto a la izquierda para orígenes/destinos, derecha para importes y capacidades numéricas, centro para estados y acciones.