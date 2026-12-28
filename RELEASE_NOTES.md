# OctaPlayer v1.2.0

**Tu música y tus videos, sin anuncios y sin internet.**

Actualización de OctaPlayer, el reproductor local para Android que lee los archivos que ya tienes en tu teléfono o tablet.

## ⬇️ Descarga

**[OctaPlayer-v1.2.0.apk](https://github.com/jesusu711-maker/octa-player/releases/download/v1.2.0/OctaPlayer-v1.2.0.apk)** (182 KB)

- **SHA-256:** `39b707042c0644b917c0baa68d5ed32b9b5a6430bde632aa4ecf0c79871db262`
- **Requisitos:** Android 8.0 o superior (teléfono o tablet)
- **Paquete:** `com.sebas.reproductor` · versionCode 3

Para verificar la descarga en tu computadora:

```bash
sha256sum OctaPlayer-v1.2.0.apk
```

El resultado debe coincidir con el SHA-256 de arriba.

## Novedades de la v1.2

- 💿 **Pantalla «Ahora suena»**: al tocar una canción se abre una pantalla aparte, solo con la pista en reproducción, estilo Spotify.
- 🎛️ **Vinilo que gira** mientras suena y se detiene al pausar, con la carátula del álbum en el centro del disco; si la pista no tiene carátula, se muestra el octagrama de OctaPlayer.
- ⌄ **Botón de regreso** en la esquina superior para volver a la lista sin detener la música; el botón atrás del sistema hace lo mismo.
- ⏭️ **Cola «Siguen»** en la misma pantalla: las próximas pistas de la lista actual, tocables para saltar a ellas.
- 🎬 En video, la misma pantalla con la imagen en grande, controles, cola y botón de regreso; al regresar el audio sigue sonando.
- ▶️ Controles completos en pantalla: play/pausa grande, siguiente/anterior, progreso con seek, aleatorio y repetir. El mini-reproductor inferior se mantiene y tocarlo también abre «Ahora suena».

Se mantiene todo lo de la v1.1: apartados Mi música y Video que leen tu biblioteca automáticamente vía MediaStore sin elegir carpetas, buscador en vivo, carátulas y metadatos, tema oscuro y mensajes de error en español en lugar de cierres.

## Instalación

1. Descarga la APK desde este release.
2. Ábrela y permite **«Instalar aplicaciones desconocidas»** para tu navegador o explorador de archivos cuando Android lo pida.
3. Instala, abre OctaPlayer y acepta el permiso de música y videos.

Si ya tenías la v1.1, esta versión se instala encima sin desinstalar (misma firma).

## Privacidad

Sin internet, sin anuncios, sin cuentas, sin recopilación de datos. Solo lee tus archivos locales para reproducirlos.

## Limitaciones conocidas

- Firmada con clave de depuración (distribución directa, fuera de Play Store).
- Sin notificación de reproducción ni controles en pantalla de bloqueo todavía.
- Algunos MKV/AVI con códecs no soportados por el equipo se listan pero no se reproducen; la app avisa.

¿Algo falló? Abre un *issue* con tu modelo de teléfono y versión de Android.
