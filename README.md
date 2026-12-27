# Dendra

App Android que encuentra tu celular robado o perdido, con o sin internet. Tu círculo
lo sigue por internet, SMS o Bluetooth, y cualquier teléfono con la app que pase cerca
reenvía su señal cifrada. De cerca, la app guía a quien lo busca y lo hace sonar aunque
esté en silencio.

No usa servidor propio ni cuentas: los celulares se vinculan entre ellos con un código QR.

El código está en `app-movil/` (Kotlin + Jetpack Compose, paquete `com.dendra.app`); su
README explica cómo funciona, cómo instalarla y cómo probarla.

```bash
# JDK 17 y SDK de Android
cd app-movil && ./gradlew installDebug
```

## Equipo

| Integrante | Rol |
|---|---|
| Juan Manuel Rua Echalar ([ManuelRuaEchalar](https://github.com/ManuelRuaEchalar)) | App Android |
| Freddy Valencia Medina | Backend y frontend |
| Andre Claros | Backend |

Sucre, Bolivia.
