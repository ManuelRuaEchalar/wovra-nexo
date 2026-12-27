# Frontend de Dendra

Un solo proyecto Vite + React con dos rutas, cada una cargada por separado:

- `/`: landing (`src/paginas/landing/`). Hero con fondo animado, navbar y la explicación con celulares 3D (Three.js), en español e inglés.
- `/panel`: panel web del dueño (`src/paginas/panel/`): ver dónde está el celular, reportarlo, hacerlo sonar o terminar la alerta.

## Landing

- **Fondo del hero:** se cambia en una línea, `FONDO` en `src/paginas/landing/config.ts` (`'dendritas-luz'` o `'sinapsis-cerca'`). Para comparar sin tocar código: `/?fondo=sinapsis-cerca`.
- **Textos:** `src/paginas/landing/textos.ts`, español e inglés con la misma forma. El idioma se elige con el botón de la barra o con `?lang=en`.
- **Celulares 3D:** `src/paginas/landing/senal/escena3d.ts` (poses por paso, señal de partículas). Las capturas reales van en `src/paginas/landing/senal/capturas/` (ver su `LEEME.md`).

## Estructura

```
src/
  main.tsx        elige la página según la ruta y la carga por separado
  index.css       sistema Halo + Nocturno
  compartido/     navbar, pie, logo, idioma (ES/EN), textos y datos del sitio
  paginas/
    landing/      hero, fondos animados, escena 3D
    panel/        panel web del dueño (descifrado en el navegador, relevo, mapa)
```

## Desarrollo

```bash
npm install
npm run dev      # con el backend en :8787 → http://localhost:5173, con /api apuntando a localhost:8787
npm run build    # genera dist/, que sirve el backend
```
