# Dingo IPTV para LG webOS

Versión para televisores **LG con webOS**. webOS no ejecuta APK: es una app web (HTML/CSS/JS) empaquetada como `.ipk`. Vive en [`webos/`](../webos) y reutiliza el diseño y las reglas de la app Android (API Xtream, Perfiles, Favoritos, Para ver, Últimos vistos, búsqueda sin acentos).

## Qué incluye

- Conectar proveedor (solo HTTPS, la conexión se prueba antes de guardar).
- Perfiles, Favoritos, Para ver y Últimos vistos, separados por Perfil.
- TV en vivo, Películas y Series por categorías; detalle con ficha, temporadas y episodios con progreso.
- Catálogo local en IndexedDB (descarga por categoría, avance visible, se renueva pasadas 12 h) y búsqueda en todo el catálogo.
- Reproductor nativo de la TV (HLS y archivos), con saltos de 10 s (mantener acelera), pausa, avisos de señal lenta y paso automático al siguiente episodio.
- Control remoto normal y puntero mágico.

No incluye todavía: Guía (EPG), Multipantalla, selección de audio ni recordatorios con hora de «Para ver».

## Instalar en la TV (modo desarrollador)

Necesitas Node.js 18+ y una TV LG con webOS 4.0 o superior, en la misma red que tu PC.

1. En la TV, instala la app **Developer Mode** desde LG Content Store, ábrela, inicia sesión con una cuenta LG Developer (gratis) y activa **Dev Mode Status** y **Key Server**. La TV se reinicia. Anota la IP y el **passphrase** que muestra.
2. En tu PC:
   ```
   cd webos
   npm install
   npx ares-setup-device --add tv --info "{'host':'IP_DE_LA_TV','port':'9922','username':'prisoner'}"
   npx ares-novacom --device tv --getkey      # pide el passphrase de la app Developer Mode
   npm run deploy                              # empaqueta, instala y abre la app
   ```
3. Para reinstalar tras cambios: `npm run deploy`. Para ver la consola: `npm run inspect`.

El `.ipk` queda en `dist/com.dingoiptv.tv_1.1.0_all.ipk`. Con Dev Mode la app caduca cada **1000 horas**: abre de nuevo Developer Mode en la TV y pulsa **Extend** (o vuelve a ejecutar `npm run launch`).

## Cómo está hecho

| Ruta | Contenido |
|---|---|
| `webos/app/` | La app web: `appinfo.json`, `index.html`, `css/`, `js/`, iconos |
| `webos/app/js/util.js`, `xtream.js`, `store.js` | Lógica pura (se prueba con Node) |
| `webos/app/js/catalog.js` | Catálogo en IndexedDB y búsqueda |
| `webos/app/js/nav.js` | Teclas del control y navegación espacial |
| `webos/app/js/screens.js`, `app.js` | Pantallas y router |
| `webos/services/com.dingoiptv.tv.service/` | Servicio JS de webOS que hace las peticiones a la API del proveedor |
| `webos/test/` | Pruebas: `cd webos && npm test` |

Decisiones:

- **Sin build ni dependencias**: scripts clásicos en ES5/ES6 básico, para que corra incluso en el navegador de webOS 4 (Chromium 53). Los módulos ES no cargan bajo `file://`.
- **CORS**: la app intenta primero la petición directa; si el navegador de la TV la bloquea, usa el servicio `com.dingoiptv.tv.service` (Node, sin CORS) y sigue usándolo. Solo hace GET por HTTPS a la API; el video nunca pasa por él.
- **Video**: se reproduce con el `<video>` nativo, que sigue redirecciones y soporta HLS, así que no hace falta resolverlas como en Android.
- **Datos**: Perfiles, Favoritos y progreso están en `localStorage`; el catálogo, en IndexedDB. A diferencia de Android no hay Keystore: la contraseña del proveedor se guarda en el almacenamiento aislado de la app, sin cifrar.

## Publicar en LG Content Store

Material listo en [`webos/store/`](../webos/store) y [`docs/PRIVACIDAD.md`](PRIVACIDAD.md):

| Qué | Dónde |
|---|---|
| Paquete `.ipk` | `cd webos && npm run package` → `dist/` |
| Datos de la ficha, textos y palabras clave | [`webos/store/FICHA.md`](../webos/store/FICHA.md) |
| Icono de tienda 400x400 | `webos/store/icono-400x400.png` |
| Política de privacidad | [`docs/PRIVACIDAD.md`](PRIVACIDAD.md) (publica el repositorio para tener su URL) |
| Escenario UX | [`webos/store/ESCENARIO-UX.md`](../webos/store/ESCENARIO-UX.md) |
| Autoevaluación | [`webos/store/AUTOEVALUACION.md`](../webos/store/AUTOEVALUACION.md) |

Pasos:

1. Prueba la app en una TV real o en el simulador y corrige lo que falle (la autoevaluación marca todo como «no verificado»).
2. Toma las capturas de pantalla (ver `FICHA.md`).
3. Crea tu cuenta de vendedor en [LG Seller Lounge](https://seller.lgappstv.com).
4. Descarga la lista de autoevaluación oficial y llénala; adjunta el escenario UX.
5. Sube el `.ipk`, la ficha, las imágenes y una **cuenta de proveedor de prueba** para que QA pueda abrir la app.
6. Espera el resultado: LG prueba y devuelve la app con una lista de problemas si falla. Cada versión nueva repite el proceso y necesita un `version` mayor en `webos/app/appinfo.json`.

Lo que no puedo hacer por ti: crear la cuenta de vendedor, tomar capturas de una TV, entregar un proveedor de pruebas ni garantizar que LG acepte un reproductor de listas de usuario.

## Aún no probado en televisor

Se escribió y probó la lógica con Node, pero **no se ha probado en una TV real**. Al probarla, vigila sobre todo: que la petición directa a la API funcione o caiga bien al servicio, el foco con el control remoto, y que el video del proveedor arranque.
