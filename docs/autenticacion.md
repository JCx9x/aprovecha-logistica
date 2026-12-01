# Autenticación y permisos (Amazon Cognito; Keycloak en desarrollo)

La API es un *resource server* OAuth2: cada petición a `/api/**` lleva un JWT de un proveedor
OIDC y el backend lo valida (`config/SecurityConfig`). En los entornos desplegados el proveedor
es un user pool de Amazon Cognito; en desarrollo se puede usar Keycloak en `docker compose`, sin
AWS (ver [Login en desarrollo con Keycloak](#login-en-desarrollo-con-keycloak)). Backend y web
son los mismos: solo cambian las variables. No guardamos contraseñas: el registro, la
verificación y el login los hace el proveedor. Los permisos por empresa están en nuestra BD
(`memberships`).

Hay tres formas de trabajar en local:

| Modo | Cómo | Para qué |
| --- | --- | --- |
| Abierto | `docker compose up` (perfil `local`, `app.security.enabled=false`) | Día a día: API sin login con un usuario de desarrollo fijo. **Nunca** en un entorno desplegado |
| Keycloak | `docker compose -f docker-compose.yml -f docker-compose.auth.yml up --build` | Probar login, registro, permisos por empresa y operador sin AWS |
| Cognito | Variables `OIDC_*` / `VITE_AUTH_*` apuntando a un user pool de pruebas | Probar contra el proveedor real |

## Cómo funciona

1. La web lleva al usuario al login del proveedor (registro con email y código de verificación en
   Cognito) y recibe los tokens (flujo *authorization code* con PKCE).
2. Cada llamada a la API envía `Authorization: Bearer <token de ID>`. Se usa el de ID porque
   trae `email` y `name`; el de acceso también se acepta, pero sin esos datos el usuario se guarda
   con un email provisional hasta que llegue un token que los traiga.
3. El backend valida firma, caducidad y emisor (`OIDC_ISSUER_URI`) y, si se define
   `OIDC_CLIENT_ID`, que el token sea de nuestro cliente (`config/ClientTokenValidator`): en
   Cognito, `aud` en el de ID y `client_id` en el de acceso; en Keycloak, `azp` o `aud`. Las claves
   públicas se descargan en la primera petición, del emisor o de `OIDC_JWK_SET_URI` si se define.
4. `CurrentUserService` busca el usuario por `sub` (`users.cognito_sub`) y lo da de alta la
   primera vez; si el token trae otro email o nombre, los actualiza.
5. Quien crea una empresa (`POST /api/organizations`) queda como `owner`. `GET /api/me` devuelve
   sus empresas y su rol.
6. En cada ruta `/api/organizations/{orgId}/…`, `OrganizationAccessInterceptor` comprueba que el
   usuario es miembro de esa empresa: si no, `403`; si la empresa no existe, `404`.
   `GET /api/organizations` solo lista las empresas del usuario.
7. Dentro de su empresa, la contraparte de una coincidencia solo ve lo compartido (regla 4); eso
   lo resuelven los servicios.
8. Los miembros del grupo **`operators`** son el operador de la plataforma (backoffice): acceden a
   todas las empresas. El grupo llega en el claim `cognito:groups` (Cognito) o `groups` (Keycloak).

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

echo "OIDC_ISSUER_URI=https://cognito-idp.$REGION.amazonaws.com/$POOL_ID"
echo "OIDC_CLIENT_ID=$CLIENT_ID"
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
| `OIDC_ISSUER_URI` | emisor: `https://cognito-idp.<región>.amazonaws.com/<pool-id>` (Keycloak: `http://localhost:8180/realms/juncan`) |
| `OIDC_CLIENT_ID` | id del cliente `juncan-web` |
| `OIDC_JWK_SET_URI` | opcional: URL de las claves públicas si el backend no llega al emisor por su URL (Keycloak dentro de `docker compose`) |
| `APP_CORS_ORIGINS` | origen de la web, p. ej. `https://<dominio-web>` |

`COGNITO_ISSUER_URI` y `COGNITO_CLIENT_ID` se siguen aceptando como alias de las dos primeras.
En local, con un pool de pruebas:

```bash
cd juncan
OIDC_ISSUER_URI=https://cognito-idp.eu-west-3.amazonaws.com/<pool-id> \
OIDC_CLIENT_ID=<client-id> ./mvnw spring-boot:run
```

Con `docker compose`, cambia en el servicio `backend` `SPRING_PROFILES_ACTIVE` (quita `local`) y
añade esas variables, como hace `docker-compose.auth.yml` con Keycloak.

## Configurar la web

La web hace el login con el flujo *authorization code* + PKCE, sin librerías
(`frontend/src/auth/oidc.ts`). Las rutas dependen del proveedor (`VITE_AUTH_PROVIDER`):

| | Cognito (`VITE_AUTH_URL` = dominio del login) | Keycloak (`VITE_AUTH_URL` = URL del realm) |
| --- | --- | --- |
| Login | `/oauth2/authorize` | `/protocol/openid-connect/auth` |
| Registro | `/signup` | `/protocol/openid-connect/registrations` |
| Tokens | `/oauth2/token` | `/protocol/openid-connect/token` |
| Cerrar sesión | `/logout?client_id&logout_uri` | `/protocol/openid-connect/logout?client_id&post_logout_redirect_uri&id_token_hint` |

- `/entrar`: botones «Iniciar sesión» y «Crear cuenta», que llevan a las páginas del proveedor.
  En Cognito, el registro pide email, nombre y contraseña y envía un código de verificación por
  email.
- `/auth/callback`: canjea el código por los tokens, los guarda en
  `localStorage` (`juncan.auth`) y vuelve a la pantalla que se pidió.
- `api/client.ts` añade `Authorization: Bearer <token de ID>` y lo renueva con el *refresh token*
  antes de que caduque. Si la API responde `401`, borra la sesión y vuelve al login.
- El router manda a `/entrar` cualquier pantalla sin sesión. «Cerrar sesión», en la cabecera,
  cierra también la sesión del proveedor.
- Tras entrar, el usuario sin empresa ve «Da de alta tu empresa»; al crearla queda como `owner`.

Variables, al compilar (Vite las lee del entorno o de un `.env.local`/`.env.production.local`, que
no se suben al repositorio):

| Variable | Valor |
| --- | --- |
| `VITE_AUTH_PROVIDER` | `cognito` (por defecto) o `keycloak` |
| `VITE_AUTH_URL` | Cognito: `https://juncan-pruebas.auth.<región>.amazoncognito.com` (dominio del paso 2). Keycloak: `http://localhost:8180/realms/juncan` |
| `VITE_AUTH_CLIENT_ID` | id del cliente `juncan-web` |
| `VITE_AUTH_REDIRECT_URI` | opcional; por defecto `<origen>/auth/callback` (tiene que estar en las *callback URLs* del cliente) |

Sin `VITE_AUTH_URL` ni `VITE_AUTH_CLIENT_ID`, la web no pide login y funciona contra el backend
con el perfil `local`, como en `docker compose`. Para probar el login con Cognito en local:

```bash
cd frontend
VITE_AUTH_URL=https://juncan-pruebas.auth.eu-west-3.amazoncognito.com \
VITE_AUTH_CLIENT_ID=<client-id> npm run dev
```

con el backend arrancado con `OIDC_ISSUER_URI` y `OIDC_CLIENT_ID` (sección anterior).

La app del conductor (`mobile/`) usa el mismo proveedor con Authorization Code + PKCE, pero abre
el navegador del sistema y vuelve por `juncan://auth/callback`. Sus tokens se guardan en Keychain
(iOS) o Android Keystore (Android), no en `localStorage`; el cliente los renueva y permite cerrar
sesión. Las invitaciones se abren con `juncan://invite/<token>` y se aceptan una sola vez tras el login.

Variables de la app: `VITE_AUTH_PROVIDER`, `VITE_AUTH_URL`, `VITE_AUTH_CLIENT_ID` y opcionalmente
`VITE_AUTH_REDIRECT_URI` (por defecto `juncan://auth/callback`). Sin URL o cliente configurados,
la app muestra un aviso y conserva el modo abierto local.

## Login en desarrollo con Keycloak

Para probar login, registro y permisos sin cuenta de AWS, `docker-compose.auth.yml` añade un
Keycloak con el realm `juncan` ya importado (`keycloak/juncan-realm.json`) y arranca backend y
web con la seguridad activa contra él:

```bash
docker compose -f docker-compose.yml -f docker-compose.auth.yml up --build
```

- Web: <http://localhost:5173> pide iniciar sesión.
- Keycloak: <http://localhost:8180>; consola de administración en `/admin` con `admin` / `admin`.
- Para volver al modo abierto, `docker compose up` sin el segundo fichero (recrea el backend con
  el perfil `local`).

Usuarios de prueba (contraseña `juncan` para todos):

| Usuario | Nombre | Para probar |
| --- | --- | --- |
| `transportista@juncan.local` | Tomás Transportista | Dar de alta una empresa transportista, vehículos y viajes |
| `cargador@juncan.local` | Carla Cargadora | Dar de alta una empresa cargadora y envíos |
| `operador@juncan.local` | Olga Operadora | Grupo `operators`: ve todas las empresas |
| `conductor@juncan.local` | Diego Conductor | Aceptar una invitación desde la app |

Ninguno tiene empresa al empezar: tras entrar, la web pide darla de alta. El registro desde
«Crear cuenta» está abierto (sin verificación por email, a diferencia de Cognito).

Qué incluye el realm, para que se comporte como Cognito:

- Clientes públicos `juncan-web` y `juncan-conductor` con *authorization code* + PKCE (S256); la app usa
  `juncan://auth/callback` y la web redirecciones a
  `http://localhost:5173/*` y *direct access grants* (para pedir tokens con curl; solo en
  desarrollo).
- Login con email (`registrationEmailAsUsername`) e idioma español.
- Un *mapper* que pone los grupos en el claim `groups` sin la `/` inicial (`operators`).

Detalle de red: el emisor (`iss`) de los tokens es `http://localhost:8180/realms/juncan`, que es
como entra el navegador (`KC_HOSTNAME`). Dentro de `docker compose`, `localhost` es el propio
contenedor del backend, así que este valida el emisor con esa URL pero descarga las claves por la
red interna (`OIDC_JWK_SET_URI=http://keycloak:8080/…/certs`).

Los datos de Keycloak no se guardan en un volumen: al recrear el contenedor se vuelve a importar
el realm (los usuarios registrados a mano se pierden; los de la BD de JunCan, no). Si cambias el
realm desde la consola y quieres conservarlo, expórtalo y actualiza `keycloak/juncan-realm.json`.

Token con curl:

```bash
TOKEN=$(curl -s http://localhost:8180/realms/juncan/protocol/openid-connect/token \
  -d grant_type=password -d client_id=juncan-web -d scope=openid \
  -d username=transportista@juncan.local -d password=juncan | jq -r .id_token)

curl -H "Authorization: Bearer $TOKEN" http://localhost:8081/api/me
```

## Probar con curl (Cognito)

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
`cognito:groups` o `groups`. En la web, `auth/__tests__/oidc.spec.ts` cubre las rutas de los dos
proveedores.
