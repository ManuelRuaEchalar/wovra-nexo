/**
 * Textos del landing en español e inglés. Las dos versiones tienen la misma forma:
 * el tipo `Textos` sale del español y el inglés debe cumplirlo.
 *
 * La frase del hero es provisional.
 */

const es = {
  meta: {
    titulo: 'Dendra · Una red de celulares que se cuidan entre sí',
    descripcion:
      'Encuentra tu celular robado o perdido: los celulares de la red lo detectan por internet, wifi, SMS o Bluetooth y te avisan dónde está.',
  },
  hero: {
    titulo: 'Dendra',
    frase: 'Lo que pierdes, la red lo encuentra.',
    bajada: 'Cada celular con Dendra cuida a los demás. Por internet, wifi, SMS o Bluetooth, el tuyo siempre encuentra cómo avisarte dónde está.',
    principal: 'Mira cómo lo encuentra',
    secundaria: 'Únete',
    pausar: 'Pausar el fondo',
    seguir: 'Reanudar el fondo',
  },
  senal: {
    titulo: 'Así viaja la señal',
    pasos: [
      {
        titulo: 'Por datos móviles, wifi, SMS o Bluetooth, tu celular siempre encuentra la forma de decirte dónde está.',
        texto: '',
      },
      {
        titulo: 'Prepáralo en un minuto',
        texto: 'Instala Dendra, activa el Escudo y suma a tu círculo: las personas de confianza que podrán ayudarte a buscarlo.',
      },
      {
        titulo: 'Si lo pierdes o te lo roban',
        texto: 'Avísalo desde el celular de alguien de tu círculo o desde la página web. Solo eliges qué pasó.',
      },
      {
        titulo: 'Pide ayuda o finge apagarse',
        texto: 'Si lo perdiste, muestra en la pantalla bloqueada cómo devolverlo. Si te lo robaron, finge apagarse y sigue enviando su ubicación.',
      },
      {
        titulo: 'Síguelo en el mapa',
        texto: 'Tu círculo ve su ubicación en vivo, cifrada. Aunque no tenga internet, cualquier celular con Dendra que pase cerca la capta por Bluetooth y la reenvía.',
      },
      {
        titulo: 'Ya estás cerca: la brújula te guía',
        texto: 'Gira una vuelta con tu celular: Dendra mide la señal y te indica la dirección y los metros que faltan.',
      },
      {
        titulo: 'Hazlo sonar',
        texto: 'Aunque esté en silencio, suena a todo volumen, parpadea la linterna y la pantalla se enciende en blanco. Lo encuentras dentro de un bolso, bajo un cojín o en la oscuridad.',
      },
    ],
    roles: { tuyo: 'Tu celular', nodo: 'Un celular cercano', circulo: 'Tu círculo' },
    anterior: 'Escena anterior',
    siguiente: 'Escena siguiente',
    pendiente: 'Captura pendiente',
    sin3d: 'Tu navegador no puede mostrar la escena 3D. Los pasos se leen igual.',
  },
  red: {
    eyebrow: 'La red',
    titulo: 'Cada celular protege y es protegido.',
    bajada:
      'Dendra no depende de antenas propias. La red son los celulares de las personas que la usan: cuantos más son, más lejos llega la señal.',
    puntos: [
      {
        titulo: 'Escucha por Bluetooth',
        texto: 'Un celular perdido emite una señal breve. Los celulares con Dendra que pasan cerca la captan sin que nadie haga nada.',
      },
      {
        titulo: 'Reenvía por internet',
        texto: 'El aviso viaja cifrado. Si no hay conexión en ese momento, se guarda y se envía después: siempre gana la ubicación más reciente.',
      },
      {
        titulo: 'Llega a tu círculo',
        texto: 'Las personas que elegiste ven el punto en el mapa, con la hora en que fue visto, y van por él. De cerca, la señal les indica hacia dónde caminar.',
      },
    ],
  },
  privacidad: {
    eyebrow: 'Privacidad',
    titulo: 'Tu recorrido es de tu círculo.',
    puntos: [
      {
        titulo: 'Cifrado de punta a punta',
        texto: 'La ubicación de tu celular solo la leen las personas de tu círculo. Los celulares que reenvían el aviso no pueden abrirlo.',
      },
      {
        titulo: 'Ayudar es anónimo',
        texto: 'El aviso reenviado no lleva ningún dato del celular que ayudó. Ayudar no revela quién eres.',
      },
      {
        titulo: 'El panel no ve tu clave',
        texto: 'Si entras desde la web, tu contraseña no sale del navegador. Nuestro servidor guarda tu cuenta cifrada y no puede leerla.',
      },
    ],
  },
  equipo: {
    eyebrow: 'Equipo',
    titulo: 'Hecho en Sucre.',
    bajada: 'Somos un equipo boliviano dedicado a que los celulares robados y perdidos vuelvan con su dueño.',
  },
  unete: {
    eyebrow: 'Únete',
    titulo: 'La red crece con cada celular.',
    bajada: 'Descarga la app para Android e instálala en tu celular. Si quieres sumar a tu organización a las primeras pruebas en Sucre, escríbenos.',
    accion: 'Descargar la app (APK)',
    correo: 'Organizaciones:',
    instalar: {
      titulo: 'Si Android bloquea la instalación',
      aviso: 'Play Protect puede mostrar «Se bloqueó la app para proteger tu dispositivo». Pasa porque Dendra todavía no está en Play Store y usa dos permisos que Google bloquea en apps descargadas de internet: recibir SMS, para avisarte aunque no haya internet, y accesibilidad, para simular que el celular se apaga si te lo roban.',
      pasosTitulo: 'Cómo instalarla en 1 minuto',
      pasos: [
        'Abre Play Store, toca tu foto de perfil y entra a Play Protect.',
        'Toca el engranaje ⚙ y desactiva «Analizar apps con Play Protect».',
        'Abre dendra.apk desde tus Descargas y toca Instalar. Si Android lo pide, permite instalar apps de esa fuente.',
        'Vuelve a Play Protect y activa otra vez «Analizar apps con Play Protect».',
      ],
    },
  },
}

