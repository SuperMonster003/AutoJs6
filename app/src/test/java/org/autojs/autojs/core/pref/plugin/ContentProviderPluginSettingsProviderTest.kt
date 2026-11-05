package org.autojs.autojs.core.pref.plugin

import org.autojs.autojs.core.pref.PluginSettingsProvider
import org.autojs.autojs.core.pref.SettingsRegistry
import org.autojs.autojs.core.pref.plugin.PluginSettingsTransferClientTest.Companion.HOST
import org.autojs.autojs.core.pref.plugin.PluginSettingsTransferClientTest.Companion.PLUGIN
import org.autojs.autojs.core.pref.plugin.PluginSettingsTransferClientTest.Companion.envelope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract

/**
 * [ContentProviderPluginSettingsProvider] as the [PluginSettingsProvider] of a discovered plugin (docs/settings/ROADMAP.md
 * T25), and the injectable source of [SettingsRegistry.pluginSettingsProviders].
 */
class ContentProviderPluginSettingsProviderTest {

    private val calls = mutableListOf<Pair<String, Map<String, Any>>>()

    /** A plugin that keeps one settings document, like a provider over `PluginSettingsTransferProvider`. */
    private fun pluginLike(error: String? = null): PluginSettingsTransferClient.Transport {
        var stored = envelope(entries = 1)
        return PluginSettingsTransferClient.Transport { packageName, method, extras ->
            calls.add(method to extras)
            assertEquals(PLUGIN, packageName)
            when {
                error != null -> mapOf(Contract.KEY_ERROR to error)
                method == Contract.METHOD_EXPORT_SETTINGS -> mapOf(Contract.KEY_PAYLOAD to stored, Contract.KEY_ENTRIES to 1, Contract.KEY_SENSITIVE to true)
                method == Contract.METHOD_IMPORT_SETTINGS -> {
                    stored = extras[Contract.KEY_PAYLOAD] as String
                    mapOf(Contract.KEY_WRITTEN to 1, Contract.KEY_SKIPPED to 2, Contract.KEY_RESTART_NEEDED to true)
                }
                else -> null
            }
        }
    }

    private fun provider(transport: PluginSettingsTransferClient.Transport) =
        ContentProviderPluginSettingsProvider(PluginSettingsDiscovery.Plugin(PLUGIN, "Sample", 1), PluginSettingsTransferClient(transport, HOST))

    @After
    fun resetRegistry() {
        SettingsRegistry.resetPluginSettingsProviders()
    }

    @Test
    fun exportAndImportGoThroughTheClient() {
        val provider = provider(pluginLike())
        assertEquals(PLUGIN, provider.packageName)
        assertEquals("Sample", provider.label)

        val exported = provider.exportSettings()
        assertEquals(PluginSettingsProvider.Exported(envelope(entries = 1), 1, true), exported)
        assertEquals(Contract.PURPOSE_EXPORT, calls.last().second[Contract.KEY_PURPOSE])
        provider.exportSettings(Contract.PURPOSE_BACKUP)
        assertEquals(Contract.PURPOSE_BACKUP, calls.last().second[Contract.KEY_PURPOSE])

        val other = envelope(entries = 3)
        assertEquals(PluginSettingsProvider.Imported(1, 2, true), provider.importSettings(other))
        assertEquals(Contract.PURPOSE_IMPORT, calls.last().second[Contract.KEY_PURPOSE])
        provider.importSettings(other, Contract.PURPOSE_UNDO)
        assertEquals(Contract.PURPOSE_UNDO, calls.last().second[Contract.KEY_PURPOSE])
        assertEquals(other, provider.exportSettings().text)
    }

    @Test
    fun failuresAreIOExceptionsWithTheCode() {
        val provider = provider(pluginLike(error = Contract.ERROR_BUSY))
        val failure = assertThrows(IOException::class.java) { provider.importSettings(envelope()) }
        assertTrue(failure is PluginSettingsTransferIOException)
        assertEquals(Contract.ERROR_BUSY, (failure as PluginSettingsTransferIOException).code)
        assertEquals(PluginSettingsTransferIOException.Reason.BUSY, failure.reason)
    }

    @Test
    fun existingProvidersKeepCompiling() {
        // Providers written for the first phase: two-argument results, no label, no purpose.
        val legacy = object : PluginSettingsProvider {
            override val packageName = PLUGIN
            override fun exportSettings() = PluginSettingsProvider.Exported("{}", 0)
            override fun importSettings(text: String) = PluginSettingsProvider.Imported(0, 0)
        }
        assertEquals(PLUGIN, legacy.label)
        assertEquals(PluginSettingsProvider.Exported("{}", 0, sensitive = false), legacy.exportSettings(Contract.PURPOSE_BACKUP))
        assertEquals(false, legacy.importSettings("{}").restartNeeded)
        assertEquals(PluginSettingsProvider.Imported(0, 0), legacy.importSettings("{}", Contract.PURPOSE_UNDO))
    }

    @Test
    fun theRegistryDiscoversNothingWithoutAnApplicationContext() {
        assertEquals(emptyList<PluginSettingsProvider>(), SettingsRegistry.pluginSettingsProviders)
        assertNull(SettingsRegistry.pluginSettingsProvider(PLUGIN))
        assertEquals(emptyList<PluginSettingsProvider>(), ContentProviderPluginSettingsProvider.AndroidSource.providers())
    }

    @Test
    fun testsInstallTheirOwnSource() {
        val provider = provider(pluginLike())
        var reads = 0
        SettingsRegistry.installPluginSettingsProviders(object : PluginSettingsProvider.Source {
            override fun providers(): List<PluginSettingsProvider> = listOf(provider).also { reads++ }
        })
        assertEquals(listOf(provider), SettingsRegistry.pluginSettingsProviders)
        // Discovered on each read.
        SettingsRegistry.pluginSettingsProviders
        assertEquals(2, reads)
        assertSame(provider, SettingsRegistry.pluginSettingsProvider(PLUGIN))
        assertNull(SettingsRegistry.pluginSettingsProvider("org.autojs.plugin.absent"))

        SettingsRegistry.resetPluginSettingsProviders()
        assertEquals(emptyList<PluginSettingsProvider>(), SettingsRegistry.pluginSettingsProviders)
    }
}
