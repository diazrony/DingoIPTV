# Componentes de terceros

Dingo IPTV usa software y recursos de terceros, cada uno con su propia licencia. Esta lista cubre lo que se incluye en la aplicación; las versiones exactas están en [`build.gradle`](build.gradle).

## Se distribuyen con la app

| Componente | Licencia |
|---|---|
| Kotlin y kotlinx.coroutines | Apache 2.0 |
| AndroidX: Compose (UI, Foundation, Material 3, Animation), Room, WorkManager, Paging, Lifecycle, Activity | Apache 2.0 |
| AndroidX TV Material (`androidx.tv:tv-material`) | Apache 2.0 |
| AndroidX Media3 (ExoPlayer, HLS, UI) | Apache 2.0 |
| Coil 3 (`coil-compose`, `coil-network-okhttp`) | Apache 2.0 |
| OkHttp y Okio (dependencias de Coil) | Apache 2.0 |
| Fuente **Poppins** (`assets/fonts/`, `res/font/`) | SIL Open Font License 1.1 — ver [`assets/fonts/Poppins-OFL.txt`](assets/fonts/Poppins-OFL.txt) |
| Trazos de los iconos de `Icons.kt` (derivados de Material Icons de Google) | Apache 2.0 |

## Solo para pruebas (no se distribuyen)

| Componente | Licencia |
|---|---|
| JUnit 4 | Eclipse Public License 1.0 |
| `org.json:json` | Licencia JSON |
| kotlinx-coroutines-test | Apache 2.0 |

## Texto de las licencias

- Apache License 2.0: [LICENSE](LICENSE) y <https://www.apache.org/licenses/LICENSE-2.0>
- SIL OFL 1.1: [`assets/fonts/Poppins-OFL.txt`](assets/fonts/Poppins-OFL.txt)

Si falta algún aviso o detectas un error en esta lista, abre un issue.
