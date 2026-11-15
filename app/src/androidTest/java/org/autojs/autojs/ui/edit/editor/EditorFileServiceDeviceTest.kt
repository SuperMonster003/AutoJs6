package org.autojs.autojs.ui.edit.editor

import android.net.Uri
import android.os.Build
import android.os.Environment
import android.system.Os
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.ui.edit.editor.service.EditorFileService
import org.autojs.autojs.ui.edit.editor.service.EditorVersionHistoryService
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.lang.reflect.InvocationTargetException
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Real storage coverage, including Android 7's fixed permissions and lack of hard links. */
@RunWith(AndroidJUnit4::class)
class EditorFileServiceDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val roots = mutableListOf<File>()
    private lateinit var service: EditorFileService

    @Before
    fun setUp() {
        instrumentation.runOnMainSync {
            service = EditorFileService(
                context = context,
                hostView = View(context),
                versionHistoryService = EditorVersionHistoryService(context, { error("No editor needed") }, {}, {}, {}),
                editorSessionIdProvider = { "file-service-device-test" },
                onSaveAsSucceeded = { true },
                onSaveAsInProgressChanged = {},
            )
        }
    }

    @After
    fun tearDown() {
        if (::service.isInitialized) service.destroy()
        roots.forEach { root ->
            check(root.name.startsWith("autojs6-save-test-"))
            // Remove symlinks without following them during recursive test-fixture cleanup.
            root.listFiles().orEmpty().filter { it.name == "link.js" }.forEach { Os.remove(it.path) }
            check(root.deleteRecursively())
        }
    }

    @Test
    fun savesAnExternalScriptRepeatedlyWithoutChangingItsEffectivePermissions() {
        val root = fixture(external = true)
        val target = File(root, "多唤醒词.js").apply { writeText("original") }
        val mode = Os.stat(target.path).st_mode
        val first = "let wake = '你好';\n".toByteArray()
        atomicSave(target, first)
        assertArrayEquals(first, target.readBytes())
        val second = "const cb = () => '😀';\n".toByteArray()
        atomicSave(target, second)
        assertArrayEquals(second, target.readBytes())
        assertEquals(mode, Os.stat(target.path).st_mode)
        assertEquals(listOf(target.name), root.list()!!.toList())
    }

    @Test
    fun savesAPrivateScriptAndPreservesNonDefaultPermissions() {
        val target = File(fixture(), "private.js").apply { writeText("original") }
        Os.chmod(target.path, 0x1A0) // 0640, unlike the staging file's 0600.
        atomicSave(target, "updated".toByteArray())
        assertEquals("updated", target.readText())
        assertEquals(0x1A0, Os.stat(target.path).st_mode and 0xFFF)
    }

    @Test
    fun refusesToReplaceAnOriginalChangedOutsideTheEditor() {
        val root = fixture(external = true)
        val target = File(root, "conflict.js").apply { writeText("external edit") }
        val bytes = "editor edit".toByteArray()
        expectIoFailure {
            invoke("writeFileUriAtomically", Uri.fromFile(target), bytes, hash("old".toByteArray()), hash(bytes))
        }
        assertEquals("external edit", target.readText())
        assertEquals(listOf(target.name), root.list()!!.toList())
    }

    @Test
    fun failedStagingVerificationKeepsTheOriginalIntact() {
        val root = fixture(external = true)
        val target = File(root, "original.js").apply { writeText("original") }
        expectIoFailure {
            invoke("writeFileUriAtomically", Uri.fromFile(target), "new".toByteArray(), hash(target.readBytes()), hash(byteArrayOf()))
        }
        assertEquals("original", target.readText())
        assertEquals(listOf(target.name), root.list()!!.toList())
    }

    @Test
    fun saveAsOnExternalStorageSkipsExistingFilesAndDirectoriesAndPreservesBom() {
        val root = fixture(external = true)
        val original = File(root, "多唤醒词.js").apply { writeText("keep original") }
        assertTrue(File(root, "多唤醒词 (1).js").mkdir())
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "const wake = '😀';\n".toByteArray()
        val saved = saveAs(root, "多唤醒词", bytes)
        assertEquals("多唤醒词 (2).js", saved.name)
        assertArrayEquals(bytes, saved.readBytes())
        assertEquals("keep original", original.readText())
        assertFalse(root.list()!!.any { it.startsWith(".autojs6-save-") })
    }

    @Test
    fun saveAsSupportsEmptyFilesOnExternalStorage() {
        val saved = saveAs(fixture(external = true), "空脚本", byteArrayOf())
        assertTrue(saved.isFile)
        assertEquals(0L, saved.length())
    }

    @Test
    fun saveAsAlsoWorksOnPrivateStorage() {
        val root = fixture()
        val bytes = "private script".toByteArray()
        val saved = saveAs(root, "private", bytes)
        assertArrayEquals(bytes, saved.readBytes())
        assertEquals(listOf(saved.name), root.list()!!.toList())
    }

    @Test
    fun exclusiveCopyRefusesExistingFilesDirectoriesAndDanglingSymlinks() {
        val root = fixture()
        val staged = File(root, "staged").apply { writeText("new") }
        val existing = File(root, "existing.js").apply { writeText("keep") }
        val directory = File(root, "directory.js").apply { check(mkdir()) }
        val missing = File(root, "missing.js")
        val link = File(root, "link.js")
        Os.symlink(missing.path, link.path)
        listOf(existing, directory, link).forEach { target ->
            assertNull(invoke("copyNewSaveAsTarget", staged, target))
        }
        assertEquals("keep", existing.readText())
        assertTrue(directory.isDirectory)
        assertEquals(missing.path, Os.readlink(link.path))
        assertFalse(missing.exists())
    }

    @Test
    fun exclusiveCopyReportsTheNewInodeAndWritesAllBytes() {
        val root = fixture(external = true)
        val bytes = ByteArray(256 * 1024 + 17) { (it % 251).toByte() }
        val staged = File(root, "staged").apply { writeBytes(bytes) }
        val target = File(root, "copy.js")
        val identity = invoke("copyNewSaveAsTarget", staged, target)
        assertNotNull(identity)
        assertEquals(invoke("regularFileIdentityOrNull", target), identity)
        assertArrayEquals(bytes, target.readBytes())
        assertArrayEquals(bytes, staged.readBytes())
    }

    @Test
    fun competingExclusiveCopiesNeverOverwriteTheWinner() {
        val root = fixture(external = true)
        val sources = listOf("first", "second").map { name ->
            File(root, name).apply { writeText(name.repeat(8192)) }
        }
        val target = File(root, "race.js")
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val futures = sources.map { source ->
                executor.submit(Callable {
                    check(start.await(10, TimeUnit.SECONDS))
                    invoke("copyNewSaveAsTarget", source, target) != null
                })
            }
            start.countDown()
            val results = futures.map { it.get(15, TimeUnit.SECONDS) }
            assertEquals(1, results.count { it })
            assertArrayEquals(sources[results.indexOf(true)].readBytes(), target.readBytes())
        } finally {
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS))
        }
    }

    @Test
    fun publicationNeverReportsSuccessForUnexpectedBytes() {
        val root = fixture(external = true)
        val staged = File(root, "staged").apply { writeText("different bytes") }
        val target = File(root, "unverified.js")
        expectIoFailure {
            invoke("materializeNewSaveAsTarget", staged, target, hash("expected bytes".toByteArray()))
        }
    }

    @Test
    fun publicationDoesNotFollowAnExistingDanglingSymlink() {
        val root = fixture()
        val staged = File(root, "staged").apply { writeText("new") }
        val missing = File(root, "missing.js")
        val link = File(root, "link.js")
        Os.symlink(missing.path, link.path)
        assertEquals(false, invoke("materializeNewSaveAsTarget", staged, link, hash(staged.readBytes())))
        assertEquals(missing.path, Os.readlink(link.path))
        assertFalse(missing.exists())
    }

    private fun fixture(external: Boolean = false): File {
        val parent = if (!external) context.cacheDir else if (Build.VERSION.SDK_INT < 29) {
            Environment.getExternalStorageDirectory()
        } else {
            checkNotNull(context.getExternalFilesDir(null))
        }
        return File(parent, "autojs6-save-test-${UUID.randomUUID()}").also {
            check(it.mkdir())
            roots += it
        }
    }

    private fun atomicSave(target: File, bytes: ByteArray) {
        invoke("writeFileUriAtomically", Uri.fromFile(target), bytes, hash(target.readBytes()), hash(bytes))
    }

    private fun saveAs(root: File, name: String, bytes: ByteArray): File =
        invoke("writeSaveAsFileSafely", root, name, "js", bytes) as File

    private fun hash(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun invoke(name: String, vararg args: Any): Any? {
        val method = EditorFileService::class.java.declaredMethods.single { it.name == name }
        method.isAccessible = true
        return try {
            method.invoke(service, *args)
        } catch (error: InvocationTargetException) {
            throw error.targetException
        }
    }

    private fun expectIoFailure(action: () -> Unit) {
        val error = runCatching(action).exceptionOrNull()
        assertTrue("Expected IOException, got $error", error is IOException)
    }
}
