# Rabbit IPTV

Reproductor para Android TV con guía de canales, películas y series. Incluye multipantalla, favoritos, recordatorios dentro de la app e historial por perfil local.

## Compilar

Se necesita Java 21 y el SDK de Android 36. Abre esta carpeta en Android Studio o configura la ruta del SDK mediante `ANDROID_HOME` y ejecuta:

```powershell
.\gradlew.bat assembleDebug
```

En macOS o Linux, usa `bash ./gradlew assembleDebug`. El APK de depuración se genera en `build/outputs/apk/debug/`.

## Configurar

En la TV, abre **Configuración → Agregar proveedor** e introduce los datos de tu proveedor IPTV. La app guarda sus credenciales en el dispositivo, protegidas con Android Keystore. Los perfiles, el historial y los recordatorios también se guardan localmente.
