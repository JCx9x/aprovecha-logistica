# Flujo de trabajo

## Ramas y PR

- `main` siempre desplegable. Nadie hace push directo a `main`: todo entra por PR.
- Ramas: `feature/<historia>-<descripcion>`, `fix/<descripcion>`, `chore/<descripcion>`,
  `docs/<descripcion>`. Los agentes usan su prefijo: `claude/…` o `codex/…`.
- Un PR = una historia del [backlog](producto/backlog.md) o un cambio acotado. Pon el id de la
  historia (p. ej. `E3-1`) en el título o la descripción si existe.
- La CI (GitHub Actions, `.github/workflows/ci.yml`) ejecuta los tests del backend y el build, lint y tests del frontend
  y de la app móvil; tiene que estar en verde para fusionar. Si el PR toca `mobile/` o
  `frontend/src/`, `.github/workflows/mobile-native.yml` compila además el APK de Android.

## Commits

Mensajes en español, en imperativo y con prefijo de tipo:
`feat: alta de vehículos`, `fix: …`, `docs: …`, `test: …`, `chore: …`, `refactor: …`.

## Checklist de un PR

- [ ] Migración nueva si cambia el esquema (sin tocar las anteriores).
- [ ] Tests de integración para endpoints nuevos o modificados.
- [ ] Backend (`./mvnw verify`), frontend y app móvil (build, tests y lint) en verde.
- [ ] Textos de interfaz en español.
- [ ] `docs/` actualizado si cambia la arquitectura, una convención, el modelo o el alcance.

## Documentación

- `AGENTS.md` es la fuente común de instrucciones para agentes; `CLAUDE.md` la importa y solo
  añade lo específico de Claude Code. Otros agentes (Codex) leen `AGENTS.md` directamente.
- `docs/` contiene el detalle técnico; `docs/producto/` el contexto de negocio. Cada dato vive en
  un solo sitio: enlaza en vez de copiar.
- Las decisiones que se cierren se anotan en
  [producto/decisiones-abiertas.md](producto/decisiones-abiertas.md).
