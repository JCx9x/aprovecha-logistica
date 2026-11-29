# Frontend (Vue 3 + Vite + TypeScript)

## Estructura

```
frontend/src/
├── api/          # cliente HTTP y funciones por recurso (tipos TS que reflejan los DTO)
├── assets/       # main.css con la paleta y estilos base
├── components/   # componentes reutilizables (+ __tests__/ con Vitest)
├── router/       # rutas (vistas cargadas de forma diferida salvo la de inicio)
├── stores/       # Pinia (estado compartido entre vistas)
└── views/        # una vista por pantalla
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

Paleta, estilo y pantallas en [producto/diseno-ui.md](producto/diseno-ui.md). La paleta se
define como variables CSS en `src/assets/main.css`; usa siempre las variables, no los valores
hexadecimales sueltos.

Debe funcionar en móvil: el conductor usa la web desde el teléfono hasta tener la app.

## Código compartido con la app móvil

La app del conductor (`mobile/`, ver [movil.md](movil.md)) importa ficheros de `frontend/src`
con el alias `@web` (hoy `assets/main.css` y `components/CapacityBar.vue`). En los ficheros que
use la app, importa con rutas relativas y no con `@/`, y comprueba que `mobile/` sigue
compilando si los cambias.
