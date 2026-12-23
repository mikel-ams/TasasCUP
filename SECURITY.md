# Política de Seguridad — elCAMBIO

## Versiones soportadas

| Versión | Estado |
|---------|--------|
| `1.0.x` | Soportada |

## Alcance de seguridad implementado

- **Credenciales opcionales cifradas:** si alguna integración futura o heredada almacena tokens, se cifran con **Android Keystore (`AES/GCM/NoPadding`)** en `tasascup_secure_credentials.xml`, excluidas de copias de seguridad y transferencias entre dispositivos (`backup_rules.xml` y `data_extraction_rules.xml`).
- **Actualizador interno endurecido:**
  - Solo conexiones **HTTPS** hacia dominios permitidos de GitHub (`api.github.com`, `github.com`, `objects.githubusercontent.com`, `release-assets.githubusercontent.com`) con validación explícita de redirecciones.
  - Verificación obligatoria de tamaño, **SHA-256** (cuando GitHub proporciona el digest o existe un manifiesto histórico válido), validez de archivo APK, `applicationId` (`com.ams.elcambio`), `versionCode` sin downgrades y compatibilidad del **certificado de firma** contra la aplicación instalada antes de abrir el instalador del sistema.
- **Almacenamiento y componentes Android:**
  - `FileProvider` no exportado (`android:exported="false"`) con rutas limitadas a `shared_apk/`, `apk_updates/` y `shared_summary/` en caché interna.
  - Validación de extras de intents externos en `MainActivity`.
  - Ausencia de claves privadas, tokens o cabeceras `Authorization` en el código fuente, logs o artefactos de CI.

## Configuraciones recomendadas para el propietario en GitHub

Estas opciones deben habilitarse manualmente en la configuración del repositorio (no se activan desde el código fuente):

1. Protección de la rama `main` con revisiones y comprobaciones obligatorias de CI (`Lint, Pruebas Unitarias y Debug Build`).
2. Bloqueo de `force push` y borrado en `main` y en los tags `v*`.
3. Configuración del secreto opcional `ANDROID_EXPECTED_CERT_SHA256` con la huella SHA-256 del certificado de publicación Release.
4. Activación de *Secret scanning* y *Dependabot alerts* si están disponibles en el plan de GitHub.

## Reporte de vulnerabilidades

Si detectas una vulnerabilidad de seguridad, evita abrir un issue público con detalles explotables. Comunícalo de forma privada al mantenedor del repositorio `mikel-ams/TasasCUP` indicando versión, pasos de reproducción e impacto estimado.
