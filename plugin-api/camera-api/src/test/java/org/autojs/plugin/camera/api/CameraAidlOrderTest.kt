package org.autojs.plugin.camera.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Freezes the transaction order of contract version 1 (3-Prism Camera roadmap D23): Binder transaction codes follow
 * the declaration order, so a reordered or inserted method silently breaks every installed plugin. New methods go to
 * the end of their interface; the interface-level and method-level oneway flags never change.
 *
 * zh-CN: 冻结契约版本 1 的事务顺序 (3-Prism Camera 路线图 D23): Binder 事务码按声明顺序分配, 调整顺序或插入方法会悄悄破坏所有已安装的插件.
 * 新方法只能追加到接口末尾; 接口级与方法级 oneway 标记不变.
 */
class CameraAidlOrderTest {

    @Test
    fun declaredMethodsKeepTheirFrozenOrderAndOnewayFlags() {
        val directory = locateAidlSourceDirectory()
        val actualFileNames = Files.list(directory).use { paths ->
            paths
                .filter { path -> Files.isRegularFile(path) && path.fileName.toString().endsWith(".aidl") }
                .map { path -> path.fileName.toString() }
                .sorted()
                .toList()
        }
        assertEquals(FROZEN.keys.sorted(), actualFileNames)

        FROZEN.forEach { (fileName, expected) ->
            val source = directory.resolve(fileName).toFile().readText(StandardCharsets.UTF_8)
            val declaration = parse(source)
            assertEquals("oneway flag of $fileName", expected.oneway, declaration.oneway)
            assertEquals("method order of $fileName", expected.methods, declaration.methods)
        }
    }

    @Test
    fun pluginEntryStartsWithGetInfo() {
        // The generic plugin discovery reads getInfo through transaction code 1 of every plugin family.
        assertEquals("PluginInfo getInfo()", FROZEN.getValue("ICameraPlugin.aidl").methods.first())
    }

    private fun parse(source: String): Declaration {
        val withoutComments = source
            .replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("//.*"), "")
        val body = withoutComments.substringAfter("{").substringBeforeLast("}")
        val methods = body.split(';')
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }
        val oneway = Regex("\\boneway\\s+interface\\b").containsMatchIn(withoutComments)
        return Declaration(oneway, methods)
    }

    private fun locateAidlSourceDirectory(): Path {
        val candidates = listOf(
            Paths.get("src", "main", "aidl").resolve(AIDL_PACKAGE_PATH),
            Paths.get("plugin-api", "camera-api", "src", "main", "aidl").resolve(AIDL_PACKAGE_PATH),
        ).map(Path::toAbsolutePath).map(Path::normalize)
        val directory = candidates.firstOrNull(Files::isDirectory)
        assertTrue("camera AIDL source directory was not found in $candidates", directory != null)
        return checkNotNull(directory)
    }

    private data class Declaration(val oneway: Boolean, val methods: List<String>)

    private companion object {
        val AIDL_PACKAGE_PATH: Path = Paths.get("org", "autojs", "plugin", "camera", "api")

        val FROZEN = linkedMapOf(
            "ICameraPlugin.aidl" to Declaration(
                oneway = false,
                methods = listOf(
                    "PluginInfo getInfo()",
                    "Bundle getCapabilities()",
                    "Bundle listCameras()",
                    "Bundle openSession(in Bundle request, in ICameraSessionCallback callback)",
                    "Bundle openCaptureUi(in Bundle request, in ICameraCaptureCallback callback)",
                    "Bundle requestPermission(in Bundle request)",
                ),
            ),
            "ICameraSession.aidl" to Declaration(
                oneway = false,
                methods = listOf(
                    "Bundle startPreview(in Surface surface, in Bundle options)",
                    "Bundle stopPreview()",
                    "Bundle startAnalysis(in Bundle options, in ICameraFrameCallback callback)",
                    "Bundle stopAnalysis()",
                    "oneway void releaseFrame(int bufferIndex, long seq)",
                    "Bundle capture(in Bundle options, in ICameraCaptureCallback callback)",
                    "Bundle setTorch(boolean enabled)",
                    "Bundle setFlashMode(String mode)",
                    "Bundle setZoom(in Bundle request)",
                    "Bundle setExposure(int index)",
                    "Bundle focusAt(in Bundle request)",
                    "Bundle getState()",
                    "Bundle close()",
                ),
            ),
            "ICameraFrameCallback.aidl" to Declaration(
                oneway = true,
                methods = listOf(
                    "void onFrame(in Bundle frame)",
                    "void onDropped(in Bundle info)",
                ),
            ),
            "ICameraCaptureCallback.aidl" to Declaration(
                oneway = true,
                methods = listOf(
                    "void onCaptured(in ParcelFileDescriptor jpeg, in Bundle meta)",
                    "void onError(in Bundle error)",
                ),
            ),
            "ICameraSessionCallback.aidl" to Declaration(
                oneway = true,
                methods = listOf(
                    "void onStateChanged(in Bundle state)",
                    "void onError(in Bundle error)",
                    "void onClosed(in Bundle reason)",
                ),
            ),
        )
    }
}
