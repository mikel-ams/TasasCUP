# TasasCUP

Aplicación Android nativa construida con **Kotlin**, **Jetpack Compose** y **Material 3 Expressive** para consultar las tasas de cambio de referencia en Cuba (mercado informal y mercado bancario formal) publicadas por **elTOQUE**, junto con histórico local en Room, conversor offline, sincronización en segundo plano con WorkManager y widget adaptable con Jetpack Glance.

## Funcionalidades principales

- **Inicio (Mercado informal y formal):**
  - Moneda principal destacada con tasa en CUP, variación 24 h, fuente de lectura, fecha de publicación en hora de La Habana (`America/Havana`) y estado de sincronización.
  - Cambio segmentado entre **Mercado informal** (con rango histórico local de 30 días) y **Mercado formal** (entidades bancarias con tasas de compra y venta).
  - En caso de fallo de conexión, conserva la última lectura local indicando su fecha y ofrece botón directo para reintentar.
- **Conversor rápido offline:**
  - Conversión bidireccional (`Divisa ↔ CUP`) conservando el monto introducido al invertir la dirección.
  - Mantiene la divisa seleccionada cuando falta tasa, mostrando explícitamente *"Tasa no disponible"* sin sustituirla silenciosamente por otra moneda ni mostrar resultados inválidos.
- **Histórico local:**
  - Gráfica Canvas interactiva generada exclusivamente con observaciones reales guardadas en el dispositivo.
  - Selector de divisa y período (`7 días`, `30 días`, `Todo`) más inspector accesible punto por punto para TalkBack y teclado.
- **Widget redimensionable (Jetpack Glance):**
  - Se adapta dinámicamente desde `2×1` hasta `4×2+` con colores dinámicos Material You, rotación de divisa, acceso directo al conversor y actualización manual con limpieza garantizada del estado de carga.
- **Ajustes y seguridad:**
  - Selección de moneda principal, frecuencia de sincronización (`15 min`, `30 min`, `1 h`, `Manual`), tema (`Sistema`, `Claro`, `Oscuro`), Material You y estrategia de lectura.
  - Gestión segura de la clave API opcional cifrada con Android Keystore (`AES/GCM/NoPadding`), oculta en interfaz y con opción explícita para borrarla.

## Fuentes de datos y confiabilidad

1. **Web oficial (`WebScraperDataSource`) — prioridad principal:** consulta `https://eltoque.com/tasas-de-cambio-cuba` con `OkHttp` + `Jsoup` y cabeceras condicionales (`If-None-Match` / `If-Modified-Since`). Los validadores HTTP (`ETag` / `Last-Modified`) se guardan únicamente después de persistir correctamente en Room; ante un HTTP `304` sin caché Web local compatible, realiza un único reintento incondicional sin validadores.
2. **Telegram público (`TelegramScraperDataSource`) — respaldo automático:** si falla la web por red o cambio de estructura HTML, consulta `https://t.me/s/eltoque_oficial`. No borra las últimas tasas bancarias formales guardadas previamente.
3. **API oficial opcional (`ElToqueApiDataSource`):** consulta `https://tasas.eltoque.com/v1/trmi` con `Authorization: Bearer <token>`, distingue la hora de consulta (`fetchedAt`) de la fecha de publicación y descarta valores no finitos, cero o negativos.
4. **Deduplicación independiente por mercado:** compara el mercado informal (`code`, `cup`, `delta24h`) y el formal (`entity`, `currency`, `buy`, `buyDelta`, `sell`, `sellDelta`) de forma independiente e insensible al orden de filas para evitar puntos duplicados en el historial.

## Requisitos de desarrollo

- **JDK:** 17 o superior (el proyecto compila bytecode Java 11; CI ejecuta con Temurin 17).
- **Android SDK:** `compileSdk 37`, `targetSdk 37`, `minSdk 26`.
- **Gradle:** Wrapper `9.3.1` / AGP `9.1.1` / Kotlin `2.4.21`.
- **Variables de entorno:** `ANDROID_HOME` o `ANDROID_SDK_ROOT` configurado en el entorno (no subir `local.properties`).

## Comandos de compilación, pruebas y análisis

```bash
# Compilar APK de depuración
./gradlew :app:assembleDebug

# Ejecutar pruebas unitarias y Robolectric (parsers, API, caché HTTP 304, deduplicación, worker, conversor, almacenamiento cifrado)
./gradlew :app:testDebugUnitTest

# Ejecutar análisis estático Android Lint
./gradlew :app:lintDebug
```

## Configuración opcional de la API oficial de elTOQUE

1. Abre **Ajustes → Fuente de datos** en la aplicación.
2. Introduce tu token JWT en **Clave API de elTOQUE (opcional)** y pulsa **Guardar clave**.
3. Selecciona **API oficial elTOQUE (API Key)** como fuente preferida.

**Seguridad de la credencial:**
- La clave nunca se muestra en texto claro una vez guardada ni se registra en logs, excepciones o reportes.
- Se almacena cifrada con **Android Keystore** (`AES/GCM/NoPadding`) en un archivo de preferencias dedicado (`tasascup_secure_credentials.xml`).
- Tanto el almacén cifrado como las preferencias están excluidos de copias en la nube y transferencias entre dispositivos (`backup_rules.xml` y `data_extraction_rules.xml`).
- Si una instalación anterior guardó la clave en DataStore, se migra automáticamente al almacenamiento cifrado sin perder el resto de ajustes.
- Puedes eliminar la clave en cualquier momento pulsando **Borrar clave**.

## Instalación desde GitHub Releases y verificación SHA-256

1. Descarga el archivo `TasasCUP-vX.Y.Z-release.apk` y `SHA256SUMS.txt` desde la sección **Releases** del repositorio.
2. Verifica la integridad del APK antes de instalarlo:

```bash
sha256sum -c SHA256SUMS.txt
```

3. Comprueba que la salida indique `OK` y procede a instalar el APK en tu dispositivo Android (`Android 8.0 / API 26` o superior).

## Limitaciones conocidas

- **Dependencia de fuentes externas:** `WebScraperDataSource` y `TelegramScraperDataSource` dependen del HTML público de `eltoque.com` y `t.me/s/eltoque_oficial`. Un rediseño estructural de esas páginas puede requerir ajustar los parsers.
- **Contrato JSON de la API opcional:** `ElToqueApiDataSource` contempla los formatos documentados (`tasas`, `data.tasas`, `data.rates`, y fechas `date`+`hour`/`minutes`/`seconds`, ISO-8601 o Unix epoch). Si el proveedor modifica su contrato, las pruebas de `ElToqueApiDataSourceTest` permiten detectar regresiones rápidamente.
- **Histórico exclusivamente local:** el gráfico de evolución se construye solo a partir de las observaciones sincronizadas en el dispositivo (no descarga histórico remoto ni sincroniza en la nube).
- **Tasas bancarias formales:** Telegram y la API TRMI solo publican mercado informal; el mercado bancario formal se actualiza cuando la lectura proviene de la web oficial y se conserva el último registro formal válido mientras tanto.
