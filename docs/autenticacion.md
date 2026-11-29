# Autenticación y permisos (Amazon Cognito)

La API es un *resource server* OAuth2: cada petición a `/api/**` lleva un JWT de un user pool de
Amazon Cognito y el backend lo valida (`config/SecurityConfig`). No guardamos contraseñas: el
registro, el código de verificación y el login los hace Cognito. Los permisos por empresa están
en nuestra BD (`memberships`).

> Mientras no haya user pool, el perfil `local` (`app.security.enabled=false`) deja la API
> abierta con un usuario de desarrollo fijo. **Nunca** en un entorno desplegado.

## Cómo funciona

1. La web lleva al usuario al login de Cognito (registro con email y código de verificación) y
   recibe los tokens (flujo *authorization code* con PKCE).
2. Cada llamada a la API envía `Authorization: Bearer <token de ID>`. Se usa el de ID porque
   trae `email` y `name`; el de acceso también se acepta, pero sin esos datos el usuario se guarda
   con un email provisional hasta que llegue un token que los traiga.
3. El backend valida firma, caducidad y emisor (`COGNITO_ISSUER_URI`) y, si se define
   `COGNITO_CLIENT_ID`, que el token sea de nuestro cliente (`aud` en el de ID, `client_id` en el
   de acceso). Las claves públicas se descargan en la primera petición.
4. `CurrentUserService` busca el usuario por `sub` (`users.cognito_sub`) y lo da de alta la
   primera vez; si el token trae otro email o nombre, los actualiza.
5. Quien crea una empresa (`POST /api/organizations`) queda como `owner`. `GET /api/me` devuelve
   sus empresas y su rol.
6. En cada ruta `/api/organizations/{orgId}/…`, `OrganizationAccessInterceptor` comprueba que el
   usuario es miembro de esa empresa: si no, `403`; si la empresa no existe, `404`.
   `GET /api/organizations` solo lista las empresas del usuario.
7. Dentro de su empresa, la contraparte de una coincidencia solo ve lo compartido (regla 4); eso
   lo resuelven los servicios.
8. Los miembros del grupo de Cognito **`operators`** (claim `cognito:groups`) son el operador de la
   plataforma (backoffice): acceden a todas las empresas.

Pendiente: invitar a conductores y gestores a una empresa (E2-3) y limitar por rol lo que ve
cada uno. Hasta entonces, cualquier miembro puede hacer todo dentro de su empresa.

## Crear el user pool (una vez por entorno)

