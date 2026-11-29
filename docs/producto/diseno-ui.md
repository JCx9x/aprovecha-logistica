# Diseño de la interfaz

Guía visual de la web (cargador, transportista y backoffice). La plataforma se llama **JunCan**;
su sello «JC» y el sello oficial de e-CMR están en [../diseno/marca/](../diseno/README.md#marca-y-sellos)
y usan el mismo azul petróleo y naranja de la paleta. **El verde siempre significa capacidad
libre**.

## Principios

- Usuarios con poco tiempo y poca paciencia para escribir (conductores, pequeñas empresas de
  transporte, cargadores): interfaz sencilla, visual y rápida, con acciones grandes y la
  información importante primero.
- Todos los textos en español de España.
- Estilo de SaaS logístico moderno: diseño plano, mucho espacio en blanco, rejilla de 8 px,
  esquinas de 8 px, bordes sutiles en lugar de sombras marcadas. Tipografía Inter. Iconos de
  línea sencillos.
- Responsive: escritorio para el cargador y el backoffice, móvil para el conductor.

## Paleta

| Variable CSS | Color | Uso |
| --- | --- | --- |
| `--color-primary` | `#0E3A53` azul petróleo | Cabecera, navegación, títulos |
| `--color-primary-light` | `#1F6F8B` | Enlaces, estados seleccionados, botones secundarios |
| `--color-accent` | `#F28C28` naranja carretera | **Solo** la acción principal de cada pantalla |
| `--color-free` | `#2BB673` verde | **Solo** capacidad libre (tráiler y tramos) |
| `--color-occupied` | `#94A3B8` gris pizarra | Capacidad ocupada |
| `--color-bg` / `--color-surface` | `#F6F8FA` / `#FFFFFF` | Fondo / tarjetas y paneles |
| `--color-text` / `--color-text-muted` | `#0F172A` / `#475569` | Texto / texto secundario |
| `--color-warning` / `--color-error` | `#F2B705` / `#D64545` | Avisos / errores |

## Pantallas del MVP

Maquetas de cada pantalla (Stitch) en [../diseno/](../diseno/README.md).

1. **Inicio**: navegación superior (Inicio, Mapa, Mis viajes, Mis envíos, Mensajes, avatar con la
   empresa). Dos tarjetas grandes: "Voy a realizar un viaje" (botón "Publicar viaje") y
   "Necesito transportar" ("Publicar mercancía"). Lista "Oportunidades en tu ruta" con origen →
   destino, fecha, palés y kg, desvío en km y minutos y precio recomendado. Panel "Mi viaje
   activo" con una barra por tramo (libre en verde, ocupado en gris). Accesos a rutas y
   vehículos guardados.
2. **Publicar viaje**: asistente de 5 pasos: origen y destino (mapa), fecha y estado (previsto o
   en curso, flexibilidad), vehículo y capacidad (tráiler guardado y palés ya cargados), paradas
   y desvío máximo (km y minutos), revisar y publicar.
3. **Publicar mercancía**: formulario corto: recogida y entrega con autocompletado, fechas y
   flexibilidad, tipo de palé (europalé 120×80, americano, otro), cantidad, alto, peso, volumen
   calculado y casillas apilable y frágil. Acción "Buscar transporte compatible".
4. **Detalle del viaje**: vista superior del tráiler 13,60 × 2,45 m como cuadrícula de posiciones
   de palé con selector de tramo; tabla de capacidad por tramo y cargas confirmadas.
5. **Mapa de oportunidades**: ruta del transportista y mercancías a lo largo de ella, con filtros
   (fecha, palés, desvío) y lista de coincidencias.
6. **Coincidencia**: resumen de viaje y mercancía, tarjeta de precio recomendado con desglose
   (km extra, peajes, espacio) "Editable · Negociable · Transparente", contraoferta, botones
   "Aceptar" y "Contraofertar" y chat.
7. **Operación en curso**: línea de tiempo (Confirmada, Pagada, Recogida, En tránsito,
   Entregada), última posición GPS, estado del pago, prueba de entrega (fotos y firma) y
   "Abrir incidencia".
