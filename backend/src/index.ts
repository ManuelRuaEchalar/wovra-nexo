import { existsSync } from "node:fs";
import { join } from "node:path";
import express, { type NextFunction, type Request, type Response } from "express";
import { ErrorNegocio } from "./compartido/errores.ts";
import { config } from "./config.ts";
import { rutasRescate } from "./rescate/rutas.ts";

/**
 * Servidor de Dendra: la API del panel web y el frontend compilado
 * (landing y panel) en un solo proceso.
 */
const app = express();
app.disable("x-powered-by");
app.use(express.json({ limit: "16kb" }));

// La app Android no necesita CORS; esto es para el frontend en desarrollo (Vite).
app.use("/api", (req, res, next) => {
  res.setHeader("access-control-allow-origin", "*");
  res.setHeader("access-control-allow-headers", "content-type, authorization");
  res.setHeader("access-control-allow-methods", "GET, POST, OPTIONS");
  if (req.method === "OPTIONS") return void res.sendStatus(204);
  next();
});

app.get("/api/salud", (_req, res) => {
  res.json({ ok: true });
});

app.use("/api/rescate", rutasRescate);

app.use("/api", (_req, res) => void res.status(404).json({ error: "Ruta no encontrada" }));

// Frontend compilado.
if (existsSync(config.directorioWeb)) {
  app.use(express.static(config.directorioWeb, { index: false }));
  app.get(["/", "/panel"], (_req, res) => res.sendFile(join(config.directorioWeb, "index.html")));
} else {
  console.warn(`[web] No está compilado el frontend (${config.directorioWeb}): solo se sirve la API.`);
}

app.use((err: unknown, _req: Request, res: Response, _next: NextFunction) => {
  if (err instanceof ErrorNegocio) return void res.status(err.estado).json({ error: err.message });
  if (err instanceof SyntaxError) return void res.status(400).json({ error: "JSON inválido" });
  console.error(err);
  res.status(500).json({ error: "Error interno" });
});

app.listen(config.puerto, () => {
  console.log(`[servidor] escuchando en el puerto ${config.puerto}`);
});
