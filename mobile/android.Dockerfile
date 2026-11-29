# Compila el APK de Android sin instalar Node, JDK ni Android SDK: solo hace falta Docker.
# Se lanza desde la RAÍZ del repo (la app usa código de frontend/src):
#
#   docker build -f mobile/android.Dockerfile --output mobile/android-build .
#
# Deja mobile/android-build/app-debug.apk, que se instala en el móvil (ver docs/movil.md).
# Para apuntar a otra API: --build-arg VITE_API_BASE_URL=https://api.ejemplo.com

# ---- sdk: Node 24 + JDK 21 + Android SDK (capa cacheada entre builds) ----
FROM node:24-trixie AS sdk
RUN apt-get update \
 && apt-get install -y --no-install-recommends openjdk-21-jdk-headless unzip \
 && rm -rf /var/lib/apt/lists/*
ENV ANDROID_HOME=/opt/android-sdk
ARG CMDLINE_TOOLS_VERSION=13114758
RUN mkdir -p $ANDROID_HOME/cmdline-tools \
 && curl -fsSL -o /tmp/tools.zip \
    https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE_TOOLS_VERSION}_latest.zip \
 && unzip -q /tmp/tools.zip -d $ANDROID_HOME/cmdline-tools \
 && mv $ANDROID_HOME/cmdline-tools/cmdline-tools $ANDROID_HOME/cmdline-tools/latest \
 && rm /tmp/tools.zip
ENV PATH=$PATH:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools
# compileSdk/targetSdk en mobile/android/variables.gradle
RUN yes | sdkmanager --licenses > /dev/null \
 && sdkmanager "platform-tools" "platforms;android-36" "build-tools;36.0.0"

# ---- build: web + sincronización de Capacitor + Gradle ----
FROM sdk AS build
WORKDIR /repo
COPY frontend/package.json frontend/package-lock.json frontend/
RUN cd frontend && npm ci
COPY mobile/package.json mobile/package-lock.json mobile/
RUN cd mobile && npm ci
COPY frontend/ frontend/
COPY mobile/ mobile/
ARG VITE_API_BASE_URL
ARG VITE_PUSH_ENABLED
WORKDIR /repo/mobile
RUN npm run build-only && npx cap sync android
RUN cd android && ./gradlew --no-daemon assembleDebug

# ---- apk: solo el fichero resultante (docker build --output) ----
FROM scratch AS apk
COPY --from=build /repo/mobile/android/app/build/outputs/apk/debug/app-debug.apk /