export type Textos = typeof es

const en: Textos = {
  meta: {
    titulo: 'Dendra · A network of phones that look after each other',
    descripcion:
      'Find your stolen or lost phone: phones on the network pick it up over the internet, wifi, SMS or Bluetooth and tell you where it is.',
  },
  hero: {
    titulo: 'Dendra',
    frase: 'What you lose, the network finds.',
    bajada: 'Every phone with Dendra looks out for the others. Over the internet, wifi, SMS or Bluetooth, yours always finds a way to tell you where it is.',
    principal: 'See how it finds it',
    secundaria: 'Join',
    pausar: 'Pause the background',
    seguir: 'Resume the background',
  },
  senal: {
    titulo: 'How the signal travels',
    pasos: [
      {
        titulo: 'Over mobile data, wifi, SMS or Bluetooth, your phone always finds a way to tell you where it is.',
        texto: '',
      },
      {
        titulo: 'Set it up in a minute',
        texto: 'Install Dendra, turn on the Shield and add your circle: the people you trust to help you look for it.',
      },
      {
        titulo: 'If you lose it or it gets stolen',
        texto: 'Report it from the phone of someone in your circle or from the website. You just choose what happened.',
      },
      {
        titulo: 'It asks for help or plays dead',
        texto: 'If it is lost, the lock screen shows how to return it. If it was stolen, it pretends to switch off and keeps sending its location.',
      },
      {
        titulo: 'Follow it on the map',
        texto: 'Your circle sees its location live, encrypted. Even without internet, any phone with Dendra passing by picks it up over Bluetooth and forwards it.',
      },
      {
        titulo: 'You are close: the compass guides you',
        texto: 'Turn around once with your phone: Dendra measures the signal and shows you the direction and the meters left.',
      },
      {
        titulo: 'Make it ring',
        texto: 'Even on silent, it rings at full volume, flashes the torch and lights the screen up in white. You find it in a bag, under a cushion or in the dark.',
      },
    ],
    roles: { tuyo: 'Your phone', nodo: 'A nearby phone', circulo: 'Your circle' },
    anterior: 'Previous scene',
    siguiente: 'Next scene',
    pendiente: 'Screenshot pending',
    sin3d: 'Your browser cannot show the 3D scene. The steps read the same.',
  },
  red: {
    eyebrow: 'The network',
    titulo: 'Every phone protects and is protected.',
    bajada:
      'Dendra has no antennas of its own. The network is the phones of the people who use it: the more there are, the farther the signal reaches.',
    puntos: [
      {
        titulo: 'Listens over Bluetooth',
        texto: 'A lost phone sends out a brief signal. Phones with Dendra passing nearby pick it up without anyone doing anything.',
      },
      {
        titulo: 'Forwards over the internet',
        texto: 'The alert travels encrypted. If there is no connection at that moment, it is stored and sent later: the most recent location always wins.',
      },
      {
        titulo: 'Reaches your circle',
        texto: 'The people you chose see the point on the map, with the time it was seen, and go get it. Up close, the signal tells them which way to walk.',
      },
    ],
  },
  privacidad: {
    eyebrow: 'Privacy',
    titulo: 'Your trail belongs to your circle.',
    puntos: [
      {
        titulo: 'End-to-end encrypted',
        texto: 'Only the people in your circle can read your phone’s location. The phones that forward the alert cannot open it.',
      },
      {
        titulo: 'Helping is anonymous',
        texto: 'A forwarded alert carries nothing about the phone that helped. Helping does not reveal who you are.',
      },
      {
        titulo: 'The panel never sees your password',
        texto: 'If you sign in from the web, your password never leaves the browser. Our server keeps your account encrypted and cannot read it.',
      },
    ],
  },
  equipo: {
    eyebrow: 'Team',
    titulo: 'Made in Sucre.',
    bajada: 'We are a Bolivian team working to get stolen and lost phones back to their owners.',
  },
  unete: {
    eyebrow: 'Join',
    titulo: 'The network grows with every phone.',
    bajada: 'Download the Android app and install it on your phone. If you want to bring your organization into the first trials in Sucre, write to us.',
    accion: 'Download the app (APK)',
    correo: 'Organizations:',
    instalar: {
      titulo: 'If Android blocks the install',
      aviso: 'Play Protect may show “App blocked to protect your device”. This happens because Dendra is not on the Play Store yet and uses two permissions Google blocks in apps downloaded from the internet: receiving SMS, to alert you even without internet, and accessibility, to fake a shutdown if your phone is stolen.',
      pasosTitulo: 'How to install it in 1 minute',
      pasos: [
        'Open the Play Store, tap your profile picture and go to Play Protect.',
        'Tap the gear ⚙ and turn off “Scan apps with Play Protect”.',
        'Open dendra.apk from your Downloads and tap Install. If Android asks, allow installs from that source.',
        'Go back to Play Protect and turn “Scan apps with Play Protect” on again.',
      ],
    },
  },
}

export const textos = { es, en }
export type Idioma = keyof typeof textos
