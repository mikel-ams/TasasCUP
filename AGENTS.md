# AGENTS.md — Guía técnica para agentes y mantenedores de TasasCUP

Este documento describe la arquitectura, invariantes de confiabilidad, convenciones y flujo de publicación de **TasasCUP** (`applicationId = "com.aistudio.tasascup.cubaex"`, `namespace = "com.example"`).

## 1. Mapa de módulos y flujo de datos

```text
app/src/main/java/com/example/
├── TasasCupApplication.kt          # Inicialización Hilt + WorkManager + programación periódica
├── MainActivity.kt                 # Edge-to-edge, WindowSizeClass, deep links desde el widget
├── di/AppModules.kt                # Proveedores Hilt (OkHttp, Room, Json, TokenCipher, WidgetUpdater)
├── domain/model/RateModels.kt      # Modelos de dominio, RatesDataSource, FetchOutcome, excepciones
├── data/
│   ├── local/
│   │   ├── db/                     # RateEntities.kt, TasasDao.kt, TasasDatabase.kt (Room v1)
│   │   └── prefs/                  # SecureTokenStore.kt (Keystore AES-GCM), UserPreferencesStore.kt
│   └── remote/
│       ├── parser/                 # ElToqueWebParser.kt, ElToqueTelegramParser.kt
│       └── source/                 # OkHttpAwait.kt, WebScraperDataSource.kt,
│                                   # TelegramScraperDataSource.kt, ElToqueApiDataSource.kt
│   └── repository/RatesRepository.kt # Orquestación, fallback, caché HTTP 304, deduplicación, rango 30d
├── worker/
│   ├── SyncRatesWorker.kt          # CoroutineWorker con reintentos acotados y limpieza NonCancellable
│   └── SyncScheduler.kt            # Programación periódica (≥ 15 min) con restricción CONNECTED
├── widget/
│   ├── TasasGlanceWidget.kt        # Widget Glance adaptable 2x1..4x2+ y WidgetRefreshCoordinator
│   └── WidgetChartBitmapRenderer.kt # Renderizado Bitmap del sparkline para RemoteViews
├── ui/
│   ├── TasasCupApp.kt              # Navegación adaptable (NavigationBar / NavigationRail)
│   ├── theme/                      # Color.kt, Theme.kt (Material You + Turquesa/Coral), Type.kt
│   ├── components/                 # ExpressiveComponents.kt (avatares, badges, RollingNumberText)
│   ├── viewmodel/                  # HomeViewModel, HistoryViewModel, ConverterViewModel, SettingsViewModel
│   └── screens/                    # HomeScreen, HistoryScreen, ConverterScreen, SettingsScreen
└── util/Formatters.kt              # Formateo CUP, deltas y fechas en America/Havana
```

### Flujo de datos principal
1. `SyncRatesWorker`, `HomeViewModel` o `RefreshWidgetAction` invocan `RatesRepository.syncRates(forceRefresh)`.
2. `RatesRepository` selecciona la cadena de fuentes según `SyncSourcePreference` (`AUTO_WEB_FIRST`, `TELEGRAM_ONLY`, `API_KEY`).
3. Las fuentes remotas usan `OkHttpAwait` (cancelable) y parsers puros validados.
4. `RatesRepository` persiste cambios en Room (`TasasDao.insertFullSnapshot`), guarda cabeceras `ETag`/`Last-Modified` solo tras éxito en BD, y actualiza widgets de forma aislada (`updateWidgetsSafely`).
5. Las pantallas observan `StateFlow` derivados de Room + DataStore; nunca muestran datos inventados.

## 2. Convenciones de código, UI, fechas y divisas

- **Kotlin y Compose:** usar Kotlin estricto, Jetpack Compose, Material 3 Expressive y textos externalizados en `res/values/strings.xml` en español.
- **Accesibilidad:** objetivos táctiles mínimos de `48.dp`, `contentDescription` significativos, soporte de `LocalReduceMotion` en animaciones, y controles alternativos de teclado/TalkBack sobre gráficos Canvas (`HistoryScreen`).
- **Fechas y zona horaria:** todas las fechas de publicación y visualización se normalizan a `America/Havana` (`ElToqueWebParser.HAVANA`). Nunca presentar `fetchedAt` como hora exacta de publicación: si la fuente no trae fecha de publicación, marcar `isInformalApproximate = true`.
- **Divisas y conversor:** normalizar códigos a mayúsculas (`trim().uppercase()`). En `ConverterViewModel`, nunca cambiar silenciosamente `selectedCurrency` cuando no exista tasa; exponer `currentRateCup = null` y `convertedResult = null`.
- **Widgets Glance:** ningún contenedor (`Column`, `Row`, `Box`) puede superar los **10 hijos directos** (límite de `RemoteViewsTranslator`).

