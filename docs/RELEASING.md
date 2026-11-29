# Cómo publicar una versión

Las versiones se publican en **GitHub Releases** con un APK firmado. El enlace de descarga queda así:

```
https://github.com/diazrony/DingoIPTV/releases/download/v1.0.0/dingo-iptv.apk
https://github.com/diazrony/DingoIPTV/releases/latest/download/dingo-iptv.apk   ← siempre la última
```

## Versionado

Seguimos [Versionado Semántico](https://semver.org/lang/es/): `MAYOR.MENOR.PARCHE`.

- `versionName` (en `build.gradle`) es la versión visible: `1.0.0`.
- `versionCode` es un entero que **siempre debe subir**: `MAYOR × 10000 + MENOR × 100 + PARCHE`. Para `1.0.0` es `10000`; para `1.2.3`, `10203`.
- La etiqueta de git es `v` + `versionName`: `v1.0.0`.

## La clave de firma

Android solo actualiza una app si la nueva versión está firmada con **la misma clave** que la instalada. **Si pierdes la clave, nadie podrá actualizar** y habría que pedir que desinstalen la app.

- La clave vive **fuera del repositorio** y está ignorada por git (`*.jks`, `keystore.properties`).
- **Haz una copia de seguridad** del archivo `.jks` y de su contraseña en un lugar seguro (un gestor de contraseñas y un disco aparte). Nunca la subas a git ni la compartas.
- Para compilar en local, crea `keystore.properties` en la raíz del proyecto:

  ```properties
  storeFile=/ruta/a/dingo-release.jks
  storePassword=...
  keyAlias=dingo-release
  keyPassword=...
  ```

- Crear una clave nueva (solo la primera vez):

  ```bash
  keytool -genkeypair -v -keystore dingo-release.jks -alias dingo-release \
    -keyalg RSA -keysize 4096 -validity 10950 -dname "CN=Dingo IPTV, O=Dingo IPTV"
  ```

### Huella del certificado oficial

Así puedes comprobar que un APK es el de este proyecto:

```
SHA-256: EB:1A:84:86:0B:94:BA:21:B2:AA:F9:A5:70:BE:78:7A:13:22:3E:9B:87:BE:6A:B0:4C:CA:5B:A5:38:E7:32:F8
```

```bash
apksigner verify --print-certs dingo-iptv.apk
```

Si la huella no coincide, **no instales ese APK**. Sin una clave de firma (por ejemplo en un fork), la compilación de lanzamiento sale sin firmar.

## Publicar una versión (automático)

1. **Una sola vez**, guarda la clave como secretos del repositorio (*Settings → Secrets and variables → Actions*):

   | Secreto | Valor |
   |---|---|
   | `DINGO_KEYSTORE_BASE64` | el `.jks` en base64: `base64 -w0 dingo-release.jks` (en Windows: `certutil -encode` o `[Convert]::ToBase64String([IO.File]::ReadAllBytes("dingo-release.jks"))`) |
   | `DINGO_KEYSTORE_PASSWORD` | contraseña del almacén |
   | `DINGO_KEY_ALIAS` | `dingo-release` |
   | `DINGO_KEY_PASSWORD` | contraseña de la clave |

2. Sube `versionName` y `versionCode` en `build.gradle`.
3. Mueve lo de «Sin publicar» de [`CHANGELOG.md`](../CHANGELOG.md) a una sección nueva con la versión y la fecha, y escribe las notas en `docs/releases/vX.Y.Z.md`.
4. Haz commit, crea la etiqueta y súbela:

   ```bash
   git tag -a v1.0.0 -m "Dingo IPTV 1.0.0"
   git push origin main v1.0.0
   ```

Sube también `version` en `webos/app/appinfo.json`, `webos/package.json` y `D.VERSION` de `webos/app/js/app.js`.

El flujo [`release.yml`](../.github/workflows/release.yml) comprueba que la etiqueta coincide con `versionName` y con la versión de webOS, pasa las pruebas de las dos apps, compila y firma el APK, empaqueta el `.ipk` de webOS y crea la publicación con `dingo-iptv.apk`, `dingo-iptv-webos.ipk` y sus sumas de verificación `.sha256`.

## Publicar una versión (a mano)

```bash
./gradlew testDebugUnitTest assembleRelease
mkdir -p dist
cp build/outputs/apk/release/DingoIPTV-release.apk dist/dingo-iptv.apk
(cd dist && sha256sum dingo-iptv.apk > dingo-iptv.apk.sha256)

git tag -a v1.0.0 -m "Dingo IPTV 1.0.0"
git push origin main v1.0.0
gh release create v1.0.0 dist/dingo-iptv.apk dist/dingo-iptv.apk.sha256 \
  --title "Dingo IPTV v1.0.0" --notes-file docs/releases/v1.0.0.md
```

## Comprobar la descarga

```bash
sha256sum -c dingo-iptv.apk.sha256
```
