# Cómo contribuir a Dingo IPTV

¡Gracias por querer ayudar! Este documento explica cómo preparar el proyecto y qué esperamos de una contribución.

Al participar aceptas el [Código de conducta](CODE_OF_CONDUCT.md). Las contribuciones se publican bajo la [licencia Apache 2.0](LICENSE) del proyecto.

## Antes de empezar

- Para un error o una idea pequeña, abre un **issue** y cuéntanos qué pasa o qué propones.
- Para un cambio grande (una pantalla nueva, cambiar la base de datos, añadir una dependencia), **abre primero un issue** para ponerte de acuerdo antes de escribir mucho código.
- Si encuentras una vulnerabilidad, no abras un issue público: lee [SECURITY.md](SECURITY.md).

> **Nunca** incluyas en issues, PR, capturas o registros tu servidor, usuario o contraseña reales de un proveedor IPTV, ni listas de canales o enlaces de contenido. Usa datos inventados (`https://tv.example.com`, `usuario`, `clave`).

## Preparar el entorno

Necesitas JDK 17 y el SDK de Android 36 (ver el [README](README.md#compilar)).

```bash
./gradlew testDebugUnitTest   # pruebas unitarias
./gradlew assembleDebug       # APK de depuración
```

Para probar en pantalla usa un emulador o un dispositivo real. La app se adapta sola: en un celular (vertical u horizontal) y en una TV. Prueba tu cambio en **las dos** formas si toca la interfaz: con toque y con control remoto (en el emulador, las flechas del teclado y Enter).

## Cómo está organizado el código

Una visión general está en [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). En resumen:

```
src/data/        modelos, cliente del proveedor, Room, sincronización del Catálogo
src/ui/          pantallas y componentes en Compose
test/            pruebas unitarias (sin dispositivo)
res/, assets/    recursos de Android
docs/adr/        decisiones de diseño importantes
```

## Lenguaje del dominio

El proyecto usa un vocabulario propio, definido en [GLOSSARY.md](GLOSSARY.md): **Proveedor, Perfil, Catálogo, Contenido, Canal, Película, Serie, Episodio, Favoritos, Para ver, Últimos vistos…**. Usa esos términos en el código, los textos y los mensajes de commit, y no inventes sinónimos. Si necesitas un concepto nuevo, propón añadirlo al glosario en tu PR.

Los principios de producto están en [PRODUCT.md](PRODUCT.md): velocidad primero, manejo con control remoto, datos locales, errores honestos. Un cambio que los contradiga probablemente será rechazado.

## Estilo de código

- **Kotlin** con el [estilo oficial](https://kotlinlang.org/docs/coding-conventions.html). Hay un `.editorconfig` en la raíz.
- Los textos que ve la persona están en **español claro**, sin tecnicismos ni códigos internos. Los errores dicen qué pasó y qué se puede hacer.
- Rendimiento: no bloquees el hilo principal, usa `key` en las listas perezosas y evita trabajo pesado dentro de `@Composable`.
- Comenta el **porqué**, no el qué.
- Cambios en la base de datos (Room): sube la versión y escribe una **migración** que conserve Perfiles, Favoritos, Para ver y Últimos vistos. El Catálogo sí se puede vaciar y volver a descargar.

## Pruebas

Toda lógica nueva fuera de la interfaz debe traer pruebas unitarias en `test/`. Las pruebas no deben depender de red, de un proveedor real ni de un dispositivo: usa los dobles que ya existen (por ejemplo `HttpTransport` y el DAO en memoria de `CatalogSyncerTest`).

## Enviar un pull request

1. Haz un fork y crea una rama desde `main` (`git switch -c mi-cambio`).
2. Haz commits pequeños y claros. Los mensajes pueden ir en español o inglés y deben decir **qué cambia y por qué**.
3. Comprueba que pasan las pruebas y que la app compila: `./gradlew testDebugUnitTest assembleDebug`.
4. Abre el PR contra `main` y rellena la plantilla. Si cambia la interfaz, indica cómo lo probaste (sin datos reales de un proveedor).
5. Responde a los comentarios; haremos la revisión lo antes posible.

## Traducciones

La interfaz está hoy solo en español. Si quieres ayudar a traducirla, abre un issue antes: primero hay que mover los textos a recursos de Android (`strings.xml`) y esa tarea está en la hoja de ruta.

## Decisiones de diseño

Las decisiones difíciles de revertir se registran como ADR en [docs/adr](docs/adr). Si tu cambio es una de ellas, añade un ADR nuevo.
