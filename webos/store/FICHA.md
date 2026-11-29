# Ficha para LG Seller Lounge

Todo lo que se pega en el formulario de [LG Seller Lounge](https://seller.lgappstv.com). Los formularios de LG cambian: confirma cada campo al enviarlo.

## Datos de la app

| Campo | Valor |
|---|---|
| Nombre | Dingo IPTV |
| ID de la app | `com.dingoiptv.tv` (no se puede cambiar después de publicar) |
| Versión | 1.1.1 (cada envío necesita una versión nueva: 1.1.2, 1.2.0…) |
| Paquete | `dist/com.dingoiptv.tv_1.1.1_all.ipk` (`cd webos && npm run package`) |
| Tipo | Web app, 1920x1080 |
| Categoría sugerida | Video / Entretenimiento |
| Idiomas de la interfaz | Español |
| Dispositivos | Probar en el simulador/TV real antes (webOS 4.0 o superior) |
| Política de privacidad | https://github.com/diazrony/DingoIPTV/blob/main/docs/PRIVACIDAD.md |
| Soporte | https://github.com/diazrony/DingoIPTV/issues |
| Licencia | Apache 2.0 (código abierto) |
| Edad / contenido | La app no trae contenido propio. El contenido lo pone el proveedor del usuario; indícalo en el cuestionario de clasificación. |

## Textos

**Descripción corta (60 caracteres, también va en `appinfo.json`):**
Reproductor IPTV con perfiles y búsqueda

**Descripción larga:**
Dingo IPTV convierte la cuenta IPTV que ya tienes contratada en una experiencia de TV ordenada: TV en vivo, películas y series, con búsqueda en todo el catálogo, perfiles para cada persona del hogar, favoritos y memoria de lo que ibas viendo.

• Perfiles separados: favoritos, «Para ver» y últimos vistos para cada persona.
• Catálogo local: se descarga una vez y navegar es instantáneo.
• Búsqueda en canales, películas y series, sin importar mayúsculas ni acentos.
• Detalle completo con sinopsis, reparto, temporadas y episodios con barra de avance.
• Continúa donde te quedaste y pasa solo al siguiente episodio.
• Avisos claros cuando la señal va lenta o falla.
• Se maneja con el control remoto y con el puntero mágico.
• Privada: sin cuentas, sin publicidad y sin analíticas. Tus datos se quedan en tu TV.

Dingo IPTV es solo un reproductor: no incluye ni recomienda canales, listas ni contenido. Necesitas los datos de acceso (servidor, usuario y contraseña) de un servicio IPTV que tengas derecho a usar. Código abierto (Apache 2.0).

**Palabras clave:** IPTV, reproductor, TV en vivo, películas, series, Xtream, perfiles.

## Imágenes

| Pieza | Archivo | Estado |
|---|---|---|
| Icono de la tienda 400x400 | `webos/store/icono-400x400.png` | Listo |
| Icono 80x80 y 130x130 de la app | `webos/app/icon.png`, `largeIcon.png` | Listo |
| Pantalla de inicio 1920x1080 | `webos/app/splash.png` | Listo |
| **Capturas de pantalla** | — | **Pendiente: hay que tomarlas en la TV o el simulador con la app funcionando** |

Para las capturas usa datos de un proveedor tuyo, sin mostrar usuario, contraseña ni contenido que LG pueda rechazar (violencia, sexo, azar, religión, etc.). Tómalas con el simulador de webOS TV (`ares-inspect`/IDE) o con la captura de la TV. Hacen falta al menos las de Inicio, un catálogo, un detalle y el reproductor.
