package org.autojs.autojs.core.plugin.ai

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.core.accessibility.node.NodeLifecycle
import org.autojs.autojs.core.accessibility.node.default
import org.autojs.autojs.core.accessibility.node.release
import org.autojs.autojs6.BuildConfig
import org.autojs.plugin.ai.common.api.AiCommonLimits
import org.autojs.plugin.ai.common.api.AiDataLocality
import org.autojs.plugin.ai.common.api.AiValidation
import org.autojs.plugin.ai.provider.api.AiProviderCapabilities
import org.autojs.plugin.ai.provider.api.AiProviderLimits
import org.autojs.plugin.ai.provider.api.AiProviderMimeType
import org.autojs.plugin.ai.provider.api.AiTargetInfo
import org.autojs.plugin.ai.provider.api.AiVisionCapabilities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.Closeable
import java.io.FileInputStream
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/** Opt-in positive cross-process evidence for the default-off Android target-list transport. */
class AiProviderTargetListingAndroidConformanceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test
    fun exactComponentTargetListingRevalidatesAndCollectsAllFakeModels() {
        requireConformanceEnvironment()
        val component = AiProviderComponent(FAKE_PACKAGE, FAKE_SERVICE)
        val initial = discoverExact(component)
        val worker = ThreadPoolExecutor(
            1,
            1,
            0L,
            TimeUnit.MILLISECONDS,
            ArrayBlockingQueue(32),
            namedThreadFactory("ai-provider-listing-conformance-control"),
            ThreadPoolExecutor.AbortPolicy(),
        )
        val blocking = ThreadPoolExecutor(
            1,
            1,
            0L,
            TimeUnit.MILLISECONDS,
            ArrayBlockingQueue(16),
            namedThreadFactory("ai-provider-listing-conformance-binder"),
            ThreadPoolExecutor.AbortPolicy(),
        )
        val scheduler = Executors.newSingleThreadScheduledExecutor(
            namedThreadFactory("ai-provider-listing-conformance-deadline"),
        )
        var listingHandle: Closeable = Closeable {}
        try {
            val pinned = runHandshake(initial, worker, blocking, scheduler)
            val outcome = AtomicReference<AiProviderTargetListingRunOutcome>()
            val outcomeCount = AtomicInteger()
            val callbackOnMain = AtomicBoolean(true)
            val terminal = CountDownLatch(1)
            val coordinator = AiProviderTargetListingCoordinator(
                transport = AndroidAiProviderTargetListing(context),
                workerExecutor = worker,
                blockingExecutor = blocking,
                deadlineScheduler = scheduler.asTargetListingDeadlineScheduler(),
                clock = AiProviderTargetListingClock { android.os.SystemClock.elapsedRealtime() },
                owner = AiProviderTargetListingProcessOwner(),
            )
            listingHandle = coordinator.start(
                AiProviderTargetListingRunRequest(
                    snapshot = initial,
                    pinnedProvider = pinned,
                    environment = environment(),
                    hostCapabilities = hostCapabilities(),
                    options = AiProviderTargetListingRunOptions(
                        enabled = true,
                        pageSize = 1,
                        timeoutMillis = LISTING_TIMEOUT_MILLIS,
                    ),
                ),
            ) { value ->
                callbackOnMain.set(Looper.myLooper() == Looper.getMainLooper())
                outcomeCount.incrementAndGet()
                if (outcome.compareAndSet(null, value)) terminal.countDown()
            }

            assertTrue(
                "AI provider target catalog did not terminate",
                terminal.await(OUTCOME_WAIT_MILLIS, TimeUnit.MILLISECONDS),
            )
            val completed = outcome.get() as AiProviderTargetListingRunOutcome.Completed
            assertEquals(pinned, completed.catalog.pinnedProvider)
            assertEquals(FAKE_LISTING_GENERATION, completed.catalog.catalogGeneration)
            assertEquals(FAKE_MODEL_IDS, completed.catalog.targets.map { it.modelId })
            assertFalse("Target-list completion ran on the Android main thread", callbackOnMain.get())
            Thread.sleep(LATE_CALLBACK_SETTLE_MILLIS)
            assertEquals("Target catalog emitted more than one terminal outcome", 1, outcomeCount.get())
            assertTrue(initial.samePackageIdentityAs(discoverExact(component)))
        } finally {
            listingHandle.close()
            worker.shutdownNow()
            blocking.shutdownNow()
            scheduler.shutdownNow()
            worker.awaitTermination(EXECUTOR_SHUTDOWN_WAIT_MILLIS, TimeUnit.MILLISECONDS)
            blocking.awaitTermination(EXECUTOR_SHUTDOWN_WAIT_MILLIS, TimeUnit.MILLISECONDS)
            scheduler.awaitTermination(EXECUTOR_SHUTDOWN_WAIT_MILLIS, TimeUnit.MILLISECONDS)
        }
    }

    /**
     * Read-only real-plugin listing gate. An exact-serial outer transaction owns provisioning and
     * cleanup of the three-model catalog; this method never accesses the plugin's private files,
     * imports a model, stops a package, or performs a process-wide stop-all.
     *
     * Since 3-Stone AI 1.7.0 the public catalog generation is a digest over the merged local and
     * online catalogs and the effective default target, so an outer transaction cannot compute it
     * ahead of time. The frozen generation argument is therefore optional: when it is passed it
     * must match, and in every case two independent exact listings must agree on the generation
     * and on every target.
     */
    @Test
    fun exactRealPluginListsExternallyProvisionedThreeModelCatalogAcrossStablePages() {
        val fixture = requireRealPluginFixture()
        val component = AiProviderComponent(REAL_PLUGIN_PACKAGE, REAL_PLUGIN_SERVICE)
        val first = collectRealPluginCatalog(component)
        fixture.catalogGeneration?.let { expected ->
            assertEquals(expected, first.catalog.catalogGeneration)
        }
        assertEquals(fixture.modelIds, first.catalog.targets.map { it.modelId })
        assertExactTargetsPlannable(first.catalog, first.catalog.targets.map { it.targetId })

        val second = collectRealPluginCatalog(component)
        assertTrue(
            "The real plugin package identity changed between two listings",
            first.packageSnapshot.samePackageIdentityAs(second.packageSnapshot),
        )
        assertEquals(first.catalog.catalogGeneration, second.catalog.catalogGeneration)
        assertEquals(first.catalog.targets, second.catalog.targets)
    }

    /**
     * Opt-in real-plugin default-target gate. An exact-serial outer transaction owns the two-model
     * schema-3 fixture and package cleanup. This method chooses the default target through the
     * "Default target" row of the exported "Models and services" activity, restarts only that
     * plugin package, and separately proves through the public Binder listing that only the
     * default marker moved: the generation changes once for the chosen default, stays stable
     * across the manager-process restart, and every target is otherwise unchanged. It never opens
     * a model session or invokes LiteRT-LM.
     */
    @Test
    fun exactRealPluginDefaultTargetPersistsAcrossManagerProcessRestartAndOnlyMovesBinderDefault() {
        val fixture = requireRealPluginDefaultTargetFixture()
        val component = AiProviderComponent(REAL_PLUGIN_PACKAGE, REAL_PLUGIN_SERVICE)
        val before = collectRealPluginCatalog(component)
        assertEquals(fixture.targetIds, before.catalog.targets.map { it.targetId }.sorted())
        assertEquals(
            "The outer fixture did not make the initial target the Binder default",
            fixture.initialDefaultTargetId,
            before.catalog.defaultTarget?.targetId,
        )
        assertExactTargetsPlannable(before.catalog, fixture.targetIds)
        val initial = before.catalog.requireOnDeviceTarget(fixture.initialDefaultTargetId)
        val chosen = before.catalog.requireOnDeviceTarget(fixture.chosenTargetId)
        assertNotEquals(
            "The two fixture targets must have distinct display names",
            initial.displayName,
            chosen.displayName,
        )
        val texts = loadRealPluginTexts()

        restartRealPluginModelManager()
        awaitRealPluginExactText("the initial default-target summary", texts.localSummary(initial.displayName))
        clickRealPluginRow("the default-target row", texts.defaultTargetTitle, windowMarker = null)
        awaitRealPluginPickerSelection(texts, selected = initial.displayName, unselected = chosen.displayName)
        clickRealPluginRow("the chosen picker row", chosen.displayName, windowMarker = texts.pickerTitle)
        awaitRealPluginExactText("the chosen default-target summary", texts.localSummary(chosen.displayName))

        val afterChoice = collectRealPluginCatalog(component)
        assertTrue(
            "The real plugin package identity changed while choosing the default target",
            before.packageSnapshot.samePackageIdentityAs(afterChoice.packageSnapshot),
        )
        assertEquals(fixture.chosenTargetId, afterChoice.catalog.defaultTarget?.targetId)
        assertNotEquals(
            "Moving the default target must publish a new catalog generation",
            before.catalog.catalogGeneration,
            afterChoice.catalog.catalogGeneration,
        )
        assertEquals(
            "Only the default marker may change when the default target moves",
            before.catalog.targets.withoutDefaultMarker(),
            afterChoice.catalog.targets.withoutDefaultMarker(),
        )

        restartRealPluginModelManager()
        awaitRealPluginExactText("the persisted default-target summary", texts.localSummary(chosen.displayName))
        clickRealPluginRow("the default-target row", texts.defaultTargetTitle, windowMarker = null)
        awaitRealPluginPickerSelection(texts, selected = chosen.displayName, unselected = initial.displayName)
        dismissRealPluginPicker(texts, texts.localSummary(chosen.displayName))

        val afterRestart = collectRealPluginCatalog(component)
        assertTrue(
            "The real plugin package identity changed across the manager restart",
            before.packageSnapshot.samePackageIdentityAs(afterRestart.packageSnapshot),
        )
        assertEquals(fixture.chosenTargetId, afterRestart.catalog.defaultTarget?.targetId)
        assertEquals(afterChoice.catalog.catalogGeneration, afterRestart.catalog.catalogGeneration)
        assertEquals(afterChoice.catalog.targets, afterRestart.catalog.targets)
        assertExactTargetsPlannable(afterRestart.catalog, fixture.targetIds)
    }

    private fun collectRealPluginCatalog(
        component: AiProviderComponent,
    ): RealPluginCatalogObservation {
        val initial = discoverExact(component)
        val worker = ThreadPoolExecutor(
            1,
            1,
            0L,
            TimeUnit.MILLISECONDS,
            ArrayBlockingQueue(32),
            namedThreadFactory("ai-provider-real-catalog-control"),
            ThreadPoolExecutor.AbortPolicy(),
        )
        val blocking = ThreadPoolExecutor(
            1,
            1,
            0L,
            TimeUnit.MILLISECONDS,
            ArrayBlockingQueue(16),
            namedThreadFactory("ai-provider-real-catalog-binder"),
            ThreadPoolExecutor.AbortPolicy(),
        )
        val scheduler = Executors.newSingleThreadScheduledExecutor(
            namedThreadFactory("ai-provider-real-catalog-deadline"),
        )
        var listingHandle: Closeable = Closeable {}
        try {
            val pinned = runHandshake(initial, worker, blocking, scheduler)
            val outcome = AtomicReference<AiProviderTargetListingRunOutcome>()
            val outcomeCount = AtomicInteger()
            val callbackOnMain = AtomicBoolean(true)
            val terminal = CountDownLatch(1)
            val coordinator = AiProviderTargetListingCoordinator(
                transport = AndroidAiProviderTargetListing(context),
                workerExecutor = worker,
                blockingExecutor = blocking,
                deadlineScheduler = scheduler.asTargetListingDeadlineScheduler(),
                clock = AiProviderTargetListingClock { SystemClock.elapsedRealtime() },
                owner = AiProviderTargetListingProcessOwner(),
            )
            listingHandle = coordinator.start(
                AiProviderTargetListingRunRequest(
                    snapshot = initial,
                    pinnedProvider = pinned,
                    environment = environment(),
                    hostCapabilities = hostCapabilities(),
                    options = AiProviderTargetListingRunOptions(
                        enabled = true,
                        pageSize = 1,
                        timeoutMillis = LISTING_TIMEOUT_MILLIS,
                    ),
                ),
            ) { value ->
                callbackOnMain.set(Looper.myLooper() == Looper.getMainLooper())
                outcomeCount.incrementAndGet()
                if (outcome.compareAndSet(null, value)) terminal.countDown()
            }

            assertTrue(
                "Real AI provider target catalog did not terminate",
                terminal.await(OUTCOME_WAIT_MILLIS, TimeUnit.MILLISECONDS),
            )
            val completed = when (val value = outcome.get()) {
                is AiProviderTargetListingRunOutcome.Completed -> value
                else -> throw AssertionError("Real AI provider target catalog did not complete: $value")
            }
            assertEquals(pinned, completed.catalog.pinnedProvider)
            assertFalse("Target-list completion ran on the Android main thread", callbackOnMain.get())
            Thread.sleep(LATE_CALLBACK_SETTLE_MILLIS)
            assertEquals("Real target catalog emitted more than one terminal outcome", 1, outcomeCount.get())
            assertTrue(initial.samePackageIdentityAs(discoverExact(component)))
            return RealPluginCatalogObservation(initial, completed.catalog)
        } finally {
            listingHandle.close()
            worker.shutdownNow()
            blocking.shutdownNow()
            scheduler.shutdownNow()
            worker.awaitTermination(EXECUTOR_SHUTDOWN_WAIT_MILLIS, TimeUnit.MILLISECONDS)
            blocking.awaitTermination(EXECUTOR_SHUTDOWN_WAIT_MILLIS, TimeUnit.MILLISECONDS)
            scheduler.awaitTermination(EXECUTOR_SHUTDOWN_WAIT_MILLIS, TimeUnit.MILLISECONDS)
        }
    }

    private fun assertExactTargetsPlannable(
        catalog: AiProviderTargetCatalog,
        targetIds: List<String>,
    ) {
        targetIds.forEach { targetId ->
            assertTrue(
                "Exact target lookup failed for $targetId",
                catalog.planExact(targetId) is AiProviderExactTargetPlanResult.Planned,
            )
        }
    }

    private fun AiProviderTargetCatalog.requireOnDeviceTarget(targetId: String): AiTargetInfo {
        val target = targets.singleOrNull { it.targetId == targetId }
            ?: throw AssertionError("Target $targetId is missing from the real catalog")
        assertEquals("Target $targetId is not an on-device target", AiDataLocality.ON_DEVICE, target.locality)
        assertTrue("Target $targetId is not available", target.available)
        return target
    }

    private fun List<AiTargetInfo>.withoutDefaultMarker(): List<AiTargetInfo> =
        map { target -> target.copy(isDefault = false) }

    private fun restartRealPluginModelManager() {
        executeShellCommand("am force-stop $REAL_PLUGIN_PACKAGE")
        val output = executeShellCommand(
            "am start -W -n $REAL_PLUGIN_PACKAGE/$REAL_PLUGIN_MANAGER_ACTIVITY",
        )
        assertFalse(
            "Model-manager activity launch failed: $output",
            output.contains("Error:", ignoreCase = true),
        )
        assertTrue(
            "Model-manager activity did not report a successful launch: $output",
            output.contains("Status: ok", ignoreCase = true),
        )
    }

    /** Waits until the active plugin window shows a node whose whole text equals [text]. */
    private fun awaitRealPluginExactText(description: String, text: String) {
        awaitRealPluginWindow(description) { root ->
            if (hasExactText(root, text)) true to "present" else null to "\"$text\" is not shown"
        }
    }

    /**
     * Clicks the nearest clickable ancestor of the single node whose whole text equals [text]. A
     * non-null [windowMarker] must be visible in the same active window, which keeps the picker
     * rows apart from the summary line of the page behind the sheet.
     */
    private fun clickRealPluginRow(description: String, text: String, windowMarker: String?) {
        awaitRealPluginWindow(description) { root ->
            if (windowMarker != null && !hasExactText(root, windowMarker)) {
                return@awaitRealPluginWindow null to "the window marker \"$windowMarker\" is not shown"
            }
            withSingleClickableRow(root, text) { row ->
                when {
                    !row.isEnabled -> null to "the row is disabled"
                    row.performAction(AccessibilityNodeInfo.ACTION_CLICK) -> true to "clicked"
                    else -> null to "the row rejected an accessibility click"
                }
            }
        }
    }

    private fun awaitRealPluginPickerSelection(
        texts: RealPluginTexts,
        selected: String,
        unselected: String,
    ) {
        awaitRealPluginWindow("the default-target picker with \"$selected\" selected") { root ->
            if (!hasExactText(root, texts.pickerTitle)) {
                return@awaitRealPluginWindow null to "the picker title is not shown"
            }
            val selectedState = withSingleClickableRow(root, selected) { row -> row.isSelected to "" }.first
            val unselectedState = withSingleClickableRow(root, unselected) { row -> row.isSelected to "" }.first
            if (selectedState == true && unselectedState == false) {
                true to "matched"
            } else {
                null to "selected row state=$selectedState, other row state=$unselectedState"
            }
        }
    }

    private fun dismissRealPluginPicker(texts: RealPluginTexts, pageText: String) {
        var observation = "no back action was sent"
        repeat(PICKER_DISMISS_BACK_PRESSES) {
            assertTrue(
                "The global back action was rejected",
                instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK),
            )
            val (dismissed, last) = pollRealPluginWindow(PICKER_DISMISS_WAIT_MILLIS) { root ->
                if (!hasExactText(root, texts.pickerTitle) && hasExactText(root, pageText)) {
                    true to "dismissed"
                } else {
                    null to "the picker is still shown"
                }
            }
            if (dismissed == true) return
            observation = last
        }
        throw AssertionError("The default-target picker did not close: $observation")
    }

    private fun <T : Any> awaitRealPluginWindow(
        description: String,
        probe: (AccessibilityNodeInfo) -> Pair<T?, String>,
    ): T {
        val (value, observation) = pollRealPluginWindow(MODEL_MANAGER_UI_WAIT_MILLIS, probe)
        return value ?: throw AssertionError(
            "Timed out after $MODEL_MANAGER_UI_WAIT_MILLIS ms waiting for $description: $observation",
        )
    }

    /** Polls the active window of the real plugin until [probe] yields a value or the time runs out. */
    private fun <T : Any> pollRealPluginWindow(
        timeoutMillis: Long,
        probe: (AccessibilityNodeInfo) -> Pair<T?, String>,
    ): Pair<T?, String> {
        val deadline = SystemClock.elapsedRealtime() + timeoutMillis
        var observation = "no active accessibility root"
        while (SystemClock.elapsedRealtime() < deadline) {
            instrumentation.waitForIdleSync()
            val root = instrumentation.uiAutomation.rootInActiveWindow
            if (root == null) {
                observation = "no active accessibility root"
            } else {
                try {
                    val packageName = root.packageName?.toString()
                    if (packageName != REAL_PLUGIN_PACKAGE) {
                        observation = "the active window belongs to $packageName"
                    } else {
                        val (value, last) = probe(root)
                        if (value != null) return value to last
                        observation = last
                    }
                } finally {
                    NodeLifecycle.default.release(root)
                }
            }
            SystemClock.sleep(MODEL_MANAGER_UI_POLL_MILLIS)
        }
        return null to observation
    }

    private fun exactTextNodes(root: AccessibilityNodeInfo, text: String): List<AccessibilityNodeInfo> {
        val (exact, other) = root.findAccessibilityNodeInfosByText(text).partition { node ->
            node.packageName?.toString() == REAL_PLUGIN_PACKAGE && node.text?.toString() == text
        }
        other.forEach { NodeLifecycle.default.release(it) }
        return exact
    }

    private fun hasExactText(root: AccessibilityNodeInfo, text: String): Boolean {
        val nodes = exactTextNodes(root, text)
        nodes.forEach { NodeLifecycle.default.release(it) }
        return nodes.isNotEmpty()
    }

    /**
     * Runs [action] on the nearest clickable ancestor of the single exact-text node, or reports why
     * no such row exists yet. Every node obtained here is released before returning.
     */
    private fun <T : Any> withSingleClickableRow(
        root: AccessibilityNodeInfo,
        text: String,
        action: (AccessibilityNodeInfo) -> Pair<T?, String>,
    ): Pair<T?, String> {
        val matches = exactTextNodes(root, text)
        val obtained = mutableListOf<AccessibilityNodeInfo>()
        obtained += matches
        try {
            if (matches.size != 1) return null to "found ${matches.size} nodes showing \"$text\""
            var current: AccessibilityNodeInfo? = matches.single()
            var depth = 0
            while (current != null && !current.isClickable && depth < MAXIMUM_ROW_DEPTH) {
                current = current.parent?.also { obtained += it }
                depth++
            }
            if (current == null || !current.isClickable) {
                return null to "no clickable ancestor of \"$text\" within $MAXIMUM_ROW_DEPTH levels"
            }
            return action(current)
        } finally {
            obtained.forEach { NodeLifecycle.default.release(it) }
        }
    }

    @SuppressLint("DiscouragedApi")
    private fun loadRealPluginTexts(): RealPluginTexts {
        val resources = try {
            context.packageManager.getResourcesForApplication(REAL_PLUGIN_PACKAGE)
        } catch (error: PackageManager.NameNotFoundException) {
            throw AssertionError("The real local AI provider is not installed", error)
        }
        fun stringId(name: String): Int {
            val id = resources.getIdentifier(name, "string", REAL_PLUGIN_PACKAGE)
            assertTrue("The real plugin does not define the string resource $name", id != 0)
            return id
        }
        return RealPluginTexts(
            resources = resources,
            defaultTargetTitle = resources.getString(stringId("models_default_target")),
            pickerTitle = resources.getString(stringId("models_default_picker_title")),
            localSummaryFormatId = stringId("models_default_target_format"),
            localLabel = resources.getString(stringId("model_picker_local")),
        )
    }

    private fun requireRealPluginFixture(): RealPluginFixture {
        val arguments = InstrumentationRegistry.getArguments()
        assumeTrue(
            "Real local AI target-list conformance is opt-in; pass -e $ARG_REAL_ENABLED true",
            arguments.getString(ARG_REAL_ENABLED) == "true",
        )
        assertTrue("Real local AI conformance requires API 24 or newer", Build.VERSION.SDK_INT >= 24)
        requireDeclaredSerial(arguments.getString(ARG_REAL_DEVICE_SERIAL), ARG_REAL_DEVICE_SERIAL)

        val expectedModelIds = arguments.getString(ARG_REAL_MODEL_IDS)
            .orEmpty()
            .split(',')
            .map { it.trim() }
        assertEquals(
            "The outer fixture must declare exactly three ordered model IDs through " +
                "-e $ARG_REAL_MODEL_IDS id1,id2,id3",
            REAL_FIXTURE_MODEL_COUNT,
            expectedModelIds.size,
        )
        assertTrue(
            "The outer fixture model IDs must not be empty",
            expectedModelIds.all { it.isNotEmpty() },
        )
        assertEquals(
            "The outer fixture must declare three distinct model IDs",
            expectedModelIds.size,
            expectedModelIds.distinct().size,
        )
        val expectedGeneration = arguments.getString(ARG_REAL_LISTING_GENERATION)
            ?.trim()
            ?.takeIf(String::isNotEmpty)

        requireRealPluginService()
        return RealPluginFixture(expectedModelIds, expectedGeneration)
    }

    private fun requireRealPluginDefaultTargetFixture(): RealPluginDefaultTargetFixture {
        val arguments = InstrumentationRegistry.getArguments()
        assumeTrue(
            "Real local AI default-target conformance is opt-in; pass -e $ARG_REAL_DEFAULT_ENABLED true",
            arguments.getString(ARG_REAL_DEFAULT_ENABLED) == "true",
        )
        assertTrue("Real local AI conformance requires API 24 or newer", Build.VERSION.SDK_INT >= 24)
        requireDeclaredSerial(arguments.getString(ARG_REAL_DEFAULT_DEVICE_SERIAL), ARG_REAL_DEFAULT_DEVICE_SERIAL)

        val initialTargetId = arguments.getString(ARG_REAL_DEFAULT_INITIAL_TARGET_ID).orEmpty().trim()
        val chosenTargetId = arguments.getString(ARG_REAL_DEFAULT_CHOSEN_TARGET_ID).orEmpty().trim()
        assertTrue(
            "Pass the initial default target ID through -e $ARG_REAL_DEFAULT_INITIAL_TARGET_ID",
            AiValidation.TARGET_ID.matches(initialTargetId),
        )
        assertTrue(
            "Pass the target ID to choose through -e $ARG_REAL_DEFAULT_CHOSEN_TARGET_ID",
            AiValidation.TARGET_ID.matches(chosenTargetId),
        )
        assertNotEquals("The initial default and chosen target IDs must differ", initialTargetId, chosenTargetId)

        requireRealPluginService()
        requireRealPluginManagerActivity()
        return RealPluginDefaultTargetFixture(
            initialDefaultTargetId = initialTargetId,
            chosenTargetId = chosenTargetId,
        )
    }

    private fun requireDeclaredSerial(declared: String?, argumentName: String) {
        val expectedSerial = declared.orEmpty().trim()
        assertTrue(
            "Pass the target device ro.serialno value through -e $argumentName",
            expectedSerial.isNotEmpty(),
        )
        val actualSerial = executeShellCommand("getprop ro.serialno").trim().ifEmpty {
            executeShellCommand("getprop ro.boot.serialno").trim()
        }
        assertTrue("The device did not expose a serial property", actualSerial.isNotEmpty())
        assertEquals(
            "Instrumentation is running on a different device than the declared serial",
            expectedSerial,
            actualSerial,
        )
    }

    @Suppress("DEPRECATION")
    private fun requireRealPluginService() {
        val service = try {
            context.packageManager.getServiceInfo(
                ComponentName(REAL_PLUGIN_PACKAGE, REAL_PLUGIN_SERVICE),
                PackageManager.GET_META_DATA or PackageManager.MATCH_DISABLED_COMPONENTS,
            )
        } catch (error: PackageManager.NameNotFoundException) {
            throw AssertionError("The real local AI provider is not installed", error)
        }
        assertEquals(REAL_PLUGIN_PACKAGE, service.packageName)
        assertEquals(REAL_PLUGIN_SERVICE, service.name)
        assertTrue("The real local AI provider application is disabled", service.applicationInfo.enabled)
        assertTrue("The real local AI provider service is disabled", service.enabled)
        assertTrue("The real local AI provider service is not exported", service.exported)
        assertEquals(
            "The real local AI provider and host must use the same signer",
            PackageManager.SIGNATURE_MATCH,
            context.packageManager.checkSignatures(context.packageName, REAL_PLUGIN_PACKAGE),
        )
    }

    @Suppress("DEPRECATION")
    private fun requireRealPluginManagerActivity() {
        val activity = try {
            context.packageManager.getActivityInfo(
                ComponentName(REAL_PLUGIN_PACKAGE, REAL_PLUGIN_MANAGER_ACTIVITY),
                PackageManager.MATCH_DISABLED_COMPONENTS,
            )
        } catch (error: PackageManager.NameNotFoundException) {
            throw AssertionError("The real local AI model manager is not installed", error)
        }
        assertEquals(REAL_PLUGIN_PACKAGE, activity.packageName)
        assertEquals(REAL_PLUGIN_MANAGER_ACTIVITY, activity.name)
        assertTrue("The real local AI model-manager application is disabled", activity.applicationInfo.enabled)
        assertTrue("The real local AI model-manager activity is disabled", activity.enabled)
        assertTrue("The real local AI model-manager activity is not exported", activity.exported)
    }

    private fun executeShellCommand(command: String): String {
        val descriptor = instrumentation.uiAutomation.executeShellCommand(command)
        return descriptor.use { pfd ->
            FileInputStream(pfd.fileDescriptor).bufferedReader().use { reader -> reader.readText() }
        }
    }

    private fun runHandshake(
        initial: AiProviderPackageSnapshot,
        worker: ThreadPoolExecutor,
        blocking: ThreadPoolExecutor,
        scheduler: ScheduledExecutorService,
    ): AiProviderPinnedIdentity {
        val outcome = AtomicReference<AiProviderHandshakeOutcome>()
        val terminal = CountDownLatch(1)
        val coordinator = AiProviderHandshakeCoordinator(
            transport = AndroidAiProviderHandshake(context),
            workerExecutor = worker,
            blockingExecutor = blocking,
            deadlineScheduler = scheduler.asHandshakeDeadlineScheduler(),
            gate = AiProviderHandshakeGate(),
        )
        val handle = coordinator.start(
            AiProviderHandshakeRequest(
                snapshot = initial,
                environment = environment(),
                hostCapabilities = hostCapabilities(),
                options = AiProviderHandshakeOptions(
                    enabled = true,
                    timeoutMillis = HANDSHAKE_TIMEOUT_MILLIS,
                ),
            ),
        ) { value ->
            if (outcome.compareAndSet(null, value)) terminal.countDown()
        }
        try {
            assertTrue(
                "local AI provider metadata handshake did not terminate",
                terminal.await(OUTCOME_WAIT_MILLIS, TimeUnit.MILLISECONDS),
            )
            return (outcome.get() as AiProviderHandshakeOutcome.Selected).pinned
        } finally {
            handle.close()
        }
    }

    private fun requireConformanceEnvironment() {
        assumeTrue(
            "local AI target-list Android conformance is opt-in; pass -e $ARG_ENABLED true",
            InstrumentationRegistry.getArguments().getString(ARG_ENABLED).toBoolean(),
        )
        assertTrue("local AI conformance requires API 24 or newer", Build.VERSION.SDK_INT >= 24)
        assertEquals(
            "local AI fake and host must use the same dedicated debug/test signer",
            PackageManager.SIGNATURE_MATCH,
            context.packageManager.checkSignatures(context.packageName, FAKE_PACKAGE),
        )
    }

    private fun discoverExact(component: AiProviderComponent): AiProviderPackageSnapshot {
        val result = AiProviderDiscoveryPolicy.inspectExact(
            source = AndroidAiProviderDiscovery(context),
            component = component,
            options = AiProviderDiscoveryOptions(enabled = true),
        ) as AiProviderDiscoveryResult.Completed
        return (result.evaluations.single() as AiProviderDiscoveryEvaluation.Discovered).snapshot
    }

    private fun environment() = AiProviderEnvironment(
        hostVersionCode = BuildConfig.VERSION_CODE.toLong(),
        currentAbi = Build.SUPPORTED_ABIS.firstOrNull(),
        releaseBuild = false,
    )

    /**
     * The capabilities the production host declares (`AndroidAiPluginAskRunner.HOST_CAPABILITIES`). A target is
     * admitted only when its capability IDs and limits stay within the negotiated capabilities, so a narrower test
     * declaration rejects real targets that advertise vision or persistent sessions as `TARGET_DESCRIPTOR_MISMATCH`.
     */
    private fun hostCapabilities() = AiProviderCapabilities(
        vision = AiVisionCapabilities(),
        supportsStreaming = true,
        supportsReasoning = true,
        supportsTools = true,
        supportsStructuredJson = true,
        supportsUsage = true,
        maximumMessages = AiProviderLimits.MAX_MESSAGES,
        maximumContentParts = AiProviderLimits.MAX_CONTENT_PARTS,
        maximumToolDefinitions = AiProviderLimits.MAX_TOOL_DEFINITIONS,
        maximumContextBytes = AiProviderLimits.MAX_TOTAL_INPUT_BYTES,
        maximumOutputBytes = AiProviderLimits.MAX_STREAMING_OUTPUT_BYTES,
        maximumToolRounds = AiProviderLimits.MAX_TOOL_ROUNDS,
        maximumOutstandingToolCalls = AiProviderLimits.MAX_OUTSTANDING_TOOL_CALLS,
        maximumRequestDescriptors = AiCommonLimits.MAX_DESCRIPTORS_PER_REQUEST,
        maximumSessionDescriptors = AiCommonLimits.MAX_DESCRIPTORS_PER_SESSION,
        acceptedTextMimeTypes = listOf(AiProviderMimeType.PLAIN, AiProviderMimeType.JSON),
        acceptedSchemaMimeTypes = listOf(AiProviderMimeType.JSON),
        supportsPersistentSessions = true,
    )

    private fun namedThreadFactory(name: String) = java.util.concurrent.ThreadFactory { runnable ->
        Thread(runnable, name).apply { isDaemon = true }
    }

    private fun ScheduledExecutorService.asHandshakeDeadlineScheduler() =
        AiProviderHandshakeDeadlineScheduler { delayMillis, action ->
            val future = schedule(action, delayMillis, TimeUnit.MILLISECONDS)
            Closeable { future.cancel(false) }
        }

    private fun ScheduledExecutorService.asTargetListingDeadlineScheduler() =
        AiProviderTargetListingDeadlineScheduler { delayMillis, action ->
            val future = schedule(action, delayMillis, TimeUnit.MILLISECONDS)
            Closeable { future.cancel(false) }
        }

    private data class RealPluginFixture(
        val modelIds: List<String>,
        val catalogGeneration: String?,
    )

    private data class RealPluginDefaultTargetFixture(
        val initialDefaultTargetId: String,
        val chosenTargetId: String,
    ) {
        val targetIds = listOf(initialDefaultTargetId, chosenTargetId).sorted()
    }

    private data class RealPluginCatalogObservation(
        val packageSnapshot: AiProviderPackageSnapshot,
        val catalog: AiProviderTargetCatalog,
    )

    /** Texts of the real plugin's "Models and services" page, resolved in the device locale. */
    private class RealPluginTexts(
        private val resources: Resources,
        val defaultTargetTitle: String,
        val pickerTitle: String,
        private val localSummaryFormatId: Int,
        private val localLabel: String,
    ) {
        /** The summary line of the "Default target" row for a local target. */
        fun localSummary(displayName: String): String =
            resources.getString(localSummaryFormatId, displayName, localLabel)
    }

    private companion object {
        const val ARG_ENABLED = "autojs.aiProvider.targetListing.conformance.enabled"
        const val ARG_REAL_ENABLED = "autojs.aiProvider.realTargetListing.conformance.enabled"
        const val ARG_REAL_DEVICE_SERIAL = "autojs.aiProvider.realTargetListing.conformance.serial"
        const val ARG_REAL_MODEL_IDS = "autojs.aiProvider.realTargetListing.conformance.modelIds"
        const val ARG_REAL_LISTING_GENERATION =
            "autojs.aiProvider.realTargetListing.conformance.catalogGeneration"
        const val ARG_REAL_DEFAULT_ENABLED = "autojs.aiProvider.realDefaultTarget.conformance.enabled"
        const val ARG_REAL_DEFAULT_DEVICE_SERIAL = "autojs.aiProvider.realDefaultTarget.conformance.serial"
        const val ARG_REAL_DEFAULT_INITIAL_TARGET_ID =
            "autojs.aiProvider.realDefaultTarget.conformance.initialDefaultTargetId"
        const val ARG_REAL_DEFAULT_CHOSEN_TARGET_ID =
            "autojs.aiProvider.realDefaultTarget.conformance.chosenTargetId"
        const val FAKE_PACKAGE = "org.autojs.plugin.ai.provider.fake"
        const val FAKE_SERVICE =
            "org.autojs.plugin.ai.provider.fake.service.FakeAiProviderService"
        const val FAKE_LISTING_GENERATION = "fake-targets-v2"
        const val HANDSHAKE_TIMEOUT_MILLIS = 15_000L
        const val LISTING_TIMEOUT_MILLIS = 20_000L
        const val OUTCOME_WAIT_MILLIS = 30_000L
        const val LATE_CALLBACK_SETTLE_MILLIS = 250L
        const val EXECUTOR_SHUTDOWN_WAIT_MILLIS = 2_000L
        const val MODEL_MANAGER_UI_WAIT_MILLIS = 15_000L
        const val MODEL_MANAGER_UI_POLL_MILLIS = 100L
        const val PICKER_DISMISS_WAIT_MILLIS = 3_000L
        const val PICKER_DISMISS_BACK_PRESSES = 3
        const val MAXIMUM_ROW_DEPTH = 6
        const val REAL_FIXTURE_MODEL_COUNT = 3
        const val REAL_PLUGIN_PACKAGE = "io.github.supermonster003.autojs6.plugin.threestoneai"
        const val REAL_PLUGIN_SERVICE =
            "io.github.supermonster003.autojs6.plugin.threestoneai.provider.ThreeStoneAiProviderService"
        const val REAL_PLUGIN_MANAGER_ACTIVITY =
            "io.github.supermonster003.autojs6.plugin.threestoneai.ModelManagerActivity"
        val FAKE_MODEL_IDS = listOf(
            "fake.echo",
            "fake.stream",
            "fake.reasoning",
            "fake.tools",
            "fake.remote",
            "fake.hybrid",
            "fake.unconfigured",
            // profile:agent-tools, the fake remote Agent target, reuses the tools model.
            "fake.tools",
        )
    }
}
