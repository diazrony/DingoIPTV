# Autoevaluación (borrador)

LG exige llenar **su** lista oficial: descárgala de <https://webostv.developer.lge.com/distribute/app-self-checklist> (`documents_for_app_qa.zip`). Una lista faltante o desactualizada puede rechazar la app sin pasar por QA. Este borrador solo resume cómo cumple la app cada punto que LG publica; **falta confirmarlo en una TV real**.

| Punto de LG | Cómo se cumple | Verificado en TV |
|---|---|---|
| Todo se maneja con 4 flechas, OK y Atrás | `js/nav.js` (navegación espacial) | No |
| Todo seleccionable con el puntero mágico | Clic y `mouseover` en todo elemento `.f` | No |
| Todo objeto muestra efecto de selección | `.f:focus` con borde ocre; tarjetas crecen | No |
| Atrás en la página de entrada | `PalmSystem.platformBack()`; si no existe, `window.close()` | No |
| Texto mínimo 20 px, botones mínimo 64 px de alto | `css/app.css` | No |
| Indicador de carga | Mensajes de estado y barra del catálogo | No |
| Play/Pausa alternan; hay control sin teclas multimedia | OK alterna; ←/→ saltan | No |
| Teclado virtual en campos de texto | `<input>` nativos | No |
| Sin secretos en claro | Contraseña cifrada AES-GCM con clave no exportable (`js/vault.js`); no se escribe en claro | No |
| `appinfo.json` con id, title, type, main, icon, version | Completo, icono 80x80 | Sí (empaqueta) |
| Contenido prohibido (sexo, violencia, azar, etc.) | La app no trae contenido; lo pone el proveedor del usuario | — |

## Riesgos que conviene tener claros

- **Cuenta de prueba:** QA de LG necesita un proveedor IPTV con el que probar. Hay que entregar datos de acceso legítimos para la revisión; el proyecto no incluye ninguno.
- **Naturaleza de la app:** un reproductor que abre listas de terceros puede ser rechazado si LG considera que facilita contenido sin licencia. Deja claro en la ficha que no incluye contenido.
- **Servicio JS:** el puente `com.dingoiptv.tv.service` solo se usa si la TV bloquea la petición directa por CORS. No está probado en TV; si LG pone reparos, puede quitarse.
- **Cambios posteriores:** cada versión nueva pasa otra vez por aprobación.
