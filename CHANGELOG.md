# Registro de cambios

Todos los cambios importantes del proyecto se anotan aquí. El formato sigue [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/) y el proyecto aspira a seguir [Versionado Semántico](https://semver.org/lang/es/).

## [Sin publicar]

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
