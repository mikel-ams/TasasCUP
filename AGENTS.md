# AGENTS.md — Guía técnica para agentes y mantenedores de elCAMBIO

Este documento describe la arquitectura vigente, invariantes de seguridad y confiabilidad, convenciones y flujo de publicación de **elCAMBIO** (`applicationId = "com.ams.elcambio"`, `namespace = "com.example"`).

> **Compatibilidad:** la transición desde el antiguo `applicationId` de TasasCUP a `com.ams.elcambio` implica una aplicación separada en Android; no intentar sobrescribir instalaciones antiguas ni cambiar `com.ams.elcambio` en futuras versiones.

## 1. Mapa de módulos y flujo de datos

```text
app/src/main/java/com/example/
├── TasasCupApplication.kt          # Inicialización Hilt + WorkManager + programación periódica
├── MainActivity.kt                 # Edge-to-edge, WindowSizeClass, deep links validados, AppIconSwitcher
├── di/AppModules.kt                # Hilt: OkHttp, Room (MIGRATION_1_2 y MIGRATION_2_3), Json, WidgetUpdater, AlertNotifier
├── domain/model/
│   ├── RateModels.kt               # Dominio, DataSourceType, ApiDataStatus, UserPreferences, reglas de alertas
│   └── AppUpdateModels.kt          # SemVer, UpdateManifest, AppUpdateErrorKind, AppUpdateState
├── data/
│   ├── local/
│   │   ├── db/                     # RateEntities.kt, TasasDao.kt, TasasDatabase.kt (Room v3, exportSchema=true)
│   │   └── prefs/                  # SecureTokenStore.kt (Keystore AES-GCM), UserPreferencesStore.kt (DataStore)
│   ├── remote/
│   │   ├── parser/                 # HtmlExtractionUtils.kt, CubaDivisasParser.kt, BccRatesParser.kt
│   │   └── source/                 # OkHttpAwait.kt, TasasCupApiDataSource.kt, TasasCupApiModels.kt,
│   │                               # CubaDivisasDataSource.kt, BccRatesDataSource.kt, GitHubReleaseDataSource.kt
│   └── repository/
│       ├── RatesRepository.kt      # Orquestación, fallback, frescura, deduplicación, histórico, concurrencia
│       ├── RatesFreshnessPolicy.kt # Cálculo centralizado de vigencia real por fuente y edad
│       └── AppUpdateManager.kt     # Verificación SHA-256, APK, packageId, versionCode, firma, canales estable y beta
├── notifications/
│   └── RateAlertNotifier.kt        # Evaluación de umbrales y entrega con confirmación real del sistema
├── worker/
│   ├── SyncRatesWorker.kt          # CoroutineWorker con reintentos acotados y limpieza NonCancellable
│   └── SyncScheduler.kt            # WorkManager periódico (>= 15 min) y único inmediato (KEEP)
├── widget/
│   ├── TasasGlanceWidget.kt        # Widgets Glance (Ajustable 3x2, 2x1, 2x2, 4x2) y soporte Granate Pastel
│   ├── WidgetChartBitmapRenderer.kt# Sparkline en Bitmap para RemoteViews
│   └── WidgetTypography.kt
├── ui/
│   ├── TasasCupApp.kt              # Navegación adaptable (NavigationBar / NavigationRail)
│   ├── theme/                      # Color.kt, Theme.kt (Material You + paletas + Granate Pastel), Type.kt
│   ├── components/                 # ExpressiveComponents, AppUpdateSection, CurrencyDetailOverlay, RechartsStyleHistoryChart
│   ├── viewmodel/                  # HomeViewModel, HistoryViewModel, ConverterViewModel, SettingsViewModel, AppUpdateViewModel
│   └── screens/                    # HomeScreen, HistoryScreen, ConverterScreen, SettingsScreen, AboutScreen,
│                                   # StockMiniGameOverlay + minigame/{BrokerGameModels, BrokerCandleChart, BrokerSubViews}
└── util/
    ├── HavanaTime.kt               # Zona canónica America/Havana + ajuste temporal DST Cuba (2026-11-01..2027-11-07)
    ├── Formatters.kt               # Formateo CUP, deltas, procedencia y fechas con HavanaTime.displayZoneFor
    ├── ApkShareHelper.kt           # Compartición segura de APK por FileProvider no exportado
    ├── AppIconSwitcher.kt          # Activity aliases Default / Granate Pastel
    └── SummaryImageSharer.kt       # Generación y compartición de tarjeta resumen como imagen
```

