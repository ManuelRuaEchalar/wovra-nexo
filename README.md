# Dendra

Encuentra tu celular robado o perdido, con o sin internet. Tu círculo lo sigue por
internet, SMS o Bluetooth, y cualquier teléfono con la app que pase cerca reenvía su
señal cifrada. De cerca, la app guía a quien lo busca con una brújula de señal y lo
hace sonar aunque esté en silencio.

## Estructura

```
app-movil/   App Android (Kotlin + Jetpack Compose). Paquete com.dendra.app
backend/     API en Node 22 + TypeScript: cuentas cifradas del panel web
frontend/    Sitio en Vite + React: landing (/) y panel web (/panel)
Dockerfile   Imagen de producción: compila el frontend y lo sirve junto con el backend
```

Cada carpeta tiene su README con el detalle.

## Desarrollo local

```bash
# Backend (http://localhost:8787)
cd backend && npm install && npm run dev

# Frontend (http://localhost:5173, /api va al backend)
cd frontend && npm install && npm run dev

# App Android (JDK 17 y SDK de Android)
cd app-movil && ./gradlew installDebug
```

La app usa por defecto el servidor desplegado (`https://dendra-bo.up.railway.app`) solo
para la cuenta del panel web; se cambia en *Ajustes → Conexión*.

## Despliegue (Railway)

El `Dockerfile` arma un solo servicio con el frontend y la API. Railway lo detecta solo.

1. **New Project → Deploy from GitHub repo** → este repositorio, rama `main`. El Root Directory queda en la raíz.
2. **Volumen**: clic derecho en el servicio → **Attach Volume**, ruta de montaje `/datos`. Ahí se guardan las cuentas cifradas del panel.
3. **Settings → Networking → Generate Domain** y comprobar `https://<dominio>/api/salud`. No hacen falta variables de entorno.

## Equipo

| Integrante | Rol |
|---|---|
| Juan Manuel Rua Echalar ([ManuelRuaEchalar](https://github.com/ManuelRuaEchalar)) | App Android |
| Freddy Valencia Medina | Backend y frontend |
| Andre Claros | Backend |

Sucre, Bolivia.
