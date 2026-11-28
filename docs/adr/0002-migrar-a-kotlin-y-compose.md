# La app se reescribe en Kotlin con Jetpack Compose y Compose for TV

La app era un solo `MainActivity.java` de unas 2,150 líneas con vistas creadas a mano, y ahora debe cubrir celular y Android TV con el diseño del kit de Dingo IPTV, una guía de programación y nuevas distribuciones de Multipantalla. Decidimos migrar a Kotlin con Jetpack Compose (celular) y Compose for TV (`androidx.tv`) en lugar de aplicar el diseño sobre el código Java, porque se mantiene mejor a largo plazo y comparte la lógica entre las dos interfaces, aunque cuesta semanas de reescritura del reproductor, la Multipantalla y el cifrado de credenciales.

## Considered Options

- **Proyecto mixto:** mantener la lógica en Java (Proveedor, cifrado, listas, reproductor) y escribir solo la interfaz en Compose, ya que Java y Kotlin conviven en el mismo proyecto. Se descartó para quedarse con un solo lenguaje, aun a costa de reescribir lógica que ya funcionaba.

## Consequences

- La app en Java sigue funcionando mientras se construye la nueva; se borra cuando la versión de TV hace todo lo que hacía la anterior. El orden es: capa de datos, interfaz de TV, interfaz de celular.
- Una sola app para celular y TV, con dos interfaces sobre la misma lógica.
- Los datos locales pasan a Room sin migrar los anteriores (el cambio a `com.dingoiptv.tv` ya empieza de cero, ver ADR 0001).