### R07 — Transporte experimental
- Solo las consultas públicas del Worker usan HttpEngine (Android 34+ con extensión S 7), OkHttp y alternativa HTTP/1.1. Mantener TLS y límites de tamaño; no modificar la pila de red del actualizador ni los proveedores externos.
- Developer Tools permite compartir el diagnóstico de la sesión como archivo .log temporal. Mantener 80 eventos y un máximo de 192 caracteres por evento, sin escrituras periódicas. No registrar URLs completas, direcciones IP, claves, cuerpos ni mensajes de excepción.
- La fuente primaria precisa y vigente puede sustituir un respaldo aproximado adquirido antes, dentro de 10 minutos, sin modificar fechas históricas. Un respaldo exacto más reciente se conserva.
- Validar R07 en dispositivos físicos con y sin VPN por Wi-Fi y datos móviles antes de etiquetar una release.

### Flujo principal de tasas
1. `HomeViewModel`, `SyncRatesWorker` o el widget invocan `RatesRepository.syncRates(forceRefresh)`.
2. Primero se consulta la fuente principal (`TasasCupApiDataSource`, Worker API pública), sin bloquearla por fuentes secundarias.
3. El mercado formal del Worker (`/api/v1/formal`) y el BCC (`BccRatesDataSource`) se consultan de manera aislada y paralela; si fallan, se preservan las últimas tasas válidas sin invalidar lo informal.
4. Si la fuente principal falla, entra `CubaDivisasDataSource` como respaldo conservando su procedencia real (`CUBADIVISAS`) y calculando `isStale` con `RatesFreshnessPolicy` (nunca `stale = false` fijo).
5. La persistencia comparte un `persistenceMutex` transaccional entre `syncRates` y `syncHistoryForRange`. Los validadores HTTP (`ETag`/`Last-Modified`) se guardan únicamente tras persistir correctamente en Room.
6. Las alertas se evalúan solo con tasas válidas y vigentes; un token solo pasa a `triggeredAlertCurrencies` tras confirmación de entrega de `RateAlertNotifier`.

## 2. Convenciones obligatorias

- **Identidad:** nombre comercial **elCAMBIO**, `applicationId = "com.ams.elcambio"`, `namespace = "com.example"`. No renombrar `tasascup_db`, `tasascup_prefs` ni `tasascup_secure_credentials` sin migración explícita (protege datos existentes).
- **UI y accesibilidad:** Jetpack Compose + Material 3 Expressive, strings externalizados en `res/values/strings.xml`, objetivos táctiles `>= 48.dp`, `contentDescription` significativos, soporte de `LocalReduceMotion` y alternativas accesibles en gráficos Canvas.
- **Fechas y zona horaria:** almacenar instantes UTC (`epochMillis`) y usar siempre `HavanaTime.ZONE_ID` / `HavanaTime.displayZoneFor(instant)` al formatear. No mantener excepciones DST indefinidamente; verificar `HavanaTime.kt` al llegar 2027-11-07.
- **Conversor:** normalizar códigos con `AlertCurrencies.normalizeCode`; nunca sustituir silenciosamente la divisa seleccionada cuando no hay tasa.
- **Widgets Glance:** máximo 10 hijos directos por contenedor (`Column`, `Row`, `Box`).

## 3. Reglas de Room, concurrencia y cancelación

- **`TasasDatabase` (v3, `exportSchema = true`):** esquemas exportados en `app/schemas/` mediante KSP (`room.schemaLocation`). **Prohibido** usar `fallbackToDestructiveMigration`. Toda modificación de esquema requiere incrementar `version`, añadir `Migration` explícita y prueba con datos preexistentes.
- **Cancelación:** `CancellationException` siempre se relanza inmediatamente sin activar fallbacks ni ser tragada por `runCatching`.
- **Aislamiento:** fallos en BCC, alertas o widgets Glance nunca invalidan una sincronización informal ya persistida.
- **Histórico:** no descargar 90 días en cada refresco manual si existe histórico reciente dentro de `HISTORY_SYNC_COOLDOWN_MILLIS`.

## 4. Actualizador interno (preparado para AMS Updater Core)

- Repositorio oficial actual: `mikel-ams/TasasCUP` (`GitHubReleaseDataSource.REPO_SLUG`).
- Solo HTTPS hacia dominios permitidos (`api.github.com`, `github.com`, `objects.githubusercontent.com`, `release-assets.githubusercontent.com`) con validación de redirecciones y límite de descarga (`100 MB`).
- Utiliza un único APK canónico, tag SemVer y título con Build; Estable excluye preliminares, el motor conserva compatibilidad Beta con beta/RC y estables, pero la app pública solo expone Estable. Si existe un manifiesto histórico se valida estrictamente, pero no se exige ni se publica.
- Antes de instalar, `ApkVerifier` valida existencia, tamaño exacto, SHA-256 (cuando existe), integridad APK, `applicationId`, `versionCode` (sin downgrade) y compatibilidad de firma con la app instalada.
- Descargas en archivos `.part` con comprobación de espacio libre y limpieza de archivos obsoletos.

