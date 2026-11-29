# Dingo IPTV

[![CI](https://github.com/diazrony/DingoIPTV/actions/workflows/ci.yml/badge.svg)](https://github.com/diazrony/DingoIPTV/actions/workflows/ci.yml)
[![Licencia: Apache 2.0](https://img.shields.io/badge/licencia-Apache%202.0-blue.svg)](LICENSE)
![Plataforma: Android](https://img.shields.io/badge/plataforma-Android%207.0%2B-3DDC84.svg)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF.svg)

> Español · [English](README.en.md)

**Dingo IPTV** es un reproductor de código abierto para **Android TV y celular Android**. Convierte la cuenta IPTV que ya tienes contratada en una experiencia de TV ordenada: canales en vivo, películas y series, con búsqueda en todo el catálogo, perfiles, favoritos y memoria de lo que ibas viendo.

Todo funciona **en tu dispositivo**: tus datos de acceso, tu catálogo, tus perfiles y tu historial no pasan por ningún servidor nuestro. No hay cuentas, ni publicidad, ni analíticas.

## Aviso legal

Dingo IPTV es **solo un reproductor**. **No incluye, no distribuye ni recomienda canales, listas, proveedores ni contenido de ningún tipo.** Para usarlo necesitas los datos de acceso (servidor, usuario y contraseña) de un servicio IPTV que tengas derecho a usar.

El proyecto no tiene relación con ningún proveedor de IPTV ni con las marcas que se mencionen. Cada persona es responsable de que lo que reproduce sea legal donde vive. Los mantenedores no se hacen responsables del uso que se le dé a la aplicación.

## Características

- **Conectar un proveedor** compatible con la API Xtream (`player_api.php`). La conexión se prueba antes de guardar nada y solo se aceptan direcciones HTTPS.
- **Perfiles**: cada persona del hogar tiene sus propios favoritos, lista «Para ver» e historial.
- **Catálogo local**: se descarga una vez (TV, películas y series) y se guarda en el dispositivo, así que navegar es instantáneo y funciona aunque el proveedor tarde. Se ve el avance real de la descarga, sin pantallas de carga que bloqueen.
- **Búsqueda en todo el catálogo**, a la vez en TV en vivo, películas y series. No distingue mayúsculas ni acentos, y se puede **dictar por voz**.
- **Detalle completo** de películas y series: portada, nota, año, duración, géneros, reparto, director y sinopsis.
- **Episodios** con imagen, duración, sinopsis y barra de lo visto; el botón principal propone «Continuar», «Siguiente» o «Reproducir».
- **Favoritos**, **Para ver** (con recordatorio dentro de la app) y **Últimos vistos**: cada serie aparece una sola vez, con su episodio más reciente.
- **Reproductor** basado en Media3/ExoPlayer (HLS y archivos), con avisos claros cuando la señal va lenta o falla, y recuerda dónde te quedaste.
- **Una sola app para TV y celular**: en TV se maneja con el control remoto (D-pad) y en celular con el dedo, en vertical u horizontal.
- **Privacidad**: la contraseña del proveedor se guarda cifrada con Android Keystore (AES-GCM).

## Descargar

Descarga el APK de la [última versión](https://github.com/diazrony/DingoIPTV/releases/latest):

**[dingo-iptv.apk](https://github.com/diazrony/DingoIPTV/releases/latest/download/dingo-iptv.apk)** · [todas las versiones](https://github.com/diazrony/DingoIPTV/releases)

Requiere Android 7.0 o superior. Ábrelo en tu dispositivo y permite instalar apps de esta fuente cuando te lo pida, o usa `adb install dingo-iptv.apk`. Puedes comprobar que es auténtico con la suma `dingo-iptv.apk.sha256` y la [huella del certificado](docs/RELEASING.md#huella-del-certificado-oficial).

### Televisores LG (webOS)

También hay una versión para **LG webOS** (app web, no APK): **[dingo-iptv-webos.ipk](https://github.com/diazrony/DingoIPTV/releases/latest/download/dingo-iptv-webos.ipk)**. Se instala por modo desarrollador: mira [docs/WEBOS.md](docs/WEBOS.md).

## Estado del proyecto

La versión **1.0.0** es la primera pública y el proyecto sigue en desarrollo activo. La app nació como una sola actividad en Java y se está migrando a Kotlin + Jetpack Compose ([ADR 0002](docs/adr/0002-migrar-a-kotlin-y-compose.md)).

Pendiente en la hoja de ruta:

- [ ] Guía de programación (EPG) de los canales en vivo
- [ ] Multipantalla (hasta cuatro canales a la vez)
- [ ] Saltos de ±15 s, selección de audio y datos de señal en el reproductor
- [ ] Probar y ajustar en televisores reales y tabletas
- [ ] Retirar el código heredado en Java una vez migrado todo

Mira [CHANGELOG.md](CHANGELOG.md) para lo ya hecho y [docs/RELEASING.md](docs/RELEASING.md) para cómo se publican las versiones.

## Compilar

Necesitas:

- **JDK 17** (el proyecto fija la toolchain de Java 17)
- **Android SDK 36** (Android Studio lo instala solo) y una conexión a internet para descargar dependencias

```bash
git clone https://github.com/diazrony/DingoIPTV.git
cd DingoIPTV

# Pruebas unitarias
./gradlew testDebugUnitTest

# APK de depuración → build/outputs/apk/debug/DingoIPTV-debug.apk
./gradlew assembleDebug
```

En Windows usa `gradlew.bat`. Si tu `JAVA_HOME` apunta a otra versión de Java, defínelo antes de compilar, por ejemplo `JAVA_HOME=/ruta/a/jdk-17 ./gradlew assembleDebug`. También puedes abrir la carpeta con Android Studio.

Instalar en un dispositivo o emulador:

```bash
adb install -r build/outputs/apk/debug/DingoIPTV-debug.apk
```

> La app guarda sus datos en una base de datos local con migraciones (ver [arquitectura](docs/ARCHITECTURE.md)). Si instalas una compilación muy antigua encima de otra, y algo no abre, borra los datos de la app: `adb shell pm clear com.dingoiptv.tv`.

## Usar

1. Abre la app y escribe el **servidor** (con `https://` y el puerto, si lo tiene), el **usuario** y la **contraseña** que te dio tu proveedor.
2. Crea tu **perfil**. El catálogo empieza a descargarse mientras tanto.
3. Navega por **Inicio**, **TV en vivo**, **Películas** y **Series**, o usa la lupa para buscar. Con el micrófono puedes dictar el nombre.

## Cómo está hecho

Kotlin, Jetpack Compose (con componentes propios que funcionan igual con toque y con control remoto), Room, WorkManager, Paging 3, Coil y Media3. La lógica de dominio usa el vocabulario de [GLOSSARY.md](GLOSSARY.md) (Proveedor, Perfil, Catálogo, Favoritos, Para ver…). Los principios de producto están en [PRODUCT.md](PRODUCT.md) y las decisiones de diseño en [docs/adr](docs/adr). Una visión general del código está en [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Contribuir

¡Las contribuciones son bienvenidas! Lee [CONTRIBUTING.md](CONTRIBUTING.md) y el [Código de conducta](CODE_OF_CONDUCT.md). Si encuentras una vulnerabilidad, **no abras un issue público**: sigue [SECURITY.md](SECURITY.md).

> **Importante:** nunca pegues en issues, capturas o registros tu servidor, usuario o contraseña reales.

## Licencia

El código se distribuye bajo la [licencia Apache 2.0](LICENSE). Ver también [NOTICE](NOTICE) y [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

El **nombre «Dingo IPTV» y el logotipo** (carpeta [`brand/`](brand) y los iconos de `res/`) **no** están cubiertos por esa licencia: consulta [brand/LICENSE.md](brand/LICENSE.md). Si haces una versión derivada, cambia el nombre y los iconos.
