# Debug adapter conformance test app

This Android application is a test-only Binder conformance fixture for the debug adapter contract V1 (`plugin-api/debug-adapter-api`). It is not a production plugin, a host fallback, or source shared with the independent `AutoJs6-Plugin-Three-Probe-Debugger` project.

The fixture keeps a distinct fake package (`org.autojs.plugin.debug.adapter.fake`) and deterministic services. It opens no socket: the `running` status carries the configured DAP and relay ports and nothing listens on them. Every session reads the host broker info and subscribes to broker events on start. Control frames the host test sends with `IDebugAdapterSession.sendTunnelFrame` become broker requests, and the answers come back through `IDebugAdapterCallback.onTunnelFrame`, so a passing run proves `openServer -> dispatch -> onResponse` and `subscribe -> onEvent` against the real `DebugHostBroker` and debug core.

## Scenarios and components

One service per scenario, selected by the `org.autojs.plugin.debug.adapter.fake.SCENARIO` meta-data of the component; each service checks on creation that its compiled scenario matches its manifest entry. All services answer the contract action `org.autojs.plugin.DEBUG_ADAPTER` with category `debug-adapter`, are exported, and require `org.autojs.permission.PLUGIN`. There is no INFO provider: the host test binds the components directly.

| Scenario | Component | Process | Behaviour |
| --- | --- | --- | --- |
| `relay` | `RelayDebugAdapterService` | `:debug_adapter` | Valid metadata (contract version 1, `requiresHostVersion` 6641, engines `rhino`), one `onStatus(running)` after the broker info and subscription, relays every control frame to `IDebugHostBroker.dispatch`, logs every broker event, one `onStatus(stopped)` after `stop()` |
| `wrong-contract-version` | `WrongContractVersionDebugAdapterService` | `:debug_adapter` | `debugAdapterContractVersion` is one above the newest version the host supports; `openServer` throws `IllegalStateException("unsupported_contract: ...")` if a host calls it anyway |
| `death` | `DeathDebugAdapterService` | `:debug_adapter_mortal` | Reports `running`, then kills its own process 400 ms later while the host still holds the session; no `stopped` callback ever arrives |

The fixture serves one session at a time (`already_open` otherwise), validates the config bundle's contract version and ports (`invalid_config`, the DAP and relay ports must differ), and refuses callers whose UID does not belong to the `org.autojs.autojs6` package. It does not compare signatures, because the host under test may carry its release signer while this fixture keeps the default debug key.

## Control frames

The host test drives the broker through the relay scenario with these fixture-only keys. They are test vocabulary, not contract keys.

| Direction | Key | Type | Meaning |
| --- | --- | --- | --- |
| host -> fixture | `fakeCallId` | Long | Correlates the answer; frames without it are ignored |
| host -> fixture | `fakeCallMethod` | String | Broker method, for example `target.launch` |
| host -> fixture | `fakeCallArgumentsJson` | String | Method arguments as JSON |
| host -> fixture | `fakeCallSessionId` | Int | Broker session id (default 1) |
| host -> fixture | `fakeCallUsePipe` | Boolean | Send the arguments through `KEY_REQUEST_ARGUMENTS_FD` instead of inline JSON |
| fixture -> host | `fakeResponseOk` | Boolean | `KEY_RESPONSE_OK` of the broker answer |
| fixture -> host | `fakeResponseJson` | String | Result JSON; a piped result is read to the end first |
| fixture -> host | `fakeResponseViaPipe` | Boolean | The broker answered through `KEY_RESPONSE_RESULT_FD` |
| fixture -> host | `fakeErrorCode` / `fakeErrorMessage` | String | Error of a failed answer |

## Fixture-only status keys

Every status bundle also carries what the session observed:

| Key | Type | Meaning |
| --- | --- | --- |
| `fakeScenario` | String | The scenario meta-data value |
| `fakeBrokerInfoReceived` | Boolean | `getBrokerInfo()` answered (also mirrored into `statusHostAvailable`) |
| `fakeBrokerContractVersion` | Int | `KEY_CONTRACT_VERSION` of the broker info |
| `fakeBrokerMethodCount` | Int | Size of `KEY_BROKER_METHODS` |
| `fakeEventCount` | Int | Broker events received so far |
| `fakeEventLogJson` | String | `{"total":n,"events":[{"type","session","sequence","target","dropped","body"}]}` with the newest 256 events; bodies longer than 4096 characters are cut and quoted |
| `fakeCallCount` | Int | Control frames relayed so far |
| `fakeStatusCallbacks` | Int | `onStatus` calls delivered so far |

## Host-side test

`app/src/androidTestApp/java/org/autojs/autojs/core/plugin/debug/DebugAdapterAndroidConformanceTest.kt` binds each component directly (the strict `DebugAdapterPluginHost` pins the production package and must keep the fixture invisible) and drives the real `DebugAdapterSessionController`, the `DebugHostBroker` and the debug core: a round trip launch -> breakpoint -> stopped -> variables -> continue -> exited, an fd-argument call, a data breakpoint round trip (`breakpoints.dataInfo`, `breakpoints.setData`, a stop with reason `data_breakpoint`), the wrong contract version and the plugin death with its rebind. It is opt-in:

```
adb shell am instrument -w -r -e class org.autojs.autojs.core.plugin.debug.DebugAdapterAndroidConformanceTest \
    -e autojs.debugAdapter.conformance.enabled true \
    org.autojs.autojs6.test/androidx.test.runner.AndroidJUnitRunner
```

Install the fixture with `adb install -r -t` before the run. Only a debug variant is available. The manifest sets `android:testOnly="true"`, and the app uses the Android default debug/test signing key. Never copy, reference, or use a production signing key for this fixture.
