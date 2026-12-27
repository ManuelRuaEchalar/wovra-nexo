import { resolve } from "node:path";

/** Configuración por variables de entorno. Ver `.env.example`. */
const env = process.env;

export const config = {
  puerto: Number(env.PORT ?? 8787),
  /** Carpeta persistente con las cuentas cifradas del panel. */
  directorioDatos: resolve(env.DIRECTORIO_DATOS ?? "datos"),
  /** Carpeta con el frontend ya compilado (frontend/dist): landing y panel. */
  directorioWeb: resolve(env.DIRECTORIO_WEB ?? "../frontend/dist"),
};
