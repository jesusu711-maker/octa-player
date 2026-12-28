<p align="center">
  <img src="assets/banner.svg" alt="OctaPlayer — Tu música y tus videos, sin anuncios y sin internet" width="100%">
</p>

# OctaPlayer

**Tu música y tus videos, sin anuncios y sin internet.**

OctaPlayer es un reproductor local para Android que lee los archivos de música y video que **ya tienes en tu teléfono o tablet**. Nada de catálogos, nada de cuentas, nada de comerciales: abres la app, aceptas el permiso de lectura de tu biblioteca y tus archivos aparecen solos, listos para reproducir.

![Icono de OctaPlayer](assets/icon.svg)

## Características

- 🎵 **Mi música**: todos tus archivos de audio del dispositivo en un solo apartado, con conteo de pistas.
- 🎬 **Video**: todos tus archivos de video en otro apartado, con reproducción de imagen en pantalla.
- 🔍 **Buscador** en vivo para filtrar por título o artista.
- ▶️ Reproductor completo: play/pausa, siguiente/anterior, barra de progreso con seek, **aleatorio** y **repetir** (no / todas / una), con avance automático a la siguiente pista.
- 💿 **Pantalla «Ahora suena»** (v1.2): al tocar una canción se abre una pantalla aparte con un **vinilo que gira** mientras suena (carátula en el centro del disco, octagrama si no hay carátula), botón de regreso a la lista sin detener la música y la cola **«Siguen»** con las próximas pistas. En video, la misma pantalla con la imagen en grande.
- 🖼️ Carátulas y miniaturas cuando el sistema las proporciona, con título, artista, álbum y duración leídos de los metadatos de tus archivos.
- ↻ Botón para recargar la biblioteca si agregaste archivos nuevos.
- 📂 También puedes abrir un audio o video desde tu explorador de archivos con **«Abrir con OctaPlayer»**.
- 🌙 Tema oscuro, interfaz en español, funciona en teléfono y tablet.
- 🪶 **Solo 182 KB.** Sin librerías pesadas, sin servicios en segundo plano.

## Formatos

OctaPlayer lista y reproduce los formatos que tu dispositivo soporta mediante el reproductor del sistema (MediaPlayer):

- **Audio:** MP3, M4A, AAC, WAV, OGG, Opus, FLAC, AMR
- **Video:** MP4, MKV, WebM, 3GP, MOV, AVI, M4V

> Nota honesta: que un archivo aparezca en la lista no garantiza que se reproduzca. Algunos MKV/AVI usan códecs que el equipo no soporta; en ese caso la app te avisa en lugar de cerrarse.

## Instalación

1. Descarga **`OctaPlayer-v1.2.0.apk`** desde la sección [Releases](../../releases) de este repositorio.
2. Ábrela en tu teléfono o tablet. Android te pedirá permitir **«Instalar aplicaciones desconocidas»** para tu navegador o explorador de archivos; acéptalo (es el paso normal para instalar fuera de Play Store).
3. Toca **Instalar**.
4. Abre OctaPlayer y acepta el permiso para leer tu música y tus videos. Tus archivos aparecerán automáticamente en los apartados **Mi música** y **Video**. No necesitas elegir ninguna carpeta.

**Requisitos:** Android 8.0 o superior.

## Permisos y privacidad

OctaPlayer está hecho para no saber nada de ti:

- **Sin internet.** La app no tiene permiso de red: no puede conectarse a ningún servidor, ni siquiera si quisiera.
- **Sin anuncios, sin cuentas, sin rastreo.** No recopila, guarda ni comparte ningún dato.
- Permisos que sí pide, y para qué:
  - **Música y videos del dispositivo** (`READ_MEDIA_AUDIO` / `READ_MEDIA_VIDEO`; en Android 12 o anterior, almacenamiento): para listar y reproducir tus archivos. Nada sale de tu equipo.
  - **Mantener activo** (`WAKE_LOCK`): para que la música no se corte con la pantalla apagada.

## Limitaciones conocidas

- Está firmada con una clave de depuración (debug), normal para distribución directa fuera de Play Store. Si en el futuro cambia la clave de firma, habrá que desinstalar antes de actualizar.
- Todavía no tiene notificación de reproducción ni controles en la pantalla de bloqueo; la música sigue sonando en segundo plano mientras Android no cierre la app.
- La reproducción depende de los códecs del equipo (ver la nota en Formatos).
- Es un proyecto joven (v1.2): si algo falla, abre un *issue* contando tu modelo de teléfono, versión de Android y qué pasó.

## Capturas de pantalla

<p align="center">
  <img src="assets/screenshot-musica.jpg" width="300" alt="Apartado Mi música de OctaPlayer">
  <img src="assets/screenshot-video.jpg" width="300" alt="Apartado Video de OctaPlayer">
  <img src="assets/screenshot-ahora-suena.jpg" width="300" alt="Pantalla Ahora suena de OctaPlayer con vinilo girando">
</p>

*Capturas reales de OctaPlayer en un teléfono Android: Mi música (114 canciones), Video (55 videos) y la pantalla «Ahora suena» de la v1.2 con el vinilo girando y la cola «Siguen».*

## Licencia

[MIT](LICENSE) — úsala, modifícala y compártela libremente.
