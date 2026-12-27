import { useEffect, useRef, useState } from 'react'
import { sitio } from '../../compartido/datosSitio'
import { fondoElegido, fondos } from './config'
import type { Fondo } from './fondos/comun'
import Senal from './senal/Senal'
import { useIdioma } from '../../compartido/idioma'
import { BotonApk } from '../../compartido/BotonApk'
import { Navbar } from '../../compartido/Navbar'
import type { TextosSitio } from '../../compartido/textos'
import { Pie } from '../../compartido/Pie'
import { textosSitio } from '../../compartido/textos'
import { textos, type Textos } from './textos'
import './landing.css'

export default function Landing() {
  const [idioma, cambiarIdioma] = useIdioma()
  const t = textos[idioma]
  const ts = textosSitio[idioma]

  useEffect(() => {
    document.title = t.meta.titulo
    document.querySelector('meta[name="description"]')?.setAttribute('content', t.meta.descripcion)
  }, [t])

  useEffect(() => {
    document.body.classList.add('cuerpo-landing')
    return () => document.body.classList.remove('cuerpo-landing')
  }, [])

  return (
    <div className="landing">
      <Navbar t={ts.nav} cambiarIdioma={cambiarIdioma} pagina="landing" />
      <main id="contenido">
        <Hero t={t} descarga={ts.nav.descarga} />
        <Senal t={t} />
        <Red t={t} />
        <Privacidad t={t} />
        <Equipo t={t} />
        <Unete t={t} descarga={ts.nav.descarga} />
      </main>
      <Pie t={ts} enLanding />
    </div>
  )
}

// --- Hero --------------------------------------------------------------------------

function Hero({ t, descarga }: { t: Textos; descarga: TextosSitio['nav']['descarga'] }) {
  const contenedor = useRef<HTMLDivElement>(null)
  const seccion = useRef<HTMLElement>(null)
  const fondo = useRef<Fondo | null>(null)
  const [pausado, setPausado] = useState(false)
  const [visible, setVisible] = useState(true)
  const detenido = pausado || !visible

  useEffect(() => {
    let vivo = true
    fondos[fondoElegido()]().then(({ montar }) => {
      if (!vivo) return
      fondo.current = montar(contenedor.current!)
    })
    // Fuera de pantalla todo se detiene: no gasta batería mientras se lee el resto.
    const io = new IntersectionObserver(([e]) => setVisible(e.isIntersecting))
    io.observe(seccion.current!)
    return () => {
      vivo = false
      io.disconnect()
      fondo.current?.destruir()
      fondo.current = null
    }
  }, [])

  // Las dendritas solo se animan mientras se ven.
  useEffect(() => {
    const f = fondo.current
    if (!f) return
    if (!detenido) f.seguir()
    else f.pausar()
  })

  return (
    <section className="hero" id="arriba" ref={seccion}>
      <div className="hero-fondo" ref={contenedor} aria-hidden="true" />
      <div className="hero-texto">
        <div className="hero-principal">
          <h1>{t.hero.titulo}</h1>
          <p className="hero-frase">{t.hero.frase}</p>
          <p className="hero-bajada">
            {t.hero.bajada}
          </p>
          <div className="acciones">
            <a className="btn btn-luz" href="#senal">
              {t.hero.principal}
            </a>
            <BotonApk className="btn btn-linea" t={descarga}>
              {t.hero.secundaria}
            </BotonApk>
          </div>
        </div>
      </div>
      <button className="hero-pausa" onClick={() => setPausado(!pausado)} aria-pressed={pausado}>
        {pausado ? t.hero.seguir : t.hero.pausar}
      </button>
    </section>
  )
}

// --- Secciones ---------------------------------------------------------------------

function Cabeza({ eyebrow, titulo, bajada, id }: { eyebrow: string; titulo: string; bajada?: string; id: string }) {
  return (
    <div className="cabeza">
      <p className="eyebrow">{eyebrow}</p>
      <h2 id={id}>{titulo}</h2>
      {bajada && <p className="bajada">{bajada}</p>}
    </div>
  )
}

function Red({ t }: { t: Textos }) {
  return (
    <section className="seccion red" id="red" aria-labelledby="red-titulo">
      <div className="wrap">
        <Cabeza id="red-titulo" eyebrow={t.red.eyebrow} titulo={t.red.titulo} bajada={t.red.bajada} />
        <ol className="trayecto">
          {t.red.puntos.map((p, i) => (
            <li key={i}>
              <span className="nodo" aria-hidden="true" />
              <h3>{p.titulo}</h3>
              <p>{p.texto}</p>
            </li>
          ))}
        </ol>
      </div>
    </section>
  )
}

function Privacidad({ t }: { t: Textos }) {
  return (
    <section className="seccion privacidad" id="privacidad" aria-labelledby="privacidad-titulo">
      <div className="wrap">
        <Cabeza id="privacidad-titulo" eyebrow={t.privacidad.eyebrow} titulo={t.privacidad.titulo} />
        <div className="principios">
          {t.privacidad.puntos.map((p, i) => (
            <article key={i}>
              <h3>{p.titulo}</h3>
              <p>{p.texto}</p>
            </article>
          ))}
        </div>
      </div>
    </section>
  )
}

function Equipo({ t }: { t: Textos }) {
  return (
    <section className="seccion equipo" id="equipo" aria-labelledby="equipo-titulo">
      <div className="wrap">
        <div>
          <Cabeza id="equipo-titulo" eyebrow={t.equipo.eyebrow} titulo={t.equipo.titulo} bajada={t.equipo.bajada} />
          <ul className="personas">
            {sitio.equipo.map((p) => (
              <li key={p.nombre}>
                <span className="inicial" aria-hidden="true">
                  {p.nombre[0]}
                </span>
                {p.nombre}
                {p.rol && <small>{p.rol}</small>}
              </li>
            ))}
          </ul>
        </div>
      </div>
    </section>
  )
}

function Unete({ t, descarga }: { t: Textos; descarga: TextosSitio['nav']['descarga'] }) {
  return (
    <section className="seccion unete" id="unete" aria-labelledby="unete-titulo">
      <div className="wrap unete-caja">
        <Cabeza id="unete-titulo" eyebrow={t.unete.eyebrow} titulo={t.unete.titulo} bajada={t.unete.bajada} />
        <BotonApk className="btn btn-luz" t={descarga}>
          {t.unete.accion}
        </BotonApk>
        <div className="instalar" id="instalar">
          <h3>{t.unete.instalar.titulo}</h3>
          <p className="instalar-aviso">{t.unete.instalar.aviso}</p>
          <p className="instalar-pasos-titulo">{t.unete.instalar.pasosTitulo}</p>
          <ol>
            {t.unete.instalar.pasos.map((paso) => (
              <li key={paso}>{paso}</li>
            ))}
          </ol>
        </div>
        {sitio.contacto && (
          <p className="unete-correo">
            {t.unete.correo} <a href={`mailto:${sitio.contacto}`}>{sitio.contacto}</a>
          </p>
        )}
      </div>
    </section>
  )
}

