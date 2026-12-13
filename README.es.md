# Silentia by DSK

**Calma tu acúfeno con sonido generado en tu dispositivo, 100 % sin conexión.**

[English](README.md)

> Silentia es una app de relajación y enmascaramiento sonoro. **No es un dispositivo médico**, no diagnostica, no trata ni cura el acúfeno y no sustituye a un otorrino ni a un audiólogo. La app no promete curación en ningún sitio.

## Funciones
- **Sonido procedural, sin samples:** ruido de color (blanco, rosa, marrón, azul, gris, verde), naturaleza sintetizada (lluvia, tormenta, olas, viento, arroyo, fuego, grillos), drones/pads y tonos zen, sin cortes por construcción.
- **Herramientas para el acúfeno:** buscador de tono (100 Hz a 16 kHz con ajuste fino, más un **modo niños** en forma de juego), capas de muesca terapéutica en la frecuencia de tu perfil, secuencias de reajuste coordinado, batidos binaurales (delta/theta/alfa/beta, con auriculares) y tonos isocrónicos/modulados.
- **Mezclador:** hasta 8 capas simultáneas con volumen, pan y filtros de paso bajo/alto por capa, EQ de 5 bandas y capas plegables (una a una o todas, con memoria entre sesiones). Los presets viven en su propia ventana con búsqueda, preescucha y gestión: 16 de fábrica, los tuyos y favoritos.
- **Temporizador de sueño** con fundido suave y rampa «hasta que me duerma», reproducción en segundo plano con controles en la pantalla de bloqueo, recordatorio diario y modo sueño tenue.
- **Exportar:** renderiza la mezcla sin conexión a WAV o M4A/AAC (de 1 minuto a 8 horas) con fundidos o bucle perfecto, con progreso y cancelación. (No se ofrecen MP3/OGG: no hay un codificador sin conexión fiable; el WAV es el máster sin pérdida.)
- **Guía de respiración** (5–5, 4-4-4-4, 4·7·8) con un círculo animado que sigue el ritmo de cada fase, sincronizable con el volumen de la mezcla.
- **Diario:** volumen percibido, molestia y sueño diarios (0 a 10) con gráficas semanal/mensual y exportación a CSV. Todo se guarda en local.
- **Seguridad:** calibración guiada de volumen, limitador suave con techo, fundido de entrada obligatorio al empezar y aviso de escucha prolongada a volumen alto.
- Español/inglés, temas claro/oscuro/OLED, color de acento a elegir, interfaz vertical y copias `.silentia`.

## Capturas
<p align="center">
<img src=".github/images/es/01.jpg" width="180" />
<img src=".github/images/es/02.jpg" width="180" />
<img src=".github/images/es/03.jpg" width="180" />
<img src=".github/images/es/04.jpg" width="180" />
</p>

## Privacidad
Todo se sintetiza y se guarda **en el dispositivo**. La app **no tiene permiso de internet**: sin descargas, anuncios, analítica, cuentas ni rastreo. Nada sale del móvil salvo que tú exportes una mezcla, un CSV o una copia.

## Compilar
Abre la carpeta en Android Studio y pulsa ▶, o ejecuta `./gradlew assembleDebug`. `local.properties` lo genera el IDE (`sdk.dir`).

## Release
GitHub → Actions → **Build release APK** → Run workflow. Sube `versionName` en `version.properties` y pasa ese mismo número en el input `version_name` del workflow (si lo dejas vacío, suma un parche a la última release publicada). Compila un APK y un AAB firmados (secretos `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) y los publica como `Silentia.apk` / `Silentia.aab`.

## Arquitectura
Kotlin + Jetpack Compose (Material 3), MVVM, un solo módulo `app`. `ui` pantallas · `audio` síntesis procedural, mezclador, servicio de reproducción, recordatorios y renderizado sin conexión · `data` almacenamiento local JSON, diario y copias `.silentia` · `settings` preferencias.

## Licencia
Apache 2.0 — ver [LICENSE](LICENSE) y [NOTICE](NOTICE). Hecho con ❤️ por [DSK](https://www.dskmusic.com/dsk_dev_redirect.php) · dskmusicapps@gmail.com
