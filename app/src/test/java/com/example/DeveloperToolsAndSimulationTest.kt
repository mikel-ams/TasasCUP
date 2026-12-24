package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.source.GitHubReleaseDataSource
import com.example.data.repository.AppUpdateManager
import com.example.domain.model.AppUpdateState
import com.example.domain.model.SemVer
import com.example.domain.model.UpdateChannel
import com.example.ui.viewmodel.AppUpdateViewModel
import com.example.ui.viewmodel.UpdateSimulationFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DeveloperToolsAndSimulationTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var context: Context

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("tasascup_developer_tools", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun nextVersion_increments_patch_and_handles_prefixes_or_invalid_strings() {
        assertEquals(SemVer(1, 0, 1), UpdateSimulationFactory.nextVersion("1.0.0"))
        assertEquals(SemVer(1, 2, 4), UpdateSimulationFactory.nextVersion("v1.2.3"))
        assertEquals(SemVer(1, 0, 1), UpdateSimulationFactory.nextVersion("1.0.0-beta.2"))
        assertEquals(SemVer(1, 0, 1), UpdateSimulationFactory.nextVersion("invalid"))
    }

    @Test
    fun buildSimulatedRelease_is_non_downloadable_and_contains_markdown_changelog() {
        val release = UpdateSimulationFactory.buildSimulatedRelease(
            currentVersionName = "1.0.0",
            currentVersionCode = 1L
        )
        assertEquals("v1.0.1", release.tagName)
        assertEquals(SemVer(1, 0, 1), release.version)
        assertEquals(2L, release.versionCode)
        assertEquals(UpdateChannel.STABLE, release.channel)
        assertFalse(release.isPrerelease)
        assertNull(release.apkAsset)
        assertEquals("", release.htmlUrl)
        assertTrue(release.body.contains("### Añadido"))
        assertTrue(release.body.contains("**"))
        assertFalse(release.body.contains("Developer Tools", ignoreCase = true))
    }

    @Test
    fun viewModel_unlock_simulate_and_disable_manage_state_safely() = runTest(testDispatcher) {
        val dataSource = GitHubReleaseDataSource(
            okHttpClient = OkHttpClient(),
            json = Json { ignoreUnknownKeys = true }
        )
        val manager = AppUpdateManager(
            context = context,
            releaseDataSource = dataSource,
            currentVersionProvider = { "1.0.0" },
            currentVersionCodeProvider = { 1L },
            ioDispatcher = testDispatcher
        )
        val vm = AppUpdateViewModel(context = context, updateManager = manager)
        advanceUntilIdle()

        assertFalse(vm.developerToolsEnabled.value)
        assertFalse(vm.isSimulatingUpdate.value)

        // Bloqueado: no permite activar simulación si Developer Tools está desactivado
        vm.setSimulatedUpdateEnabled(true)
        advanceUntilIdle()
        assertFalse(vm.isSimulatingUpdate.value)
        assertEquals(AppUpdateState.Idle, vm.uiState.value)

        // Desbloquear y persistir
        vm.unlockDeveloperTools()
        advanceUntilIdle()
        assertTrue(vm.developerToolsEnabled.value)

        // Activar simulación: emite UpdateAvailable sin archivo descargable
        vm.setSimulatedUpdateEnabled(true)
        advanceUntilIdle()
        assertTrue(vm.isSimulatingUpdate.value)
        val simulatedState = vm.uiState.value as AppUpdateState.UpdateAvailable
        assertNull(simulatedState.release.apkAsset)
        assertEquals("", simulatedState.release.htmlUrl)

        // Ocultar modal y volver a mostrar
        vm.dismissUpdateModalForSession(simulatedState.release)
        assertEquals(vm.releaseSessionKey(simulatedState.release), vm.dismissedReleaseKey.value)
        vm.showUpdateModal()
        assertNull(vm.dismissedReleaseKey.value)

        // downloadUpdate() es seguro (no-op) mientras la simulación está activa
        vm.downloadUpdate()
        advanceUntilIdle()
        assertTrue(vm.uiState.value is AppUpdateState.UpdateAvailable)

        // Desactivar Developer Tools limpia simulación y persiste false
        vm.disableDeveloperTools()
        advanceUntilIdle()
        assertFalse(vm.developerToolsEnabled.value)
        assertFalse(vm.isSimulatingUpdate.value)
        assertEquals(AppUpdateState.Idle, vm.uiState.value)

        val reloadedVm = AppUpdateViewModel(context = context, updateManager = manager)
        advanceUntilIdle()
        assertFalse(reloadedVm.developerToolsEnabled.value)
    }
}
