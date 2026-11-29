# Escenario UX (borrador para LG)

LG pide un documento de escenario de uso. Este es el contenido; pásalo a la plantilla oficial que descargues de Seller Lounge.

## Flujo general

1. **Primer uso:** la app abre en «Conecta tu proveedor». La persona escribe servidor (HTTPS), usuario y contraseña con el teclado virtual y elige **Conectar**. Se prueba la conexión; si falla, se muestra el motivo en la misma pantalla.
2. **Catálogo:** al entrar, el catálogo se descarga en segundo plano con una barra de avance. Mientras tanto se puede navegar por categorías (se piden directo al proveedor).
3. **Inicio:** estantes «Últimos vistos», «Para ver» y «Favoritos».
4. **Secciones:** barra superior con Inicio, TV en vivo, Películas, Series, Buscar y Ajustes, más el perfil activo.
5. **Detalle:** carátula, ficha, botones Reproducir/Continuar, Favoritos y Para ver; en series, temporadas y episodios.
6. **Reproductor:** pantalla completa con solo la barra de avance. ←/→ mueven el marcador 10 s (mantener acelera), OK aplica el salto o pausa/reanuda, ↑ y Atrás ocultan los controles (↑ con ellos ocultos muestra la barra) y, con todo oculto, Atrás vuelve.
7. **Perfiles:** si hay más de uno, se elige al abrir la app («¿Quién va a ver?»). Desde esa pantalla se administran (agregar, cambiar el nombre, quitar) y se cierra la sesión, que vuelve al acceso.

## Mapa de teclas

| Tecla | Acción |
|---|---|
| ↑ ↓ ← → | Mover el foco entre elementos (el seleccionado se resalta con un borde ocre) |
| OK | Activar el elemento enfocado |
| Atrás | Volver a la pantalla anterior; en Inicio, salir de la app |
| ◀◀ ▶▶ ▶ ❚❚ ■ | Reproductor: retroceder/avanzar 10 s, reproducir, pausar, detener |
| Puntero mágico | Pasar sobre un elemento lo enfoca; clic lo activa |

## Estados y errores

- Cargando: textos «Conectando con el proveedor…», «Cargando video…», «La señal va lenta. Cargando…», barra de avance del catálogo.
- Error de conexión o de cuenta: mensaje en español con botón **Reintentar** / **Volver**.
- Sin contenido: texto explicativo en cada estante o categoría vacía.