## 3. Reglas de Room, caché HTTP y cancelación

- **Base de datos Room (`TasasDatabase`):**
  - **Prohibido** usar `fallbackToDestructiveMigration` o eliminar datos del usuario.
  - Cualquier cambio futuro de esquema requiere incrementar `version` y añadir una `Migration` explícita con prueba automatizada.
- **Deduplicación:** comparar mercado informal (`code`, `cup`, `delta24h`) y formal (`entity`, `currency`, `buy`, `buyDelta`, `sell`, `sellDelta`) de forma independiente e insensible al orden. Un snapshot informal-only nunca debe borrar el último registro formal válido.
- **Caché HTTP (`ETag` / `Last-Modified`):**
  - Guardar validadores únicamente después de que `saveSnapshotIfChanged` termine sin error.
  - Ante HTTP `304`, validar que exista caché local compatible de origen `WEB`. Si la BD está vacía o la última lectura vino de otra fuente, limpiar validadores y ejecutar **un único** reintento incondicional (`forceRefresh = true`).
- **Cancelación y aislamiento:**
  - `CancellationException` siempre se relanza sin activar fallback ni ser tragada por `runCatching`.
  - Un fallo actualizando widgets Glance nunca debe revertir ni marcar como fallida una sincronización ya persistida.
  - `SyncRatesWorker` devuelve `Result.retry()` mientras `runAttemptCount < MAX_RETRY_ATTEMPTS` y `Result.failure()` al agotarlos; siempre limpia `widgetLoading = false` bajo `NonCancellable`.

## 4. Comandos de verificación

```bash
# Compilar debug
./gradlew :app:assembleDebug

# Ejecutar todas las pruebas unitarias y Robolectric
./gradlew :app:testDebugUnitTest

# Ejecutar Android Lint
./gradlew :app:lintDebug
```

> Nota para pruebas Robolectric: fijar `@Config(sdk = [36])` mientras Robolectric `4.16.1` no soporte API 37 directamente, y usar `createTestPrefsHarness(...)` con `AesGcmTestTokenCipher` para aislar DataStore y cifrado entre pruebas.

## 5. Manejo de secretos y copias de seguridad

- **Nunca** registrar tokens, claves API ni cabeceras `Authorization` en `Log`, mensajes de error, pruebas o artefactos de CI.
- Almacenar el token de la API únicamente mediante `SecureTokenStore` (Android Keystore `AES/GCM/NoPadding`). `UserPreferences` solo expone `hasApiKey: Boolean`.
- Mantener excluidos `tasascup_secure_credentials.xml` y `tasascup_prefs.preferences_pb` en `app/src/main/res/xml/backup_rules.xml` y `app/src/main/res/xml/data_extraction_rules.xml` (tanto en `cloud-backup` como en `device-transfer`).
- No modificar `debug.keystore`, `debug.keystore.base64` ni los bloques `signingConfigs` / `buildTypes` de `app/build.gradle.kts`.

## 6. Procedimiento de release

1. Mantener intacto `applicationId = "com.aistudio.tasascup.cubaex"` (cambiarlo rompería las actualizaciones sobre instalaciones existentes).
2. Incrementar `versionCode` y actualizar `versionName` a formato SemVer `X.Y.Z` (por ejemplo `1.0.0`) en `app/build.gradle.kts`.
3. Ejecutar localmente `./gradlew :app:lintDebug :app:testDebugUnitTest :app:assembleDebug`.
4. Configurar en el repositorio de GitHub los secretos del keystore de subida (alias `upload`):
   - `ANDROID_KEYSTORE_BASE64`
   - `ANDROID_STORE_PASSWORD`
   - `ANDROID_KEY_PASSWORD`
5. Crear y empujar un tag `vX.Y.Z` que coincida exactamente con `versionName` para disparar el workflow `.github/workflows/android.yml`, que compila `assembleRelease`, verifica la firma con `apksigner verify`, genera `SHA256SUMS.txt` y publica el Release en GitHub.

## 7. Trabajo futuro pendiente (no implementado aún)

- [ ] Activar `isMinifyEnabled = true` y reglas ProGuard/R8 probadas para `release` junto con pruebas de humo en dispositivo físico.
- [ ] Exportar esquemas de Room (`ksp { arg("room.schemaLocation", ...) }`) para facilitar futuras migraciones `v1 → v2` con `MigrationTestHelper`.
- [ ] Añadir pruebas instrumentadas de UI (Compose UI Test en emulador CI) cubriendo navegación, lector de pantalla y tamaño dinámico del widget.
- [ ] Evaluar soporte de notificaciones locales opcionales por alertas de umbral de cambio.
