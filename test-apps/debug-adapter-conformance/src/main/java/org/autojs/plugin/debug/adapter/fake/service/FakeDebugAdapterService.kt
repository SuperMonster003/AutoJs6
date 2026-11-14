package org.autojs.plugin.debug.adapter.fake.service

import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import org.autojs.plugin.common.api.PluginInfo
import org.autojs.plugin.debug.adapter.api.IDebugAdapterCallback
import org.autojs.plugin.debug.adapter.api.IDebugAdapterPlugin
import org.autojs.plugin.debug.adapter.api.IDebugAdapterSession
import org.autojs.plugin.debug.adapter.api.IDebugHostBroker
import org.autojs.plugin.debug.adapter.fake.FakeDebugAdapterFixture
import org.autojs.plugin.debug.adapter.fake.FakeDebugAdapterScenario
import java.util.concurrent.atomic.AtomicReference
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C

/**
 * `IDebugAdapterPlugin` fixture. One service class per scenario; the service refuses to start when its manifest
 * meta-data names another scenario. Only callers whose UID belongs to the AutoJs6 host package are served (no
 * signature check: the host may carry its release signer while this fixture keeps the debug key).
 */
abstract class FakeDebugAdapterService : Service() {

    protected abstract val scenario: FakeDebugAdapterScenario

    private val activeSession = AtomicReference<RemoteFakeDebugAdapterSession?>(null)

    override fun onCreate() {
        super.onCreate()
        verifyManifestScenario()
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        activeSession.getAndSet(null)?.serviceDestroyed()
        super.onDestroy()
    }

    private val binder = object : IDebugAdapterPlugin.Stub() {

        override fun getInfo(): PluginInfo {
            enforceHostCaller()
            return FakeDebugBundles.pluginInfo(scenario)
        }

        override fun getCapabilities(): Bundle {
            enforceHostCaller()
            return FakeDebugBundles.capabilities(scenario)
        }

        override fun openServer(config: Bundle?, broker: IDebugHostBroker?, callback: IDebugAdapterCallback?): IDebugAdapterSession {
            val ownerUid = enforceHostCaller()
            check(scenario != FakeDebugAdapterScenario.WRONG_CONTRACT_VERSION) {
                "${C.ERROR_UNSUPPORTED_CONTRACT}: the host opened a server on a contract version it does not support"
            }
            val (dapPort, relayPort) = FakeDebugBundles.validatedPorts(config)
            requireNotNull(broker) { "${C.ERROR_INVALID_CONFIG}: broker is required" }
            requireNotNull(callback) { "${C.ERROR_INVALID_CONFIG}: callback is required" }
            activeSession.get()?.takeIf { it.isOpen }?.let { throw IllegalStateException("${C.ERROR_ALREADY_OPEN}: one session at a time") }
            val session = RemoteFakeDebugAdapterSession(scenario, ownerUid, dapPort, relayPort, broker, callback) { enforceOwner(it) }
            activeSession.set(session)
            session.start()
            return session
        }
    }

    private fun enforceHostCaller(): Int {
        val uid = Binder.getCallingUid()
        val packages = packageManager.getPackagesForUid(uid)?.toSet().orEmpty()
        if (FakeDebugAdapterFixture.HOST_PACKAGE_NAME !in packages) {
            throw SecurityException("the debug adapter fixture only serves the AutoJs6 host")
        }
        return uid
    }

    private fun enforceOwner(expectedUid: Int) {
        if (Binder.getCallingUid() != expectedUid) throw SecurityException("the session belongs to another caller")
    }

    private fun verifyManifestScenario() {
        val info = packageManager.getServiceInfo(ComponentName(this, javaClass), PackageManager.GET_META_DATA)
        val declared = info.metaData?.getString(FakeDebugAdapterFixture.SCENARIO_META_DATA)
        check(FakeDebugAdapterScenario.of(declared) == scenario) { "manifest scenario $declared does not match ${scenario.key}" }
    }
}

class RelayDebugAdapterService : FakeDebugAdapterService() {
    override val scenario = FakeDebugAdapterScenario.RELAY
}

class WrongContractVersionDebugAdapterService : FakeDebugAdapterService() {
    override val scenario = FakeDebugAdapterScenario.WRONG_CONTRACT_VERSION
}

class DeathDebugAdapterService : FakeDebugAdapterService() {
    override val scenario = FakeDebugAdapterScenario.DEATH
}
