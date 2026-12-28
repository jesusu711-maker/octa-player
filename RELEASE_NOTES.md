# OctaPlayer v1.1.0

**Tu música y tus videos, sin anuncios y sin internet.**

Primera versión pública de OctaPlayer, el reproductor local para Android que lee los archivos que ya tienes en tu teléfono o tablet.

## ⬇️ Descarga

**[OctaPlayer-v1.1.0.apk](https://github.com/jesusu711-maker/octa-player/releases/download/v1.1.0/OctaPlayer-v1.1.0.apk)** (174 KB)

- **SHA-256:** `c2cadc6958c2b8c09f440b5453aaf6abbb8cbaa11fa42efb77ce754806797e55`
- **Requisitos:** Android 8.0 o superior (teléfono o tablet)
- **Paquete:** `com.sebas.reproductor` · versionCode 2

Para verificar la descarga en tu computadora:

```bash
sha256sum OctaPlayer-v1.1.0.apk
```

El resultado debe coincidir con el SHA-256 de arriba.

## Novedades de la v1.1

- 🎵🎬 **Apartados Mi música y Video**: la app lee automáticamente toda tu biblioteca vía MediaStore. Ya no hay que elegir ninguna carpeta: aceptas el permiso y tus archivos aparecen en pantalla.
- 🔍 Buscador en vivo, conteo de pistas por apartado y botón para recargar la biblioteca.
- 🖼️ Carátulas/miniaturas, título, artista, álbum y duración desde los metadatos.
- ▶️ Reproductor completo: play/pausa, siguiente/anterior, seek, aleatorio, repetir (no/todas/una) y avance automático; video con imagen en pantalla.
- 🛡️ Corrección importante: la v1.0 podía cerrarse al seleccionar carpeta; ese flujo se eliminó y los errores (permiso denegado, lista vacía, archivo borrado, códec no soportado) ahora muestran mensajes en español en lugar de cerrar la app.
- 🔐 Permisos granulares de Android 13+ (música y videos por separado), con detección de acceso limitado en Android 14+.

## Instalación

1. Descarga la APK desde este release.
2. Ábrela y permite **«Instalar aplicaciones desconocidas»** para tu navegador o explorador de archivos cuando Android lo pida.
3. Instala, abre OctaPlayer y acepta el permiso de música y videos.

Si ya tenías la v1.0, esta versión se instala encima sin desinstalar (misma firma).

## Privacidad

Sin internet, sin anuncios, sin cuentas, sin recopilación de datos. Solo lee tus archivos locales para reproducirlos.

## Limitaciones conocidas

- Firmada con clave de depuración (distribución directa, fuera de Play Store).
- Sin notificación de reproducción ni controles en pantalla de bloqueo todavía.
- Algunos MKV/AVI con códecs no soportados por el equipo se listan pero no se reproducen; la app avisa.

¿Algo falló? Abre un *issue* con tu modelo de teléfono y versión de Android.
