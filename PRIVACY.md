# Política de Privacidad — elCAMBIO

**elCAMBIO** (`com.ams.elcambio`) es una aplicación informativa para consultar tasas de cambio de referencia en Cuba. No requiere crear cuenta, no incluye publicidad ni SDKs de rastreo.

## Datos tratados en el dispositivo

- **Preferencias de usuario:** moneda principal, intervalo de sincronización, tema visual, paleta de acento y reglas de alertas locales (almacenadas en DataStore en el dispositivo).
- **Histórico y caché de tasas:** observaciones recibidas desde las fuentes públicas configuradas (API pública, fuente alternativa de respaldo y Banco Central de Cuba), almacenadas en la base de datos local Room.
- **Progreso del minijuego:** nivel, experiencia, habilidades y récord guardados únicamente en preferencias locales.
- **Copias de seguridad:** los archivos de preferencias sensibles (`tasascup_secure_credentials.xml` y `datastore/tasascup_prefs.preferences_pb`) están excluidos de las copias de seguridad en la nube y transferencias entre dispositivos.

## Comunicaciones de red

La aplicación únicamente realiza peticiones HTTPS hacia:
- `https://tasascup-api.appmovilhabana.workers.dev` (tasas de referencia, histórico y mercado formal).
- `https://cubadivisas.com` (respaldo automático cuando la fuente principal no está disponible).
- `https://api.bc.gob.cu` / `https://www.bc.gob.cu` (tasas oficiales del Banco Central de Cuba, opcional).
- `https://api.github.com` / `https://github.com` y los dominios de descarga de GitHub `objects.githubusercontent.com` / `release-assets.githubusercontent.com` (comprobaciones manuales y automáticas en segundo plano de nuevas versiones cuando las actualizaciones automáticas están habilitadas; la descarga del APK solo ocurre cuando el usuario la solicita).

## Permisos utilizados

- `INTERNET` y `ACCESS_NETWORK_STATE`: consultar tasas y comprobar actualizaciones.
- `POST_NOTIFICATIONS`: mostrar alertas locales de umbral de tasa y avisos de nuevas versiones o instalación, según las preferencias y permisos del usuario.
- `REQUEST_INSTALL_PACKAGES`: permitir instalar una actualización verificada descargada desde GitHub Releases (el usuario autoriza expresamente este permiso en Android).
- `VIBRATE`: retroalimentación háptica en interacciones de la interfaz.
