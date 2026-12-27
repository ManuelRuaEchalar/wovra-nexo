# Backend de Dendra

API en Node 22 + TypeScript (Node ejecuta los `.ts` directamente, sin compilar). Guarda las **cuentas del panel web**, cifradas, y en producción también sirve el frontend compilado. La ubicación de los celulares no pasa por aquí: viaja cifrada por el servidor de relevo (ntfy).

## Estructura

```
src/
  index.ts            arranque: middlewares, rutas, frontend compilado y errores
  config.ts           variables de entorno (ver .env.example)
  compartido/         almacen.ts (persistencia en JSON), errores.ts
  rescate/            servicio.ts + rutas.ts   → /api/rescate (panel web)
```

Cada módulo separa la lógica (`servicio.ts`) de la capa HTTP (`rutas.ts`). Para agregar un módulo, crear su carpeta con esos dos archivos y montarlo en `index.ts`.

## Poner en marcha

```bash
cd backend
npm install
npm start                 # http://localhost:8787/api/salud
```

Los datos quedan en `backend/datos/`, que no se sube al repo. El despliegue en Railway se explica en el README de la raíz.

## Panel web (`/panel`)

Para quien no tiene círculo o no puede comunicarse con él: el dueño entra
desde cualquier navegador, ve la ubicación y la ruta en un mapa, y puede
reportar el celular (robado o perdido), hacerlo sonar o terminar la alerta.

- En la app, *Ajustes → Panel web*, el dueño elige correo y contraseña. El
  teléfono deriva 64 bytes con PBKDF2-SHA256 (210 000 iteraciones): 32 cifran
  con AES-GCM su identidad (id y secreto del equipo, relevo), y los otros 32
  son el *verificador*. Sube solo el bloque cifrado, la sal y el verificador.
- El servidor guarda el hash del verificador y el bloque, que no puede abrir.
  Solo el mismo celular (con su token) puede cambiar o borrar la cuenta.
- El navegador repite la derivación, entra con el verificador, descifra el
  bloque y desde ahí habla directamente con el relevo cifrado, como un
  miembro más del círculo. Las órdenes van firmadas con el id del propio
  equipo; la app solo acepta de ese origen reportar, sonar y terminar la alerta.

| Método | Ruta | Uso |
| --- | --- | --- |
| GET | `/api/rescate/sal?correo=` | Sal e iteraciones (para un correo sin cuenta devuelve una sal falsa estable) |
| POST | `/api/rescate` | Crear o actualizar la cuenta (`correo, idEquipo, sal, iteraciones, verificador, tokenEquipo, bloque`) |
| POST | `/api/rescate/entrar` | `correo, verificador` → `bloque` (máximo 8 fallos cada 15 min) |
| POST | `/api/rescate/borrar` | `tokenEquipo` |