## 5. Seguridad y firma

- No modificar `debug.keystore`, `debug.keystore.base64` ni los bloques `signingConfigs` / `buildTypes` de `app/build.gradle.kts`.
- No registrar tokens, claves privadas ni cabeceras `Authorization`.
- `SecureTokenStore` verifica el resultado booleano de `.commit()` y nunca degrada a texto plano.
- Mantener `tasascup_secure_credentials.xml` y `datastore/tasascup_prefs.preferences_pb` excluidos en `backup_rules.xml` y `data_extraction_rules.xml`.
- Mantener `proguard-rules.pro` actualizado con todas las clases de Manifest (incluidos los 4 receivers Glance) y modelos `kotlinx.serialization`.

## 6. Comandos de verificación

```bash
./gradlew --no-daemon :app:lintDebug
./gradlew --no-daemon :app:testDebugUnitTest
./gradlew --no-daemon :app:assembleDebug
```

> CI usa JDK 21 y SDK de compilación 37 (paquete android-37.0), targetSdk 36 y Robolectric API 36. Lint y pruebas unitarias de la variante Debug no requieren firmar un APK. La clave Debug aprobada se reserva para el emulador de Google AI Studio; no se pide, genera ni usa en GitHub. La compilación firmada de GitHub utiliza únicamente los secretos Release.

## 7. Procedimiento de release y política SemVer

1. Confirmar `applicationId = "com.ams.elcambio"`, `versionCode` estrictamente creciente (`+1` en cada release/tag publicado) y `versionName = "X.Y.Z"`.
2. **Evaluación obligatoria de versión SemVer tras la primera release pública (para futuras entregas e IAs):**
   - Antes de preparar cada nueva publicación, revisar **todos** los cambios realizados desde el último tag publicado (`git diff`/historial) y decidir la versión SemVer correspondiente:
     - **MAJOR (`X.0.0`):** cambios incompatibles, rediseños estructurales profundos o migraciones que alteren el contrato para los usuarios.
     - **MINOR (`x.Y.0`):** nuevas funcionalidades compatibles (nuevas pantallas, controles, modos o capacidades visibles).
     - **PATCH (`x.y.Z`):** correcciones de errores, ajustes visuales, optimizaciones de rendimiento o mejoras menores sin nuevas funciones mayores.
   - Para 1.0.0, titular Primera versión pública y enumerar las funcionalidades disponibles, no cambios internos de desarrollo.
   - **Normas permanentes para el registro de cambios público (`CHANGELOG.md`) desde futuras versiones:**
     - Usar un lenguaje natural, claro, profesional y orientado al usuario general, describiendo los beneficios y mejoras perceptibles.
     - Evitar tecnicismos innecesarios, nombres de clases, archivos, dependencias, métodos y referencias internas a parches de desarrollo.
     - Redactar cada nueva versión bajo `## [X.Y.Z] — Build N` agrupando los cambios en **### Novedades**, **### Mejoras** y **### Correcciones**; omitir cualquier categoría vacía.
     - Mantener descripciones breves, precisas y sin repeticiones, agrupando correcciones técnicas relacionadas en una misma descripción comprensible.
     - No incluir funcionalidades que todavía no hayan sido implementadas.
     - Respetar SemVer, conservar íntegros los registros de versiones anteriores y mantener el formato compatible con el actualizador interno y el workflow de publicación.
     - **Regla de oro:** ningún cambio exclusivo de los Ajustes de desarrollo deberá aparecer en los registros de cambios públicos, novedades de la app ni GitHub Releases.
     - Los informes técnicos de desarrollo y auditoría deben mantenerse siempre separados del registro de cambios público.
   - Mantener `CHANGELOG.md` (raíz) y `app/src/main/assets/CHANGELOG.md` **idénticos** (el workflow CI lo valida con `cmp`).
3. Ejecutar `lintDebug` y `testDebugUnitTest` en CI; `assembleDebug` solo en AI Studio con su clave local. Para validar el APK de producción sin tag ni borrador, ejecutar manualmente el workflow en main con `build_signed_apk`.
4. Secretos en GitHub Actions: `ANDROID_KEYSTORE_BASE64`, `ANDROID_STORE_PASSWORD`, `ANDROID_KEY_PASSWORD` (y opcionalmente `ANDROID_KEY_ALIAS` si el alias original no es `upload`, y `ANDROID_EXPECTED_CERT_SHA256`).
5. De cara al usuario solo se distribuyen versiones **Estables**; únicamente con autorización explícita crear y empujar el tag SemVer (`vX.Y.Z`). El workflow verifica firma, calcula SHA-256 y prepara un borrador cuyo único asset es el APK canónico; publicación manual tras pruebas.
