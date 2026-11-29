# Frontend (Vue 3 + Vite + TypeScript)

## Estructura

```
frontend/src/
├── api/          # cliente HTTP y funciones por recurso (tipos TS que reflejan los DTO)
├── assets/       # main.css con la paleta y estilos base; brand/ con la marca y el sello de JunCan
├── components/   # componentes reutilizables (+ __tests__/ con Vitest); iconos en AppIcon.vue
├── demo/         # datos de ejemplo de las pantallas hasta que exista la API (se irá vaciando)
├── router/       # rutas (vistas cargadas de forma diferida salvo la de inicio)
├── stores/       # Pinia (estado compartido entre vistas)
├── utils/        # formateo de importes (céntimos), pesos, distancias y duraciones
└── views/        # una vista por pantalla (+ __tests__/ que montan cada una)
```

## Convenciones

- `<script setup lang="ts">` y Composition API. Sin Options API.
- Las llamadas HTTP solo desde `src/api/`, con un cliente común que convierte los errores
  `application/problem+json` del backend en un error tipado con el mensaje del servidor.
- Los tipos de `src/api/*.ts` coinciden con los DTO del backend (camelCase). Los enums viajan
  con su valor de BD en minúsculas (`'carrier'`, `'curtainsider'`).
- Textos en español de España. Números y fechas con `toLocaleString('es-ES')`.
- En desarrollo, Vite reenvía `/api` y `/actuator` al backend (`http://localhost:8080`, o
  `API_PROXY_TARGET` en Docker Compose). En producción la base de la API se configura con
  `VITE_API_BASE_URL`.
- Comandos: `npm run dev`, `npm run build`, `npx vitest run`, `npm run lint`, `npm run format`.

## Diseño

Paleta, estilo y pantallas en [producto/diseno-ui.md](producto/diseno-ui.md); maquetas de Stitch
y correspondencia pantalla → vista en [diseno/](diseno/README.md). La paleta se define como
variables CSS en `src/assets/main.css`, junto con las clases base (`.card`, `.panel`, `.btn`,
`.btn-primary`, `.btn-secondary`, `.badge`, `.segmented`, `.field`, `.table`…); usa siempre las
variables y clases, no valores hexadecimales sueltos. Importes con `formatEuros(céntimos)` de
`src/utils/format.ts`. Una sola `.btn-primary` (naranja) por pantalla: un test lo comprueba.

Debe funcionar en móvil: el conductor usa la web desde el teléfono hasta tener la app. Por
debajo de 768 px la navegación pasa a una barra inferior fija (maquetas de
[diseno/movil/](diseno/README.md#maquetas-móviles)). Los componentes que reutiliza la app del
conductor (`CapacityBar`, `TrailerGrid`, `AppIcon`, `BrandLogo`, `OfficialSeal`) solo usan imports relativos
(ver [movil.md](movil.md)).

## Código compartido con la app móvil

La app del conductor (`mobile/`, ver [movil.md](movil.md)) importa ficheros de `frontend/src`
con el alias `@web` (hoy `assets/main.css` y `components/CapacityBar.vue`). En los ficheros que
use la app, importa con rutas relativas y no con `@/`, y comprueba que `mobile/` sigue
compilando si los cambias.
