# Dingo IPTV — kit de logo (paleta Desierto)

## Colores
| Nombre      | Hex       | Uso                                         |
|-------------|-----------|---------------------------------------------|
| Ocre        | `#E8833A` | Silueta del dingo, acentos sobre fondo oscuro |
| Ocre oscuro | `#C4621F` | Acento secundario (botones presionados, bordes) |
| Óxido       | `#A14E14` | "iptv" y acentos sobre fondo claro          |
| Café        | `#3B2416` | Fondo del ícono, texto principal, nariz     |
| Arena       | `#F6E7D2` | Fondos claros, ojo, pantalla de inicio      |

Tipografía: Poppins Bold ("dingo") y Poppins Medium ("iptv"). En los SVG el texto ya va convertido a trazos, así que no necesitas instalar la fuente.

## Carpetas

- `android/res/`: cópiala encima de `app/src/main/res/` de tu proyecto en Android Studio.
  - `mipmap-*/ic_launcher*.png`: íconos de la app en todas las densidades.
  - `mipmap-anydpi-v26/`: ícono adaptativo (Android 8+) con capa monocroma para los íconos temáticos de Android 13+.
  - `values/colors_dingo.xml`: colores de la marca.
  - `drawable-*/splash_icon.png` + `values/splash_dingo.xml`: pantalla de inicio de Android 12+ (SplashScreen API).
  - `drawable-*/ic_stat_dingo.png`: ícono blanco para notificaciones.
- `google-play/`: ícono de 512×512 y gráfico destacado de 1024×500 para la ficha de Play Store.
- `logo/`: logos en PNG con fondo transparente (círculo, silueta sola, horizontal para fondo claro/oscuro, vertical).
- `splash/`: imagen de inicio a pantalla completa, por si haces una portada propia.
- `fuentes-svg/`: los originales vectoriales de todo lo anterior.

## Pantalla de inicio (Android 12+)
1. Agrega `implementation "androidx.core:core-splashscreen:1.0.1"`.
2. En el `AndroidManifest.xml`, pon `android:theme="@style/Theme.Dingo.Splash"` en tu Activity principal.
3. En `onCreate`, llama a `installSplashScreen()` antes de `super.onCreate(...)`.
4. En `splash_dingo.xml`, cambia `postSplashScreenTheme` por el tema de tu app.

## Notificaciones
`builder.setSmallIcon(R.drawable.ic_stat_dingo)`
