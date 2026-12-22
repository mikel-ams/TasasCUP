package com.example

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.example.util.AppIconSwitcher
import com.example.util.SnowSeasonPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SnowfallAndIconSwitchTest {

    @Test
    fun `isSnowSeason cubre exactamente del 20 de diciembre al 6 de enero`() {
        assertFalse(SnowSeasonPolicy.isSnowSeason(LocalDate.of(2026, 12, 19)))
        assertTrue(SnowSeasonPolicy.isSnowSeason(LocalDate.of(2026, 12, 20)))
        assertTrue(SnowSeasonPolicy.isSnowSeason(LocalDate.of(2026, 12, 25)))
        assertTrue(SnowSeasonPolicy.isSnowSeason(LocalDate.of(2026, 12, 31)))
        assertTrue(SnowSeasonPolicy.isSnowSeason(LocalDate.of(2027, 1, 1)))
        assertTrue(SnowSeasonPolicy.isSnowSeason(LocalDate.of(2027, 1, 6)))
        assertFalse(SnowSeasonPolicy.isSnowSeason(LocalDate.of(2027, 1, 7)))
        assertFalse(SnowSeasonPolicy.isSnowSeason(LocalDate.of(2026, 7, 15)))
    }

    @Test
    fun `shouldShowSnowfall respeta fecha y preferencia del usuario`() {
        assertTrue(SnowSeasonPolicy.shouldShowSnowfall(LocalDate.of(2026, 12, 20), snowfallEnabled = true))
        assertFalse(SnowSeasonPolicy.shouldShowSnowfall(LocalDate.of(2026, 12, 20), snowfallEnabled = false))
        assertFalse(SnowSeasonPolicy.shouldShowSnowfall(LocalDate.of(2027, 1, 7), snowfallEnabled = true))
    }

    @Test
    fun `existen los 8 drawables de copos extraidos del zip`() {
        val ids = listOf(
            R.drawable.snowflake_01,
            R.drawable.snowflake_02,
            R.drawable.snowflake_03,
            R.drawable.snowflake_04,
            R.drawable.snowflake_05,
            R.drawable.snowflake_06,
            R.drawable.snowflake_07,
            R.drawable.snowflake_08
        )
        assertTrue(ids.all { it != 0 })
        assertEquals(8, ids.distinct().size)
    }

    @Test
    fun `scheduleIconSync difiere el cambio hasta applyPendingIconSync`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = context.packageManager
        val defaultAlias = ComponentName(context.packageName, AppIconSwitcher.DEFAULT_ALIAS)
        val granateAlias = ComponentName(context.packageName, AppIconSwitcher.GRANATE_ALIAS)

        // Estado inicial conocido: icono predeterminado activo (DEFAULT o ENABLED)
        AppIconSwitcher.syncIcon(context, useGranateIcon = false)
        val initialDefault = pm.getComponentEnabledSetting(defaultAlias)
        val initialGranate = pm.getComponentEnabledSetting(granateAlias)
        assertTrue(
            initialDefault == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT ||
                initialDefault == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        )
        assertTrue(
            initialGranate == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT ||
                initialGranate == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        )

        // Programar cambio a Granate Pastel NO debe tocar PackageManager todavía
        AppIconSwitcher.scheduleIconSync(useGranateIcon = true)
        assertEquals(initialDefault, pm.getComponentEnabledSetting(defaultAlias))
        assertEquals(initialGranate, pm.getComponentEnabledSetting(granateAlias))

        // Al ir a segundo plano se aplica el cambio pendiente
        AppIconSwitcher.applyPendingIconSync(context)
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            pm.getComponentEnabledSetting(defaultAlias)
        )
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            pm.getComponentEnabledSetting(granateAlias)
        )

        // Si el usuario vuelve a cambiar antes de salir, solo aplica el último estado
        AppIconSwitcher.scheduleIconSync(useGranateIcon = false)
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            pm.getComponentEnabledSetting(defaultAlias)
        )
        AppIconSwitcher.applyPendingIconSync(context)
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            pm.getComponentEnabledSetting(defaultAlias)
        )
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            pm.getComponentEnabledSetting(granateAlias)
        )
    }
}