Región de la UE (ver [arquitectura.md](arquitectura.md#stack)); en los ejemplos, `eu-west-3`.
Con la consola de AWS (*Cognito → Create user pool*) o con la CLI:

```bash
REGION=eu-west-3

# 1. User pool: login con email, registro abierto, verificación por código al email
POOL_ID=$(aws cognito-idp create-user-pool --region $REGION \
  --pool-name juncan-pruebas \
  --username-attributes email \
  --auto-verified-attributes email \
  --schema Name=email,Required=true,Mutable=true Name=name,Required=true,Mutable=true \
  --policies 'PasswordPolicy={MinimumLength=10,RequireUppercase=false,RequireLowercase=true,RequireNumbers=true,RequireSymbols=false}' \
  --account-recovery-setting 'RecoveryMechanisms=[{Priority=1,Name=verified_email}]' \
  --query UserPool.Id --output text)

# 2. Dominio del login de Cognito (Hosted UI / Managed login)
aws cognito-idp create-user-pool-domain --region $REGION \
  --user-pool-id $POOL_ID --domain juncan-pruebas

# 3. Cliente de aplicación para la web: público (sin secreto), code + PKCE
CLIENT_ID=$(aws cognito-idp create-user-pool-client --region $REGION \
  --user-pool-id $POOL_ID --client-name juncan-web \
  --no-generate-secret \
  --explicit-auth-flows ALLOW_USER_SRP_AUTH ALLOW_REFRESH_TOKEN_AUTH \
  --supported-identity-providers COGNITO \
  --allowed-o-auth-flows code --allowed-o-auth-flows-user-pool-client \
  --allowed-o-auth-scopes openid email profile \
  --callback-urls http://localhost:5173/auth/callback https://<dominio-web>/auth/callback \
  --logout-urls http://localhost:5173/ https://<dominio-web>/ \
  --prevent-user-existence-errors ENABLED \
  --query UserPoolClient.ClientId --output text)

# 4. Grupo del operador de la plataforma
aws cognito-idp create-group --region $REGION --user-pool-id $POOL_ID --group-name operators
# aws cognito-idp admin-add-user-to-group --region $REGION --user-pool-id $POOL_ID \
#   --username <email> --group-name operators

echo "COGNITO_ISSUER_URI=https://cognito-idp.$REGION.amazonaws.com/$POOL_ID"
echo "COGNITO_CLIENT_ID=$CLIENT_ID"
```

- Para producción, un pool distinto en la cuenta de producción (dos cuentas AWS, ver
  [arquitectura.md](arquitectura.md#stack)).
- Login por SMS (E2-1 «email o teléfono»): requiere configurar SNS y su coste; se añadirá después.
- Cuando exista la infraestructura como código (INF-1), estos pasos se pasan a CDK y esta sección
  enlazará allí.

## Configurar el backend

| Variable | Valor |
| --- | --- |
| `APP_SECURITY_ENABLED` | `true` (por defecto; `false` solo en local) |
| `COGNITO_ISSUER_URI` | `https://cognito-idp.<región>.amazonaws.com/<pool-id>` |
| `COGNITO_CLIENT_ID` | id del cliente `juncan-web` |
| `APP_CORS_ORIGINS` | origen de la web, p. ej. `https://<dominio-web>` |

En local, con un pool de pruebas:

```bash
cd juncan
COGNITO_ISSUER_URI=https://cognito-idp.eu-west-3.amazonaws.com/<pool-id> \
COGNITO_CLIENT_ID=<client-id> ./mvnw spring-boot:run
```

Con `docker compose`, cambia en el servicio `backend` `SPRING_PROFILES_ACTIVE` (quita `local`) y
añade esas variables.

## Configurar la web

La web hace el login con el flujo *authorization code* + PKCE contra el dominio de Cognito, sin
librerías (`frontend/src/auth/cognito.ts`):

- `/entrar`: botones «Iniciar sesión» y «Crear cuenta», que llevan a las páginas de Cognito
  (`/oauth2/authorize` y `/signup`). El registro pide email, nombre y contraseña y envía un código
  de verificación por email.
- `/auth/callback`: canjea el código por los tokens (`/oauth2/token`), los guarda en
  `localStorage` (`juncan.auth`) y vuelve a la pantalla que se pidió.
- `api/client.ts` añade `Authorization: Bearer <token de ID>` y lo renueva con el *refresh token*
  antes de que caduque. Si la API responde `401`, borra la sesión y vuelve al login.
- El router manda a `/entrar` cualquier pantalla sin sesión. «Cerrar sesión», en la cabecera,
  cierra también la sesión de Cognito (`/logout`).
- Tras entrar, el usuario sin empresa ve «Da de alta tu empresa»; al crearla queda como `owner`.

Variables, al compilar (Vite las lee del entorno o de un `.env.local`/`.env.production.local`, que
no se suben al repositorio):

| Variable | Valor |
| --- | --- |
| `VITE_COGNITO_DOMAIN` | `https://juncan-pruebas.auth.<región>.amazoncognito.com` (dominio del paso 2) |
| `VITE_COGNITO_CLIENT_ID` | id del cliente `juncan-web` |
| `VITE_COGNITO_REDIRECT_URI` | opcional; por defecto `<origen>/auth/callback` (tiene que estar en las *callback URLs* del cliente) |

Sin `VITE_COGNITO_DOMAIN` ni `VITE_COGNITO_CLIENT_ID`, la web no pide login y funciona contra el
backend con el perfil `local`, como en `docker compose`. Para probar el login en local:

```bash
cd frontend
VITE_COGNITO_DOMAIN=https://juncan-pruebas.auth.eu-west-3.amazoncognito.com \
VITE_COGNITO_CLIENT_ID=<client-id> npm run dev
```

con el backend arrancado con `COGNITO_ISSUER_URI` y `COGNITO_CLIENT_ID` (sección anterior).

La app del conductor (`mobile/`) todavía no tiene login: en la app nativa hace falta abrir
Cognito en el navegador del sistema y volver con un enlace profundo (`juncan://auth/callback`).
Queda pendiente.

## Probar con curl

Crea un usuario de prueba (o regístrate desde la web) y pide un token. El flujo `USER_SRP_AUTH`
no se puede hacer a mano con curl; para pruebas, habilita temporalmente
`ALLOW_USER_PASSWORD_AUTH` en el cliente:

```bash
aws cognito-idp admin-create-user --region $REGION --user-pool-id $POOL_ID \
  --username ana@example.com --user-attributes Name=name,Value="Ana Pruebas" Name=email_verified,Value=true \
  --message-action SUPPRESS
aws cognito-idp admin-set-user-password --region $REGION --user-pool-id $POOL_ID \
  --username ana@example.com --password '<contraseña>' --permanent

TOKEN=$(aws cognito-idp initiate-auth --region $REGION --client-id $CLIENT_ID \
  --auth-flow USER_PASSWORD_AUTH \
  --auth-parameters USERNAME=ana@example.com,PASSWORD='<contraseña>' \
  --query AuthenticationResult.IdToken --output text)

curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/me
```

## Tests

Los tests de integración simulan el token con `jwt()` de `spring-security-test` y sustituyen el
`JwtDecoder` por un mock: no necesitan Cognito. `jwt()` sin más usa el `sub` `user`, que queda
como propietario de las empresas que crea `TestData`; para probar permisos, usa otro `sub`
(ver `AuthorizationIntegrationTest`). El grupo de operador se simula con el claim
`cognito:groups`.
