<p align="center">
  <img src="assets/banner.svg" alt="OctaPlayer — Tu reproductor de música sin anuncios, libre como siempre has querido" width="100%">
</p>

# OctaPlayer

**Tu reproductor de música sin anuncios, libre como siempre has querido.**

OctaPlayer es un reproductor local para Android que lee los archivos de música y video que **ya tienes en tu teléfono o tablet**. Nada de catálogos, nada de cuentas, nada de comerciales: abres la app, aceptas el permiso de lectura de tu biblioteca y tus archivos aparecen solos, listos para reproducir.

![Icono de OctaPlayer](assets/icon.svg)

## Descarga

**[OctaPlayer-v1.6.0.apk](https://github.com/jesusu711-maker/octa-player/releases/download/v1.6.0/OctaPlayer-v1.6.0.apk)** (~218 KB)

- **SHA-256:** `c0bdc23d6975cf2c9294084c4c29a0f2b971e494baca534f7ceb3772a713f150`
- **Requisitos:** Android 8.0 o superior (teléfono o tablet)
- **Paquete:** `com.sebas.reproductor` · versionCode 11

Historial completo de versiones, con las fallas encontradas y corregidas, en [CHANGELOG.md](CHANGELOG.md).

## Características

- 🎵 **Música con pestañas**: Canciones, Listas de reproducción, Álbumes, Artistas y Carpetas, todo leído automáticamente de tu biblioteca vía MediaStore, sin elegir carpetas.
- 🎬 **Video a pantalla completa** (v1.6): todos tus archivos de video en su propio apartado; al reproducir, el video sale del espacio del vinilo y ocupa toda la pantalla sin deformarse, adaptable en vertical y horizontal (al girar no se reinicia ni pierde la posición). Los controles van transparentes sobre el video, se guardan solos tras 3 segundos dejando solo el video y reaparecen con un toque.
- 📋 **Listas propias y favoritos**: crea, renombra y elimina listas; marca canciones con ♥ y encuéntralas en Favoritos. Se guardan en tu equipo.
- 🔍 **Buscador** en vivo, botón **Aleatorio** y orden por título, artista, duración o recientes.
- 💿 **Pantalla «Ahora suena»** pulida: vinilo detallado que gira con la carátula en el centro, brazo de tocadiscos que se posa al reproducir, fondo según el color de la carátula, ecualizador del sistema, repetir fragmento A-B, velocidad 0.5x–2x, favorito y cola «Reproduciendo…».
- 🗑️ **Seleccionar y eliminar** (v1.5): mantén presionada una canción o video para marcar varios y eliminarlos del dispositivo, con confirmación en la app y el consentimiento de Android. Nada se borra sin que lo confirmes; en tus listas, «Quitar de la lista» sigue sin borrar el archivo.
- 🔔 **Reproducción en segundo plano** (v1.4): la música sigue al salir de la app, cambiar a otra o apagar la pantalla, con **notificación** de controles (anterior / play-pausa / siguiente / cerrar) y controles en la **pantalla de bloqueo** y audífonos/Bluetooth. Se pausa con llamadas y al desconectar audífonos.
- 🎨 **Temas configurables**: cinco temas completos (Octa oscuro menta, Azul noche, Violeta, Rojo vinilo y Claro) que se guardan entre aperturas.
- 🖼️ Carátulas, título, artista, álbum y duración desde los metadatos de tus archivos; mensajes de error en español en lugar de cierres.
- 🪶 **Solo ~218 KB.** Sin librerías pesadas.

## Formatos

OctaPlayer lista y reproduce los formatos que tu dispositivo soporta mediante el reproductor del sistema (MediaPlayer):

- **Audio:** MP3, M4A, AAC, WAV, OGG, Opus, FLAC, AMR
- **Video:** MP4, MKV, WebM, 3GP, MOV, AVI, M4V

> Nota honesta: que un archivo aparezca en la lista no garantiza que se reproduzca. Algunos MKV/AVI usan códecs que el equipo no soporta; en ese caso la app te avisa en lugar de cerrarse.

## Instalación

1. Descarga **`OctaPlayer-v1.6.0.apk`** desde la sección [Releases](../../releases) de este repositorio.
2. Ábrela en tu teléfono o tablet. Android te pedirá permitir **«Instalar aplicaciones desconocidas»** para tu navegador o explorador de archivos; acéptalo (es el paso normal para instalar fuera de Play Store).
3. Toca **Instalar**. Si ya tenías una versión anterior, se instala encima sin desinstalar (misma firma).
4. Abre OctaPlayer y acepta el permiso para leer tu música y tus videos. Al reproducir por primera vez te pedirá permiso de notificaciones para los controles en segundo plano; si lo niegas, la música sigue igual.

**Requisitos:** Android 8.0 o superior.

## Permisos y privacidad

OctaPlayer está hecho para no saber nada de ti:

- **Sin internet.** La app no tiene permiso de red: no puede conectarse a ningún servidor, ni siquiera si quisiera.
- **Sin anuncios, sin cuentas, sin rastreo.** No recopila, guarda ni comparte ningún dato.
- Permisos que sí pide, y para qué:
  - **Música y videos del dispositivo** (`READ_MEDIA_AUDIO` / `READ_MEDIA_VIDEO`; en Android 12 o anterior, almacenamiento): para listar y reproducir tus archivos. Nada sale de tu equipo.
  - **Notificaciones** (`POST_NOTIFICATIONS`): para los controles de reproducción en segundo plano.
  - **Eliminar archivos** (solo al usar la función): en Android 11+ el borrado pasa por el consentimiento del sistema; en Android 8-9 se pide permiso de escritura de almacenamiento (`WRITE_EXTERNAL_STORAGE`, hasta API 28) en el momento de eliminar.
  - **Servicio en primer plano** (`FOREGROUND_SERVICE_MEDIA_PLAYBACK`) y **mantener activo** (`WAKE_LOCK`): para que la música no se corte al salir de la app o apagar la pantalla.

## Limitaciones conocidas

- Está firmada con una clave de depuración (debug), normal para distribución directa fuera de Play Store. Si en el futuro cambia la clave de firma, habrá que desinstalar antes de actualizar.
- La reproducción depende de los códecs del equipo (ver la nota en Formatos).
- Algunos fabricantes con ahorro de batería agresivo pueden detener servicios en segundo plano; si la música se cortara al salir, excluye OctaPlayer de la optimización de batería.
- Es un proyecto joven: si algo falla, abre un *issue* contando tu modelo de teléfono, versión de Android y qué pasó.

## Capturas de pantalla

<p align="center">
  <img src="assets/screenshot-musica.jpg" width="300" alt="Apartado Mi música de OctaPlayer">
  <img src="assets/screenshot-video.jpg" width="300" alt="Apartado Video de OctaPlayer">
  <img src="assets/screenshot-ahora-suena.jpg" width="300" alt="Pantalla Ahora suena de OctaPlayer con vinilo girando">
</p>

*Capturas reales de OctaPlayer en un teléfono Android.*

## Arquitectura

![Diagrama de arquitectura de OctaPlayer](assets/arquitectura.svg)

Todo local, sin internet: la app lee tus archivos vía MediaStore, el servicio de segundo plano mantiene la reproducción con notificación y pantalla de bloqueo, y tus listas, favoritos y tema se guardan en el equipo. La eliminación pasa por doble confirmación: la de la app y la de Android.

## Cierre de 2026

<p align="center">
  <img src="assets/cierre-2026.svg" width="420" alt="Tarjeta de cierre de año de OctaPlayer: 10 versiones publicadas en 5 días">
</p>

OctaPlayer cerró 2026 con **10 versiones publicadas en 5 días** (27–31 de diciembre de 2026), probadas en teléfono real: de la primera lista automática de música al video a pantalla completa, sin internet y sin anuncios.

## Licencia

[MIT](LICENSE) — úsala, modifícala y compártela libremente.
