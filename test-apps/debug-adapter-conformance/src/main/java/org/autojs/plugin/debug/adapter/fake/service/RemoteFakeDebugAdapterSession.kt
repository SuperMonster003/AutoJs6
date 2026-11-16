package org.autojs.plugin.debug.adapter.fake.service

import android.os.Bundle
import android.os.Process
import android.os.RemoteException
import android.util.Log
import org.autojs.plugin.debug.adapter.api.IDebugAdapterCallback
import org.autojs.plugin.debug.adapter.api.IDebugAdapterSession
import org.autojs.plugin.debug.adapter.api.IDebugHostBroker
import org.autojs.plugin.debug.adapter.api.IDebugHostCallback
import org.autojs.plugin.debug.adapter.api.IDebugHostEventSink
import org.autojs.plugin.debug.adapter.fake.FakeDebugAdapterFixture
import org.autojs.plugin.debug.adapter.fake.FakeDebugAdapterScenario
import org.autojs.plugin.debug.adapter.fake.FakeEventLog
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C

/**
 * One session of the fixture. It opens no socket: `running` carries the configured ports and nothing listens on them.
 * On start it reads the broker info and subscribes to broker events; control frames sent through
 * [sendTunnelFrame] become broker requests whose answers come back through `onTunnelFrame`.
 */
