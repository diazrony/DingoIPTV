# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Público general hispanohablante que ya tiene contratado un proveedor IPTV y busca un reproductor para su Android TV y su celular Android. La app se distribuye en tienda (Play Store u otra); el usuario la descarga, introduce los datos de su proveedor y la usa desde el sofá con el control remoto. En un mismo hogar la comparten varias personas, cada una con su perfil.

## Product Purpose

Dingo IPTV es un reproductor, no un servicio de contenido: no incluye canales ni listas. Convierte la cuenta IPTV del usuario en una experiencia de TV ordenada (guía en vivo, películas y series) que se maneja cómodamente con el control remoto. El éxito es que el usuario encuentre y reproduzca lo que quiere ver con pocos clics y vuelva a lo que dejó a medias.

## Positioning

La diferencia frente a los reproductores IPTV de hoy, que se quedan pegados, pierden el historial y son difíciles de usar, está en cuatro compromisos y tres funciones.

Compromisos (prioridad sobre cualquier función nueva):

- **Rápida:** la app responde al instante aunque el **Proveedor** tarde; muestra lo que ya conoce mientras actualiza y nunca bloquea la interfaz esperando la red.
- **Honesta con la señal:** cuando la señal del **Proveedor** va lenta o se corta, lo dice en lenguaje claro y en el momento, en vez de quedarse congelada sin explicación.
- **Memoria confiable:** **Últimos vistos** y el punto donde se quedó cada **Perfil** no se pierden, aunque la app se cierre, la TV se apague o la señal falle.
- **Amigable:** se entiende sin manual, desde el control remoto o el celular.

Funciones distintivas:

- **Multipantalla:** mosaico de hasta cuatro canales en vivo a la vez, con elección del audio activo.
- **Privacidad local:** sin cuentas ni nube propias; perfiles, historial, favoritos y recordatorios viven en el dispositivo y las credenciales del proveedor se cifran con Android Keystore.
- **Perfiles familiares:** historial, favoritos, "Para ver" y recordatorios separados por persona dentro del mismo televisor.

## Operating Context

- Android TV (launcher Leanback), orientación horizontal, navegación con D-pad del control remoto; se ve a distancia de sala de estar.
- Celular Android, en vertical y con pantalla táctil; la Multipantalla gira a horizontal al verse en pantalla completa.
- El usuario configura el proveedor en **Configuración → Agregar proveedor** (servidor, usuario y contraseña) y la app prueba la conexión antes de guardar.

## Capabilities and Constraints

- Secciones: Inicio, TV en vivo (guía por categorías, búsqueda, vista previa y pantalla completa), Películas, Series (temporadas y episodios, siguiente episodio), Favoritos, Para ver, Últimos vistos, recordatorios ("Ya es hora"), perfiles de usuario y configuración.
- Reproducción: reanudar desde la posición guardada o desde el inicio, saltos de ±15 s, pistas de audio, y datos de la señal (resolución, bitrate, búfer, retraso respecto al directo).
- Se integra con proveedores mediante la API tipo Xtream (`player_api.php`); el formulario exige una URL HTTPS.
- Código actual: app nativa en Java concentrada en `src/MainActivity.java`, solo para TV. Decidido migrar a Kotlin con Jetpack Compose (celular) y Compose for TV (ver `docs/adr/0002-migrar-a-kotlin-y-compose.md`). minSdk 24, compileSdk 36.
- Guía de programación (EPG) del Proveedor: se agrega; si un Proveedor no la entrega, TV en vivo muestra solo la lista de canales.
- Toda la interfaz está en español.
- Terminología de la app: "TV en vivo", "Guía en vivo", "Multipantalla"/"mosaico", "Para ver", "Últimos vistos", "Perfil", "Proveedor IPTV".

## Brand Commitments

- El nombre es **Dingo IPTV** (reemplaza a "Rabbit IPTV" desde noviembre de 2026). "Rabbit" y "SalaTV" son nombres anteriores; "SalaTV" solo sobrevive en identificadores internos (`mx.salatv.player`, claves de almacenamiento) y ninguno de los dos debe aparecer de cara al usuario.
- Logo: un dingo de perfil en ocre con un triángulo de "play" como ojo, dentro de un círculo café, y el texto "dingo iptv" (Poppins Bold para "dingo", Poppins Medium para "iptv"). El kit completo, con originales SVG y recursos para Play Store, está en `brand/dingo/` (ver `brand/dingo/LEEME.md`).
- Paleta "Desierto", obligatoria: Ocre `#E8833A`, Ocre oscuro `#C4621F`, Óxido `#A14E14`, Café `#3B2416` y Arena `#F6E7D2`.
- Tipografía de marca: Poppins.

- Referencia de interfaz: kit `dingo-iptv-kit-para-ia` (pantallas de celular y TV, tokens y especificaciones). Es inspiración, no una copia exacta; sus nombres ceden ante `GLOSSARY.md` (Multipantalla, Favoritos, Para ver, Últimos vistos).

## Evidence on Hand

- No hay testimonios, métricas de uso, reseñas ni prensa. No se deben inventar.
- La app no ofrece contenido propio; ningún material debe sugerir que incluye canales o películas.

## Product Principles

1. **Primero la velocidad:** nada nuevo entra si hace que la app se sienta más lenta o se quede pegada; ante la duda, mostrar lo guardado y actualizar después.
2. **El control remoto manda:** todo debe poder alcanzarse con el D-pad y OK, con un foco siempre visible y predecible.
3. **Lo del usuario se queda en su TV:** ninguna función nueva debe requerir una cuenta o un servidor de Dingo IPTV.
4. **Cada persona, su espacio:** las funciones de historial y guardado deben respetar el perfil activo.
5. **Volver a lo que estabas viendo:** reanudar, el siguiente episodio y los últimos vistos van antes que el descubrimiento.
6. **Errores claros y honestos:** cuando el **Proveedor** falla o la señal va lenta, decir qué pasó y qué puede hacer la persona, sin culpar a la app ni ocultarlo.

## Accessibility & Inclusion

- Lectura a distancia de 10 pies y navegación solo con el control remoto.
- La interfaz ya anuncia estados para TalkBack (p. ej. "seleccionado para multipantalla", "activar audio"); hay que mantener ese soporte.
