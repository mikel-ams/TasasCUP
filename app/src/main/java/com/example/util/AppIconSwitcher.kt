package com.example.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Alterna el icono del lanzador de forma segura mediante activity-alias en el manifest
 * sin cerrar ni reiniciar bruscamente la aplicación.
 */
object AppIconSwitcher {
    const val DEFAULT_ALIAS = "com.example.MainActivityDefaultAlias"
    const val GRANATE_ALIAS = "com.example.MainActivityGranateAlias"

    private val lock = Any()

    @Volatile
    private var pendingUseGranateIcon: Boolean? = null

    /**
     * Registra el icono deseado sin modificar los activity-alias mientras la app
     * está en primer plano, evitando que Android cierre o reinicie la sesión activa.
     */
    fun scheduleIconSync(useGranateIcon: Boolean) {
        pendingUseGranateIcon = useGranateIcon
    }

    /**
     * Aplica el cambio de icono pendiente únicamente cuando la app pasa a segundo plano.
     */
    fun applyPendingIconSync(context: Context) {
        val desired = synchronized(lock) {
            val target = pendingUseGranateIcon ?: return
            pendingUseGranateIcon = null
            target
        }
        runCatching {
            syncIcon(context.applicationContext, desired)
        }
    }

    fun syncIcon(context: Context, useGranateIcon: Boolean) {
        val pm = context.packageManager
        val pkg = context.packageName
        val defaultComponent = ComponentName(pkg, DEFAULT_ALIAS)
        val granateComponent = ComponentName(pkg, GRANATE_ALIAS)

        val desiredDefault = if (useGranateIcon) {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }
        val desiredGranate = if (useGranateIcon) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }

        val currentDefault = pm.getComponentEnabledSetting(defaultComponent)
        val currentGranate = pm.getComponentEnabledSetting(granateComponent)

        val defaultAlreadyMatches = currentDefault == desiredDefault ||
            (!useGranateIcon && currentDefault == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
        val granateAlreadyMatches = currentGranate == desiredGranate ||
            (!useGranateIcon && currentGranate == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)

        if (defaultAlreadyMatches && granateAlreadyMatches) return

        // Activa primero el alias destino para evitar que el icono desaparezca durante el cambio.
        if (useGranateIcon) {
            if (currentGranate != desiredGranate) {
                pm.setComponentEnabledSetting(
                    granateComponent,
                    desiredGranate,
                    PackageManager.DONT_KILL_APP
                )
            }
            if (currentDefault != desiredDefault) {
                pm.setComponentEnabledSetting(
                    defaultComponent,
                    desiredDefault,
                    PackageManager.DONT_KILL_APP
                )
            }
        } else {
            if (currentDefault != desiredDefault) {
                pm.setComponentEnabledSetting(
                    defaultComponent,
                    desiredDefault,
                    PackageManager.DONT_KILL_APP
                )
            }
            if (currentGranate != desiredGranate) {
                pm.setComponentEnabledSetting(
                    granateComponent,
                    desiredGranate,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
    }
}
