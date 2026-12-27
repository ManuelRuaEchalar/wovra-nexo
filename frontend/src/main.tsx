import { StrictMode, lazy, Suspense } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'

/*
 * Un solo sitio, dos rutas. Cada una carga solo lo suyo:
 *   /         landing (Three.js y el fondo animado)
 *   /panel    panel web del dueño (mapa, descifrado en el navegador)
 */
const raiz = createRoot(document.getElementById('root')!)

if (location.pathname.startsWith('/panel')) {
  import('./paginas/panel/Panel').then(({ default: Panel }) =>
    raiz.render(
      <StrictMode>
        <Panel />
      </StrictMode>,
    ),
  )
} else {
  const Landing = lazy(() => import('./paginas/landing/Landing'))
  raiz.render(
    <StrictMode>
      <Suspense fallback={<div className="landing-cargando" />}>
        <Landing />
      </Suspense>
    </StrictMode>,
  )
}
