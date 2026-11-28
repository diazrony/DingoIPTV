# Dingo IPTV

Reproductor IPTV para Android TV: convierte la cuenta de un **Proveedor** en TV en vivo, películas y series que varias personas del hogar usan con el control remoto, cada una desde su **Perfil**.

## Personas y cuentas

**Perfil**:
Una persona del hogar dentro de la app, con sus propios **Favoritos**, **Para ver** y **Últimos vistos**.
_Avoid_: Usuario, viewer, espectador

**Proveedor**:
La cuenta IPTV contratada por el hogar, identificada por servidor, usuario y contraseña, de la que salen todos los canales, películas y series. La app usa un solo **Proveedor** a la vez.
_Avoid_: Servidor, cuenta, profile

**Usuario**:
El nombre de acceso a la cuenta del **Proveedor**, que va junto con la contraseña. Nunca se refiere a una persona del hogar; para eso existe **Perfil**.

## Contenido

**Contenido**:
Cualquier cosa del **Proveedor** que se puede ver: un **Canal**, una **Película**, una **Serie** o un **Episodio**. Su nombre es el título.
_Avoid_: Título (como término general), item, stream

**Canal**:
Una señal de televisión en vivo del **Proveedor**.
_Avoid_: Stream, señal, estación

**Catálogo**:
Todos los **Canales**, **Películas** y **Series** de un **Proveedor**, descargados y guardados en el dispositivo para consultarlos al instante. Es de todo el hogar: no cambia de un **Perfil** a otro, a diferencia de **Favoritos**, **Para ver** y **Últimos vistos**.
_Avoid_: Biblioteca, lista de canales, contenido (como conjunto)

**TV en vivo**:
La sección donde se navegan y reproducen los **Canales**.
_Avoid_: Guía en vivo, canales

**Guía**:
La programación de horarios que el **Proveedor** publica para sus **Canales**. Algunos **Proveedores** no la entregan.
_Avoid_: EPG, parrilla, programación

**Programa**:
Una emisión de un **Canal** con hora de inicio y de fin, según la **Guía**.
_Avoid_: Evento, show, emisión

**Película**:
Un **Contenido** bajo demanda que se ve completo de una sola vez.
_Avoid_: VOD, filme

**Serie**:
Un **Contenido** bajo demanda organizado en temporadas de **Episodios**.
_Avoid_: Show, programa

**Episodio**:
Una parte de una **Serie**, dentro de una temporada.
_Avoid_: Capítulo

**Visto**:
Estado de una **Película** o un **Episodio** que se reprodujo hasta el final. Un **Canal** nunca está **Visto**.
_Avoid_: Terminado, completado

## Listas guardadas

Cada lista pertenece a la pareja **Perfil** + **Proveedor**: al cambiar de **Proveedor** las listas del anterior dejan de verse, y reaparecen si se vuelve a él.

**Favoritos**:
Lo que un **Perfil** vuelve a ver una y otra vez, sobre todo **Canales**. De una **Serie** se guarda la **Serie** completa, no un **Episodio**.
_Avoid_: Me gusta, guardados

**Para ver**:
Lo que un **Perfil** tiene pendiente de ver, con o sin hora. De una **Serie** se guarda la **Serie** completa. Un mismo **Contenido** puede estar a la vez en **Favoritos** y en **Para ver**.
_Avoid_: Ver después, lista, cola

**Recordatorio**:
Un elemento de **Para ver** al que el **Perfil** le puso fecha y hora a mano. Avisa solo dentro de la app ("Ya es hora") y no está ligado a ningún **Programa** de la **Guía**.
_Avoid_: Alarma, alerta, aviso

**Últimos vistos**:
Lo que un **Perfil** reprodujo recientemente, con el punto donde se quedó. Cada **Serie** aparece una sola vez, con su **Episodio** más reciente, o con el siguiente si ese ya está **Visto**.
_Avoid_: Historial, recientes

## Reproducción

**Multipantalla**:
Ver hasta cuatro **Canales** a la vez en una sola pantalla, con el audio de uno solo.
_Avoid_: Mosaico, multiview
