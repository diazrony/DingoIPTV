# Arquitectura

Visión general del código de Dingo IPTV. Para el vocabulario del dominio ve a [GLOSSARY.md](../GLOSSARY.md), para los principios de producto a [PRODUCT.md](../PRODUCT.md) y para las decisiones difíciles de revertir a [docs/adr](adr).

## Panorama

Una sola app Android (`com.dingoiptv.tv`) para **TV y celular**, escrita en Kotlin con Jetpack Compose. Todo vive en el dispositivo: no hay servidor propio.

```
 Proveedor IPTV (API Xtream, HTTPS)
        │
        ▼
 XtreamClient ──► CatalogSyncer ──► Room (dingo.db) ──► CatalogRepository ─┐
        │              ▲ WorkManager                                       │
        │                                                                  ▼
        └──────────────► AppViewModel ◄── DingoRepository ◄── Room   Pantallas Compose
                              │            (Perfiles, Favoritos,         (TV y celular)
                              ▼             Para ver, Últimos vistos)
                          Media3 / ExoPlayer
```

## Estructura de carpetas

El proyecto usa una disposición propia (no la estándar `app/src/main`): ver `build.gradle`.

| Carpeta | Contenido |
|---|---|
| `src/data/` | Modelos (`Content`, `Category`…), `ProviderAccount`, `XtreamClient`, `CredentialVault`, `DingoRepository` |
| `src/data/db/` | Entidades y DAO de Room, migraciones |
| `src/data/catalog/` | Descarga y lectura del Catálogo (`CatalogSyncer`, `CatalogRepository`, `SearchKey`) |
| `src/ui/` | Pantallas Compose, tema, componentes (`Controls.kt`, `Icons.kt`), `AppViewModel` |
| `src/DingoApp.kt` | `Application`, contenedor de dependencias y el `Worker` de sincronización |
| `src/MainActivity.java` | Código heredado de la primera versión; se retira al terminar la migración |
| `test/` | Pruebas unitarias sin dispositivo |

## Capas

### Proveedor y credenciales

- `ProviderAccount` valida y modela los datos de acceso: solo HTTPS, sin credenciales incrustadas en la URL. Su `id` es un hash SHA-256 de servidor + usuario, así separa los datos de cada cuenta.
- `XtreamClient` habla con `player_api.php` a través de una interfaz `HttpTransport` (inyectable, por eso se prueba sin red). Los errores se traducen a mensajes en español claro.
- `CredentialVault` cifra la contraseña con AES-GCM usando una clave del **Android Keystore**.

### Catálogo local

- `CatalogSyncer` descarga **categoría por categoría** (primero TV en vivo y luego películas y series en paralelo) y guarda cada categoría en una **transacción**, así nunca queda a medias.
- La descarga es **reanudable**: `catalog_runs.completedAt == 0` significa incompleta, y cada categoría marca en qué «generación» se actualizó. Al reabrir la app continúa solo con lo que falta. Pasadas 12 horas, o al forzarlo, empieza una generación nueva y mantiene lo ya mostrado hasta reemplazar cada categoría.
- `CatalogSyncWorker` (WorkManager) la ejecuta como trabajo único con restricción de red y reintentos.
- `CatalogRepository.progress()` combina la base de datos y el estado en memoria (`SyncStatus`) para mostrar el avance real.
- Un contenido guardado que desaparece del Catálogo se marca «Ya no disponible», **solo** cuando la descarga ya terminó, para no marcar como perdido lo que aún no llegó.

### Búsqueda

- Cada fila del Catálogo guarda `searchKey`: el título en minúsculas y sin acentos (`searchKey()`).
- La consulta usa `LIKE '%término%'` sobre esa columna, deduplica por id y ordena primero los que empiezan por el término. La interfaz espera 250 ms tras la última tecla (`debounce`).
- «Todo» muestra una vista previa por sección; elegir una sección lista todos los resultados con **Paging 3**.
- El dictado usa `SpeechRecognizer` y solo aparece si el dispositivo lo trae.

### Datos del usuario

`DingoRepository` guarda Perfiles, Favoritos, Para ver (con recordatorio) y el progreso. Todo está acotado por **Perfil activo + Proveedor**. «Últimos vistos» colapsa los episodios de una serie en uno solo.

### Interfaz

- `AppViewModel` mantiene la pantalla actual (`Screen`) y los flujos de estado. La navegación es un `sealed interface` sencillo, sin librería de navegación.
- **Componentes propios** (`Controls.kt`): `Button`, `Card` e `IconButton` construidos sobre Material 3 `Surface`. Responden al **toque** y al **foco del control remoto** con el mismo código (los componentes de `androidx.tv` solo atienden al foco).
- `isCompact()` decide el diseño: pantallas pequeñas (celular, vertical u horizontal) usan una columna, navegación inferior y chips; las amplias (TV, tableta) usan el diseño de varias columnas.
- Iconos propios como `ImageVector` (`Icons.kt`), sin dependencia de `material-icons-extended`.
- Imágenes con **Coil**; listas con `LazyColumn`/`LazyVerticalGrid` y `key` estables.

### Reproducción

`PlayerScreen` usa **Media3/ExoPlayer** con HLS. Los canales en vivo resuelven su dirección real con `XtreamClient.resolveLive`, que solo acepta redirecciones a HTTPS o al puerto de video del proveedor. Para películas y episodios se permite la redirección entre protocolos (el proveedor suele pasar de HTTPS a un servidor de video en HTTP). El progreso se guarda cada pocos segundos.

## Base de datos

Room, archivo `dingo.db`. Las migraciones están en `src/data/db/Daos.kt`.

| Versión | Cambio |
|---|---|
| 1 | Esquema inicial (Perfiles, Proveedor, Favoritos/Para ver, Progreso, Catálogo) |
| 2 | Columna `searchKey` en el Catálogo; vacía el Catálogo para volver a descargarlo. **No toca** Perfiles, Favoritos, Para ver ni Últimos vistos |

Regla del proyecto: el **Catálogo es desechable** (se puede volver a bajar) y los **datos de la persona no**. Toda migración debe conservar estos últimos.

## Pruebas

Pruebas unitarias en `test/`, sin dispositivo y sin red: cliente Xtream con transporte simulado, sincronización del Catálogo con un DAO en memoria, estantes, claves de búsqueda y lectura de fichas.
