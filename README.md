# elCAMBIO

Aplicación Android nativa construida con **Kotlin**, **Jetpack Compose** y **Material 3 Expressive** para consultar tasas de cambio de referencia en Cuba (mercado informal y mercado formal bancario/oficial), con histórico local y remoto en Room, alertas de umbral, conversor bidireccional offline, widgets adaptables con Jetpack Glance, minijuego educativo *Bolsa Express* y actualizador interno verificado mediante GitHub Releases.

> **Nota sobre migración desde TasasCUP:** el cambio de `applicationId` a **`com.ams.elcambio`** constituye una aplicación distinta en Android. Las instalaciones antiguas con un identificador previo no se actualizan automáticamente sobre la nueva app.

## Funcionalidades principales

- **Inicio (Mercado Informal y Mercado Formal):**
  - Tasa principal en CUP con variación 24 h, rango histórico local de 30 días, procedencia real, estado de vigencia (`OK`, `STALE`, `DEGRADED`, caché local) y fecha normalizada a hora de Cuba (`HavanaTime`).
  - Sección **Mercado formal** con tasas oficiales del **Banco Central de Cuba (`bc.gob.cu`)** y entidades comerciales reportadas por la API pública.
  - Compartir resumen como imagen generada localmente y detalles interactivos por divisa.
- **Histórico:**
  - Gráfica interactiva Canvas en modo **Detalle** y **Comparativa** multi-divisa (`7d`, `30d`, `90d`, `1a`, `Todo`) para mercado informal y series oficiales del BCC (hasta 30 días), con controles accesibles para TalkBack y teclado.
- **Conversor bidireccional offline:**
  - Conversión `Divisa ↔ CUP` conservando el monto al invertir, selector de divisa en barra superior, límite lógico de cálculo con alerta y ajuste manual (`± CUP`). Nunca sustituye silenciosamente la divisa seleccionada cuando falta tasa.
- **Alertas locales de umbral:**
  - Reglas por divisa (`cuando llegue a X CUP` y `cuando suba +X CUP`) evaluadas únicamente con tasas válidas y vigentes; solo se marcan como disparadas tras entrega efectiva al sistema de notificaciones.
- **Widgets adaptables (Jetpack Glance):**
  - Formatos `Ajustable (3×2)`, `2×1`, `2×2` y `4×2` (con vistas previas independientes y vistas dinámicas de Glance en Android compatible), sparkline en Bitmap, rotación de divisa principal, acceso directo al conversor y sincronización con tema e icono **Granate Pastel**.
- **Ajustes, apariencia y minijuego:**
  - Temas `Sistema`, `Claro`, `Oscuro`, Material You y paletas de acento (incluyendo **Granate Pastel**, que cambia también el icono de la app, barra superior y widgets).
  - Minijuego *Bolsa Express* (acceso desde el menú del botón flotante en **Inicio**): velas OHLC, volumen, Compra/Venta/Máx/Mín, niveles, XP, misiones y 4 habilidades desbloqueables con persistencia local.
- **Actualizador interno (GitHub Releases):**
  - Consulta el repositorio `mikel-ams/TasasCUP`, consulta metadatos del APK y comprueba el digest SHA-256 cuando existe, verifica HTTPS/dominios/redirecciones, tamaño, SHA-256, validez del APK, `applicationId`, `versionCode` sin downgrades y compatibilidad de firma con la app instalada antes de abrir el instalador del sistema. Preparado arquitectónicamente para migrar el motor posteriormente a **AMS Updater Core**.

## Fuentes de datos

1. **API pública Worker (`TasasCupApiDataSource`) — fuente principal:** consulta `https://tasascup-api.appmovilhabana.workers.dev` (`/api/v1/rates`, `/api/v1/history`, `/api/v1/formal`, `/api/v1/status`, `/health`). Prioriza el mercado informal, respeta `Retry-After` en HTTP `429`, gestiona `OK`, `STALE`, `DEGRADED`, `UNAVAILABLE` y evita redescargar histórico de 90 días en cada refresco manual.
2. **CubaDivisas (`CubaDivisasDataSource`) — respaldo automático:** consulta `https://cubadivisas.com` cuando la fuente principal no está disponible. Mantiene su procedencia real (**Fuente alternativa**) y calcula su vigencia según la antigüedad efectiva de publicación.
3. **Banco Central de Cuba (`BccRatesDataSource`) — opcional e independiente:** consulta `https://api.bc.gob.cu` (con respaldo HTML `https://www.bc.gob.cu`) sin bloquear ni invalidar el mercado informal.
4. **Respaldo local (Room v2):** conserva snapshots e históricos locales offline con esquema exportado (`app/schemas/`) y migraciones explícitas (`MIGRATION_1_2`).

## Requisitos y comandos

- **JDK:** 21 (bytecode Java 11).
- **Android SDK:** `compileSdk 37` (`android-37.0`, Build Tools `37.0.0`), `targetSdk 36`, `minSdk 26`.
- **Stack:** Gradle `9.3.1`, AGP `9.1.1`, Kotlin `2.4.21`, KSP `2.3.14`, Compose BOM `2026.12.00`, Material 3 `1.5.0`.

```bash
# Análisis estático Android Lint
./gradlew --no-daemon :app:lintDebug

# Pruebas unitarias y Robolectric
./gradlew --no-daemon :app:testDebugUnitTest

# Compilación APK Debug solo en AI Studio (usa su clave local)
./gradlew --no-daemon :app:assembleDebug
```

GitHub Actions ejecuta Android Lint y todas las pruebas unitarias/Robolectric con Java 21 y SDK `android-37.0`, sin `DEBUG_KEYSTORE_BASE64` ni compilación de APK Debug. La firma Debug local queda reservada exclusivamente al emulador de Google AI Studio. Para generar un APK Release firmado de prueba con la clave Release de GitHub, ejecutar manualmente el workflow en `main` con `build_signed_apk=true`; se entrega como artifact de Actions sin crear tag ni release.

## Publicación y verificación de Release

La app pública consulta únicamente el canal Estable. Los tags `vX.Y.Z` (Estable) y `vX.Y.Z-beta.N` / `vX.Y.Z-rc.N` (compatibilidad del motor con preliminares) deben coincidir con `versionName` en Gradle. El título del borrador es `elCAMBIO X.Y.Z — Build N` y se distribuye un único archivo adjunto `elCAMBIO_X.Y.Z_N.apk` (sin manifiestos JSON ni archivos SHA-256 adicionales). El workflow valida identidad, firma y SHA-256, extrae las notas desde `CHANGELOG.md` y crea el borrador mediante `gh release create` sin sobrescribir releases existentes; la publicación final es siempre manual. Sincronizar `CHANGELOG.md` y `app/src/main/assets/CHANGELOG.md` de forma idéntica antes de crear cada tag.

## Seguridad y privacidad

Consulta [SECURITY.md](SECURITY.md) y [PRIVACY.md](PRIVACY.md) para el detalle de cifrado con Android Keystore, exclusiones de backup, validación de actualizaciones y permisos.
