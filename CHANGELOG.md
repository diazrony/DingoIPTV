# Registro de cambios

Todos los cambios importantes del proyecto se anotan aquí. El formato sigue [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/) y el proyecto aspira a seguir [Versionado Semántico](https://semver.org/lang/es/).

## [Sin publicar]

## [1.1.1] - 2026-11-29

### Cambiado

- **Reproductor** (Android TV y webOS): ya no hay botones de pausa ni ±10 s; los controles son solo el título y la barra de avance con un marcador, como en las apps de streaming. ↑ oculta los controles (igual que Atrás) y, con ellos ocultos, muestra la barra. ← y → mueven el marcador, OK aplica el salto al instante o, sin salto pendiente, pausa y reanuda. En pausa se ve un Play grande. Con el dedo o el puntero se toca o arrastra la barra.

### Corregido

- La TV ya no entra en suspensión ni protector de pantalla mientras se reproduce un video (Android TV mantiene la pantalla encendida mientras hay video en marcha o cargando).

## [1.1.0] - 2026-11-28

### Cambiado

- **Perfiles** (Android TV y webOS): «¿Quién va a ver?» muestra todos los perfiles con avatar y la opción de agregar uno. **Administrar perfiles** permite cambiar el nombre (antes no se podía) o quitar un perfil, con confirmación. El nombre se valida (obligatorio, sin duplicados) y el formulario es el nuevo campo para control remoto. **Cerrar sesión** borra los datos de acceso del proveedor y vuelve a la pantalla de acceso; perfiles y favoritos se conservan. Ajustes en webOS ya no mezcla el alta de perfiles.
- **Reproductor** (Android TV y webOS) al estilo de las apps de streaming grandes: ← y → saltan 10 s por toque, mantener la tecla acelera poco a poco (10, 30 y 60 s) en vez de dispararse, y los saltos se aplican juntos al dejar de pulsar, con vista previa del destino en la barra. **Atrás** primero oculta los controles y solo sale del video si ya estaban ocultos. Controles propios con ±10 s y pausa, que se ocultan solos a los 4 s.
- **Formularios para el control remoto**: etiqueta siempre visible con número de paso, ejemplo en gris, ayuda y error propios de cada campo, halo grueso al enfocar, y `https://` se agrega solo si no se escribe. Aplica a Conectar proveedor y a los nombres de perfil.

### Añadido

- **Versión para LG webOS** (`webos/`, ver `docs/WEBOS.md`): app web empaquetable como `.ipk` con conexión al Proveedor, Perfiles, TV en vivo, Películas, Series, búsqueda, Favoritos, Para ver, Últimos vistos y reproductor, manejable con el control remoto.

## [1.0.0] - 2026-11-28

Primera versión pública.

### Añadido

- Migración a **Kotlin + Jetpack Compose** (ADR 0002): capa de datos con Room, WorkManager y Paging.
- Flujo **Conectar Proveedor → Perfil → Catálogo**, con descarga local del Catálogo (TV, películas y series), reanudable y con avance real.
- **Búsqueda global** en TV, películas y series, sin distinguir mayúsculas ni acentos, con **dictado por voz**.
- **Detalle rediseñado** de películas y series con datos del proveedor (nota, año, duración, géneros, reparto, director, sinopsis).
- **Episodios** con imagen, duración, sinopsis, progreso por episodio y botón principal «Continuar» / «Siguiente».
- **Favoritos**, **Para ver** (con recordatorio dentro de la app) y **Últimos vistos** por Perfil.
- **Selector de Perfiles**: elegir, agregar y quitar.
- **Interfaz de celular** (vertical y horizontal) con toque, además de la de TV con control remoto.
- Reproductor con Media3: avisos claros ante señal lenta o errores, y recuerda dónde te quedaste.
- Iconos propios en toda la interfaz.
- Documentación del proyecto para su publicación como código abierto (licencia Apache 2.0).
- **Versiones firmadas y optimizadas (R8)** publicadas en GitHub Releases, con suma de verificación y flujo automático de publicación (`docs/RELEASING.md`).

### Cambiado

- Rebranding de **Rabbit IPTV** a **Dingo IPTV** (identificador `com.dingoiptv.tv`, ver ADR 0001).
- La versión de la app pasa de 0.16.0 a **1.0.0** (`versionCode` 10000).
- Base de datos local a la versión 2, con migración que conserva Perfiles, Favoritos, Para ver y Últimos vistos y vuelve a descargar el Catálogo.

### Pendiente

- Guía de programación (EPG), Multipantalla, saltos de ±15 s, selección de audio y datos de señal.
- Retirar el código heredado en Java.