internal class RemoteFakeDebugAdapterSession(
    private val scenario: FakeDebugAdapterScenario,
    private val ownerUid: Int,
    private val dapPort: Int,
    private val relayPort: Int,
    private val broker: IDebugHostBroker,
    private val callback: IDebugAdapterCallback,
    private val enforceOwner: (Int) -> Unit,
) : IDebugAdapterSession.Stub() {

    private val lane: ExecutorService = Executors.newSingleThreadExecutor { Thread(it, "debug-fake-session").apply { isDaemon = true } }
    private val pipeWriters: ExecutorService = Executors.newCachedThreadPool { Thread(it, "debug-fake-pipe").apply { isDaemon = true } }
    private val open = AtomicBoolean(true)
    private val requestIds = AtomicLong()
    private val calls = AtomicInteger()
    private val statusCallbacks = AtomicInteger()
    private val events = FakeEventLog()

    @Volatile
    private var state = C.STATE_STARTING

    @Volatile
    private var startedAt = 0L

    @Volatile
    private var brokerInfo: Bundle? = null

    // The address of the last tunnel open frame (Q137 A); "" when it had none. zh-CN: 最近一个隧道 open 帧的地址 (Q137 A); 没有时为 "".
    @Volatile
    private var tunnelPeerAddress: String? = null

    val isOpen: Boolean get() = open.get()

    private val sink = object : IDebugHostEventSink.Stub() {
        override fun onEvent(event: Bundle?) {
            if (event != null) events.add(FakeDebugBundles.loggedEvent(event))
        }
    }

    fun start() {
        lane.execute {
            brokerInfo = runCatching { broker.getBrokerInfo() }.onFailure { Log.w(TAG, "getBrokerInfo failed", it) }.getOrNull()
            runCatching { broker.subscribe(sink) }.onFailure { Log.w(TAG, "subscribe failed", it) }
            startedAt = System.currentTimeMillis()
            state = C.STATE_RUNNING
            report()
            if (scenario == FakeDebugAdapterScenario.DEATH) {
                Thread.sleep(FakeDebugAdapterFixture.DEATH_DELAY_MS)
                Process.killProcess(Process.myPid())
            }
        }
    }

    override fun getStatus(): Bundle {
        enforceOwner(ownerUid)
        return statusBundle()
    }

    override fun updateConfig(config: Bundle?) {
        enforceOwner(ownerUid)
        FakeDebugBundles.validatedPorts(config)
    }

    override fun sendTunnelFrame(frame: Bundle?) {
        enforceOwner(ownerUid)
        val control = frame ?: return
        if (control.getString(C.KEY_TUNNEL_FRAME_KIND) == C.TUNNEL_FRAME_OPEN) {
            lane.execute {
                tunnelPeerAddress = control.getString(C.KEY_TUNNEL_PEER_ADDRESS).orEmpty()
                report()
            }
            return
        }
        if (!control.containsKey(FakeDebugAdapterFixture.KEY_CALL_ID)) return
        val callId = control.getLong(FakeDebugAdapterFixture.KEY_CALL_ID)
        lane.execute { relay(callId, control) }
    }

    override fun stop(reason: Bundle?) {
        enforceOwner(ownerUid)
        if (!open.get()) return
        lane.execute {
            if (state != C.STATE_STOPPED) {
                state = C.STATE_STOPPED
                report()
            }
        }
    }

    override fun close() {
        enforceOwner(ownerUid)
        shutDown()
    }

    fun serviceDestroyed() = shutDown()

    private fun shutDown() {
        if (!open.compareAndSet(true, false)) return
        runCatching { broker.subscribe(null) }
        state = C.STATE_STOPPED
        lane.shutdown()
        pipeWriters.shutdown()
        runCatching { lane.awaitTermination(1, TimeUnit.SECONDS) }
    }

    private fun relay(callId: Long, frame: Bundle) {
        calls.incrementAndGet()
        val request = try {
            FakeDebugBundles.request(frame, requestIds.incrementAndGet()) { fd, bytes ->
                pipeWriters.execute { runCatching { FakeDebugBundles.writeAll(fd, bytes) }.onFailure { runCatching { fd.close() } } }
            }
        } catch (error: Exception) {
            deliver(Bundle().apply {
                putLong(FakeDebugAdapterFixture.KEY_CALL_ID, callId)
                putBoolean(FakeDebugAdapterFixture.KEY_RESPONSE_OK, false)
                putString(FakeDebugAdapterFixture.KEY_ERROR_CODE, C.DEBUG_ERROR_INVALID_ARGUMENTS)
                putString(FakeDebugAdapterFixture.KEY_ERROR_MESSAGE, error.message)
            })
            return
        }
        try {
            broker.dispatch(request, object : IDebugHostCallback.Stub() {
                override fun onResponse(response: Bundle?) {
                    deliver(runCatching { FakeDebugBundles.answer(callId, response) }.getOrElse { error ->
                        Bundle().apply {
                            putLong(FakeDebugAdapterFixture.KEY_CALL_ID, callId)
                            putBoolean(FakeDebugAdapterFixture.KEY_RESPONSE_OK, false)
                            putString(FakeDebugAdapterFixture.KEY_ERROR_CODE, C.ERROR_INTERNAL)
                            putString(FakeDebugAdapterFixture.KEY_ERROR_MESSAGE, error.message)
                        }
                    })
                }
            })
        } catch (error: RemoteException) {
            Log.w(TAG, "dispatch failed", error)
        } finally {
            // The request's read side was parceled into the call; close the local copy.
            @Suppress("DEPRECATION")
            runCatching { request.getParcelable<android.os.ParcelFileDescriptor>(C.KEY_REQUEST_ARGUMENTS_FD)?.close() }
        }
    }

    private fun deliver(answer: Bundle) {
        try {
            callback.onTunnelFrame(answer)
        } catch (error: RemoteException) {
            Log.w(TAG, "onTunnelFrame failed", error)
        }
    }

    private fun report() {
        statusCallbacks.incrementAndGet()
        try {
            callback.onStatus(statusBundle())
        } catch (error: RemoteException) {
            Log.w(TAG, "onStatus failed", error)
        }
    }

    private fun statusBundle(): Bundle {
        val info = brokerInfo
        return FakeDebugBundles.status(state, dapPort, relayPort, startedAt, info != null).apply {
            putString(FakeDebugAdapterFixture.KEY_SCENARIO, scenario.key)
            putBoolean(FakeDebugAdapterFixture.KEY_BROKER_INFO_RECEIVED, info != null)
            putInt(FakeDebugAdapterFixture.KEY_BROKER_CONTRACT_VERSION, info?.getInt(C.KEY_CONTRACT_VERSION, 0) ?: 0)
            putInt(FakeDebugAdapterFixture.KEY_BROKER_METHOD_COUNT, info?.getStringArray(C.KEY_BROKER_METHODS)?.size ?: 0)
            putStringArray(FakeDebugAdapterFixture.KEY_BROKER_FEATURES, info?.getStringArray(C.KEY_BROKER_FEATURES) ?: emptyArray())
            putInt(FakeDebugAdapterFixture.KEY_EVENT_COUNT, events.count())
            putString(FakeDebugAdapterFixture.KEY_EVENT_LOG_JSON, events.toJson())
            putInt(FakeDebugAdapterFixture.KEY_CALL_COUNT, calls.get())
            putInt(FakeDebugAdapterFixture.KEY_STATUS_CALLBACKS, statusCallbacks.get())
            tunnelPeerAddress?.let { putString(FakeDebugAdapterFixture.KEY_TUNNEL_PEER_ADDRESS, it) }
        }
    }

    private companion object {
        const val TAG = "DebugAdapterFake"
    }
}
