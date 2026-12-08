# SoneviewIR

Aplicación Android nativa (Kotlin, sin dependencias externas) para controlar un televisor
**Soneview LCD-4000** mediante el emisor infrarrojo de un teléfono Xiaomi usando
`ConsumerIrManager`.

- **Android SDK 34**, `minSdk 24`, UI tradicional con botones grandes.
- **Escáner NEC** de 156 combinaciones (13 Custom Codes × 12 comandos de Power).
- **Control remoto** con POWER, MUTE, volumen, canales, INPUT, MENU, EXIT, OK y D-pad.
- **APK firmado** con una keystore estable incluida en el repositorio.

## Soneview Power (app mínima)

El repositorio incluye una segunda app independiente, pensada para el uso diario una vez
conocido el código del televisor:

- **Un único botón gigante** en el centro de la pantalla para encender y apagar el TV.
- Código fijado al que funcionó: **Custom Code `0x04FB`**, comando Power **`0x08`**.
- Mismo protocolo NEC a 38 kHz y mismo tipo de firma que SoneviewIR.
- APK lista para instalar:
  [**SoneviewPower-1.0-release.apk**](https://github.com/scrinr/SoneviewIR/releases/download/power-v1.0/SoneviewPower-1.0-release.apk)

Paquete: `com.soneview.power`. Se puede instalar junto a SoneviewIR sin conflictos.

## Instalación del APK

1. Descarga el artifact **SoneviewIR-APKs** desde la pestaña **Actions** de GitHub.
2. Descomprime el ZIP y elige `SoneviewIR-1.0-release.apk` (recomendado).
3. En el teléfono, permite instalar aplicaciones de fuentes desconocidas para el
   navegador o el gestor de archivos y abre el APK.

Tanto el APK de release como el de debug están firmados con la misma keystore
(`keystore/soneviewir-release.jks`), así que las actualizaciones se instalan encima sin
tener que desinstalar. Si antes instalaste una compilación firmada con otra clave
(por ejemplo, la debug key por defecto de Android Studio), desinstala esa versión una vez.
Android puede mostrar un aviso de Play Protect por tratarse de una app fuera de Play
Store; elige «Instalar de todos modos».

## Cómo usar la app

1. Apunta el teléfono al receptor IR del televisor y pulsa **Iniciar Escaneo Automático**.
2. Cada 1,2 s se envía una combinación y se muestra en pantalla, por ejemplo:
   `Custom: 0x00FF` / `Cmd: 0x08`.
3. Cuando el televisor reaccione, pulsa **Detener / Guardar Código**. Se guarda el
   Custom Code activo en `SharedPreferences` y el comando de Power que estaba en uso
   queda asignado al botón POWER.
4. Si el televisor reaccionó justo antes y el escáner ya avanzó, usa **Anterior** para
   volver a probar el código anterior.
5. Usa la tarjeta **Control Remoto**. Un toque envía el comando NEC correspondiente.
6. Si algún botón no hace lo esperado o está invertido, **mantenlo pulsado** y edita su
   byte de comando en hexadecimal (00–FF). El ajuste queda guardado por botón.

### Si el teléfono no tiene IR

La app comprueba `ConsumerIrManager.hasIrEmitter()` al arrancar. Si el dispositivo no
tiene emisor, muestra un aviso rojo en pantalla y desactiva los botones. El manifiesto
declara `android.hardware.consumerir` como **no requerido** para poder instalar la app
igualmente.

## Compilación

Requisitos: JDK 17 y Android SDK 34.

```bash
./gradlew assembleDebug assembleRelease
```

APKs generados:

```
app/build/outputs/apk/debug/app-debug.apk
app/build/outputs/apk/release/app-release.apk
power/build/outputs/apk/debug/power-debug.apk
power/build/outputs/apk/release/power-release.apk
```

También puedes crear `local.properties` con:

```properties
sdk.dir=/ruta/a/Android/Sdk
```

### GitHub Actions

`.github/workflows/build-apk.yml` compila en cada `push` (y manualmente con
`workflow_dispatch`). Usa Java 17, verifica la firma de ambos APK de release con
`apksigner` y publica dos artifacts: **SoneviewIR-APKs** y **SoneviewPower-APK**.

## Firma

La configuración de firma está en `app/build.gradle.kts` y `power/build.gradle.kts`, y
ambas leen `keystore.properties`:

- Keystore: `keystore/soneviewir-release.jks`
- Alias: `soneviewir`
- Contraseñas: definidas en `keystore.properties` (están en el repositorio a propósito,
  para que CI firme sin secretos adicionales).

Esta clave es una clave personal de desarrollo incluida para que CI firme sin
configuración extra. Si el repositorio es público, cualquiera puede obtenerla: para
distribuir la app ampliamente, genera una keystore nueva y guárdala en GitHub Secrets
(o mantén el repositorio privado).

## Estructura

```
app/src/main/java/com/soneview/ir/
├── MainActivity.kt       Pantalla única: escáner + control + ajustes
├── CommandCatalog.kt     Custom Codes, comandos y mapa de botones
└── NecProtocol.kt        Generador de tramas NEC (38 kHz)

power/src/main/java/com/soneview/power/
├── MainActivity.kt       Un botón central: POWER
└── NecProtocol.kt        Trama NEC fija 0x04FB / 0x08

app/src/main/res/ y power/src/main/res/
├── layout/activity_main.xml
├── drawable/             Tarjetas, paneles, botón e iconos
└── values/               Strings, colores y tema
```

## Notas técnicas

- Protocolo NEC: 38 000 Hz, cabecera 9000/4500 µs, bit 0 = 560/560 µs,
  bit 1 = 560/1690 µs, stop 560 µs. Frame de 32 bits LSB-first:
  dirección, `~dirección`, comando, `~comando`.
- Los Custom Codes incluidos son pares dirección/complemento (`0x00FF`, `0x20DF`, …).
- Los comandos por defecto del control son una selección de los comandos NEC más
  habituales; no existe un mapa universal para todos los LCD OEM, por eso cada botón
  se puede reasignar manteniéndolo pulsado.
- El comportamiento real del IR solo se puede validar en un teléfono con emisor
  infrarrojo apuntando al televisor.
