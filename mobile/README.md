# mobile

App del conductor (iOS y Android) en Vue 3 + Capacitor. Reutiliza código de `../frontend/src`.
Detalle, permisos y qué hace falta para compilar: [docs/movil.md](../docs/movil.md).

```bash
(cd ../frontend && npm install) && npm install   # la app compila ficheros de frontend/src
npm run dev        # en el navegador, reenvía /api y /actuator a http://localhost:8080
npm run build      # type-check + build web (dist/)
npx vitest run     # tests unitarios
npm run lint       # oxlint + eslint (con --fix)
npm run android    # build + cap sync + abre Android Studio
npm run ios        # build + cap sync + abre Xcode (solo en Mac)

# APK sin instalar nada más que Docker (desde la raíz del repo):
docker build -f mobile/android.Dockerfile --output mobile/android-build .
```
