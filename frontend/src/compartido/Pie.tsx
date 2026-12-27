import { Logo } from './Logo'
import { sitio } from './datosSitio'
import type { TextosSitio } from './textos'
import './sitio.css'

const SECCIONES = ['senal', 'red', 'privacidad', 'equipo'] as const

/** Pie de todo el sitio: el mismo en la landing y el panel. */
export function Pie({
  t,
  enLanding = false,
}: {
  t: TextosSitio
  enLanding?: boolean
}) {
  const base = enLanding ? '' : '/'
  return (
    <footer className="sitio-pie">
      <div className="sitio-pie-grid">
        <div className="sitio-pie-marca">
          <a className="nav-marca" href={enLanding ? '#arriba' : '/'}>
            <Logo /> Dendra
          </a>
          <p>{t.pie.lema}</p>
        </div>
        <div>
          <h4>{t.pie.sitio}</h4>
          <ul>
            {SECCIONES.map((id) => (
              <li key={id}>
                <a href={`${base}#${id}`}>{t.nav[id]}</a>
              </li>
            ))}
          </ul>
        </div>
        <div>
          <h4>{t.pie.ayuda}</h4>
          <ul>
            <li>
              <a href="/panel">{t.pie.panel}</a>
              <span>{t.pie.panelNota}</span>
            </li>
          </ul>
          <h4 className="sitio-pie-sub">{t.pie.quienes}</h4>
          <p>{t.pie.equipo}</p>
          {sitio.contacto && (
            <p>
              {t.pie.escribenos}: <a href={`mailto:${sitio.contacto}`}>{sitio.contacto}</a>
            </p>
          )}
        </div>
      </div>
      <div className="sitio-pie-final">
        <span>{t.pie.derechos}</span>
      </div>
    </footer>
  )
}
