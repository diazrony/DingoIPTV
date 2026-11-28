# Política de seguridad

## Cómo reportar una vulnerabilidad

**No abras un issue público.** Usa el reporte privado de GitHub: en la pestaña **Security** del repositorio, elige **Report a vulnerability**. Si no está disponible, contacta al mantenedor desde su perfil de GitHub, sin dar detalles técnicos en público.

Incluye, si puedes:

- qué pasa y qué impacto tiene,
- pasos para reproducirlo y la versión o commit,
- una posible solución.

**Nunca incluyas credenciales reales de un proveedor.** Si necesitas mostrar una dirección, usa un ejemplo inventado como `https://tv.example.com`.

Intentaremos responder en unos días, mantenerte al tanto del arreglo y darte el crédito que quieras cuando se publique.

## Qué protege la app

- Las credenciales del proveedor se guardan **cifradas** (AES-GCM) con una clave del **Android Keystore**, que no sale del dispositivo.
- Los datos (perfiles, catálogo, historial) **solo viven en el dispositivo**; la app no envía nada a servidores del proyecto y no tiene analíticas.
- Las peticiones a la API del proveedor **solo se aceptan por HTTPS**, y la dirección no puede llevar usuario, contraseña, consulta ni fragmento incrustados.
- La app declara `allowBackup="false"`.

## Limitaciones conocidas

- Muchos proveedores redirigen el **video** a servidores con `http://` (sin cifrar). Por eso la app permite tráfico sin cifrar para reproducir contenido: la conexión se inicia siempre por HTTPS, pero la dirección a la que el proveedor redirige puede no estar cifrada. Si te preocupa, usa una red de confianza.
- La app no puede verificar que un proveedor sea legal o confiable.

## Versiones con soporte

Se da soporte a la **última versión publicada**; los arreglos de seguridad se aplican sobre la rama `main` y salen en una versión nueva. Descarga siempre los APK desde [GitHub Releases](https://github.com/diazrony/DingoIPTV/releases) y verifica su firma (ver `docs/RELEASING.md`).
