# Historial de versiones

Control de versiones de OctaPlayer, con las fallas encontradas en cada una y por qué salió la actualización siguiente. Las versiones se probaron en un teléfono real antes de publicarse; cuando una falla se detectó ya instalada, se anota tal cual.

## v1.6.0 — 31 de diciembre de 2026

**Novedad:** video a pantalla completa con controles que se guardan solos.

- El video sale del espacio cuadrado del vinilo y ocupa toda la pantalla sin deformarse (franjas solo si la proporción no coincide), adaptable en vertical y en horizontal.
- Al girar el teléfono el video se reajusta sin reiniciarse ni perder la posición; la reproducción sigue en el servicio.
- Los controles van transparentes sobre el video (título, progreso, botones y demás) y se guardan solos tras 3 segundos dejando solo el video; con un toque reaparecen y con otro toque se vuelven a guardar. En pausa se quedan visibles y no se guardan mientras se arrastra el progreso.
- La música queda intacta: esto aplica solo cuando la pista actual es video; al pasar a una canción todo regresa al vinilo como estaba. Sin internet y sin permisos nuevos.

**Falla que corrige:** el video se reproducía en el mismo espacio que la música, encerrado en el cuadro del vinilo con los controles fijos abajo.

- Descarga: [OctaPlayer-v1.6.0.apk](https://github.com/jesusu711-maker/octa-player/releases/download/v1.6.0/OctaPlayer-v1.6.0.apk) (~218 KB)
- SHA-256: `c0bdc23d6975cf2c9294084c4c29a0f2b971e494baca534f7ceb3772a713f150`
- versionCode 11

## v1.5.2 — 30 de diciembre de 2026

**Novedad:** se retira la opción de Letras para quedarse 100% sin internet.

- Eliminado el botón LETRAS de «Ahora suena» y su código de lectura de letra embebida: sin conexión, casi ningún archivo trae la letra guardada, así que la opción no aportaba. No se agregó internet ni ningún permiso nuevo.
- «Reproduciendo…» ahora ocupa todo el ancho, centrado, con la cola abriéndose al tocarlo.

**Falla que corrige:** ninguna; fue una decisión de diseño para mantener la promesa de reproductor libre y sin anuncios ni internet.

- Descarga: [OctaPlayer-v1.5.2.apk](https://github.com/jesusu711-maker/octa-player/releases/download/v1.5.2/OctaPlayer-v1.5.2.apk) (~214 KB)
- SHA-256: `8d48c228aa1ff31d8fb9f246209dfbde26e860257c0f77f02c2c749d881132ce`
- versionCode 10

## v1.5.1 — 30 de diciembre de 2026

**Corrección:** iconos de anterior/siguiente espejados y nuevo eslogan.

- En «Ahora suena» el icono de anterior se dibujaba como siguiente (▶|) y el de siguiente como anterior (|◀): los botones ya hacían la acción correcta, pero se veían del lado opuesto. Corregida la geometría del icono; el orden visual y funcional es el estándar: aleatorio, anterior, play/pausa, siguiente, repetir. Notificación, pantalla de bloqueo y audífonos ya estaban correctos.
- La pantalla principal ya no dice solo «Música»: encabeza **OctaPlayer** con el eslogan *«Tu reproductor de música sin anuncios, libre como siempre has querido»*.

**Falla que corrige:** los iconos anterior/siguiente de la v1.5.0 se veían invertidos y no se sabía si se iba a la pista de atrás o a la que sigue.

- Descarga: [OctaPlayer-v1.5.1.apk](https://github.com/jesusu711-maker/octa-player/releases/download/v1.5.1/OctaPlayer-v1.5.1.apk) (~214 KB)
- SHA-256: `8005de1964c1488dd34221b2ab681614b30a456115d0a270a5d41db39ced0a55`
- versionCode 9

## v1.5.0 — 28 de diciembre de 2026

**Novedad:** seleccionar y eliminar canciones y videos.

- Mantener presionada una pista (o menú ⋮ → «Seleccionar para eliminar») activa la selección múltiple con casillas, conteo, «Todas» y cancelar; funciona en Canciones, Álbumes, Artistas, Carpetas, Listas, Favoritos y Video.
- Eliminar pide confirmación en la app (cuántos archivos, que se borran del dispositivo y no se puede deshacer desde OctaPlayer) y, en Android 11+, el consentimiento del sistema para todo el lote. Si se cancela en cualquier paso, no se borra nada.
- En listas propias se distingue «Quitar de esta lista» (no borra el archivo) de «Eliminar del dispositivo».
- Si se elimina la pista que suena, la reproducción avanza limpio a la siguiente; los archivos borrados salen de favoritos y listas.

**Falla que corrige:** ninguna; faltaba la opción de eliminar archivos desde la app.

- Descarga: [OctaPlayer-v1.5.0.apk](https://github.com/jesusu711-maker/octa-player/releases/download/v1.5.0/OctaPlayer-v1.5.0.apk) (~214 KB)
- SHA-256: `f13b932e999b64c9541e86ec3c3939f207d3bb22167420536a9779ff3a6658ce`
- versionCode 8

## v1.4.0 — 28 de diciembre de 2026

**Novedad:** reproducción en segundo plano real.

- Servicio en primer plano (`PlaybackService`, tipo `mediaPlayback`) dueño del reproductor y la cola: la música sigue al salir de la app, cambiar a otra, apagar la pantalla o quitar la app de recientes.
- Notificación persistente con carátula y acciones anterior / play-pausa / siguiente / cerrar; tocarla abre «Ahora suena» sin reiniciar la canción.
- Controles en pantalla de bloqueo y audífonos/Bluetooth (MediaSession), pausa con llamadas y al desconectar audífonos, bajar volumen cuando otra app pide sonido un momento.
- En video, al salir sigue el audio y al volver la imagen se reengancha sin reiniciar.

**Falla que corrige:** en la v1.3.2 la música se cortaba al instante al salir de la aplicación, porque la pantalla era dueña del reproductor y al cerrarse lo liberaba.

- Descarga: [OctaPlayer-v1.4.0.apk](https://github.com/jesusu711-maker/octa-player/releases/download/v1.4.0/OctaPlayer-v1.4.0.apk) (~210 KB)
- SHA-256: `5f726cdb967256b787f50d6751931deb441bc2ef1a2c7d0bcb7d939da9460978`
- versionCode 7

## v1.3.2 — 28 de diciembre de 2026

**Novedad:** pulido visual de la pantalla «Ahora suena» al nivel de los reproductores comerciales: vinilo detallado con surcos, brillo y carátula grande, brazo de tocadiscos metálico que se posa al reproducir y se retira al pausar, fondo degradado según el color de la carátula, iconos finos dibujados, progreso delgado, play circular grande, LETRAS y REPRODUCIENDO… con la cola abriéndose desde ahí. Respetado en los cinco temas.

**Falla que corrige:** ninguna de funcionamiento; la v1.3.1 ya reproducía, pero la pantalla se veía plana comparada con la referencia.

- versionCode 6 · SHA-256: `c7ffe6a1c0f144a2d5a9b6f3835fd728200ab3afbe8b011162bb83276c45fbbd`

## v1.3.1 — 28 de diciembre de 2026

**Corrección urgente de la v1.3.0.**

**Falla que corrige:** la v1.3.0 no reproducía ninguna pista al tocarla. La causa: en el rediseño cada fila de la lista ganó un botón ⋮ enfocable, y en Android un hijo enfocable dentro de una fila bloquea el click de la fila completa, así que el toque nunca llegaba al reproductor. Se corrigió bloqueando el foco de los descendientes de la fila y haciendo el botón no enfocable. Además, los errores de reproducción ahora se muestran en español con el motivo en vez de quedarse mudos.

- versionCode 5 · SHA-256: `d033134f8c2c354c25609b3a3d6e1887ba98b3568e88114ffc28a497daf0adbb`

## v1.3.0 — 28 de diciembre de 2026

**Novedad:** rediseño completo inspirado en reproductores comerciales y temas configurables.

- Pestañas Canciones, Listas de reproducción, Álbumes, Artistas y Carpetas; buscador, botón Aleatorio y orden.
- Listas propias persistentes y Favoritos con corazón; menú ⋮ por pista.
- Mini-reproductor flotante tipo píldora con botón de cola.
- «Ahora suena» con brazo de tocadiscos, ecualizador del sistema, repetir fragmento A-B, velocidad 0.5x–2x, letras embebidas y cola.
- Cinco temas configurables que se guardan entre aperturas.

**Falla conocida (corregida en v1.3.1):** no reproducía ninguna pista al tocarla, por el botón ⋮ bloqueando el click de la fila. No se recomienda instalar esta versión; usa la v1.3.1 o superior.

- versionCode 4 · SHA-256: `f2a6d10d7b498144e07cd873a603f92f0bb7b76c103d3dcc83b82215360d3203`

## v1.2.0 — 27 de diciembre de 2026

**Novedad:** pantalla «Ahora suena» estilo Spotify: al tocar una canción se abre una pantalla aparte con vinilo girando y carátula en el centro, botón de regreso a la lista sin detener la música y cola «Siguen» con las próximas pistas tocables. En video, la misma pantalla con la imagen en grande.

**Falla que corrige:** ninguna; fue una mejora pedida tras probar la v1.1.0.

- Descarga: [OctaPlayer-v1.2.0.apk](https://github.com/jesusu711-maker/octa-player/releases/download/v1.2.0/OctaPlayer-v1.2.0.apk) (182 KB)
- versionCode 3 · SHA-256: `39b707042c0644b917c0baa68d5ed32b9b5a6430bde632aa4ecf0c79871db262`

## v1.1.0 — 27 de diciembre de 2026

**Primera versión publicada.**

- Apartados **Mi música** y **Video** que leen automáticamente todos los archivos del dispositivo vía MediaStore, con conteo, buscador, carátulas y metadatos.
- Reproductor completo: play/pausa, siguiente/anterior, progreso con seek, aleatorio y repetir; video con imagen en pantalla.
- Sin internet, sin anuncios, sin cuentas. Icono de octagrama.

**Falla que corrige:** la v1.0 (no publicada) pedía elegir una carpeta manualmente y **se cerraba sola al seleccionarla**. La v1.1.0 eliminó ese flujo: con el permiso de biblioteca, los archivos aparecen solos.

- Descarga: [OctaPlayer-v1.1.0.apk](https://github.com/jesusu711-maker/octa-player/releases/download/v1.1.0/OctaPlayer-v1.1.0.apk) (174 KB)
- versionCode 2 · SHA-256: `c2cadc6958c2b8c09f440b5453aaf6abbb8cbaa11fa42efb77ce754806797e55`
