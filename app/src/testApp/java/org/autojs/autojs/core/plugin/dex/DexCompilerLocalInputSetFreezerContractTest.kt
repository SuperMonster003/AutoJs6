package org.autojs.autojs.core.plugin.dex

import org.autojs.plugin.dexcompiler.api.DexCompilerContract
import org.autojs.plugin.dexcompiler.api.DexCompilerInputIdentity
import org.autojs.plugin.dexcompiler.api.DexCompilerInputRole
import org.autojs.plugin.dexcompiler.api.DexCompilerInputSetFingerprint
import org.autojs.plugin.dexcompiler.api.DexSha256
import org.junit.Assert.assertEquals
import org.junit.Test
import java.security.MessageDigest

/**
 * The local input set freezer of `runtime.loadJarWithClasspath` in packaged applications ([DexCompilerLocalInputSetFreezer],
 * main source set since docs/inrt-slim/ROADMAP.md P6.13) keeps the limits and the input-set fingerprint of the DEX compiler
 * provider contract, which the main source set no longer depends on: the local outputs cached by the provider client stay
 * valid in both flavors.
 *
 * zh-CN: 打包应用中 `runtime.loadJarWithClasspath` 的本地输入冻结器 ([DexCompilerLocalInputSetFreezer], 自 docs/inrt-slim/ROADMAP.md
 * P6.13 起在 main 源集) 沿用 DEX 编译器 provider 契约的上限与输入集指纹 (main 源集不再依赖该契约): provider 客户端缓存的本地产物在两个风味中
 * 都仍然有效.
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
class DexCompilerLocalInputSetFreezerContractTest {

    @Test
    fun limitsAreThoseOfTheProviderContract() {
        assertEquals(DexCompilerContract.MAX_COMPRESSED_PROGRAM_BYTES, DexCompilerLocalInputSetFreezer.MAX_COMPRESSED_PROGRAM_BYTES)
        assertEquals(DexCompilerContract.MAX_CLASSPATH_JARS, DexCompilerLocalInputSetFreezer.MAX_CLASSPATH_JARS)
        assertEquals(DexCompilerContract.MAX_COMPRESSED_CLASSPATH_JAR_BYTES, DexCompilerLocalInputSetFreezer.MAX_COMPRESSED_CLASSPATH_JAR_BYTES)
        assertEquals(DexCompilerContract.MAX_TOTAL_COMPRESSED_CLASSPATH_BYTES, DexCompilerLocalInputSetFreezer.MAX_TOTAL_COMPRESSED_CLASSPATH_BYTES)
        // The private directory of AndroidDexCompilerArtifactStore. zh-CN: AndroidDexCompilerArtifactStore 的私有目录.
        assertEquals("dex-compiler-experimental", DexCompilerLocalInputSetFreezer.DIRECTORY_NAME)
    }

    @Test
    fun fingerprintIsThatOfTheProviderContract() {
        for (classpathCount in listOf(1, 2, 5)) {
            val inputs = (0..classpathCount).map { index ->
                val sha256 = MessageDigest.getInstance("SHA-256").digest("input $classpathCount $index".toByteArray())
                Triple(index == 0, 1_000L * (index + 1) + classpathCount, sha256)
            }
            val contract = DexCompilerInputSetFingerprint.compute(
                inputs.mapIndexed { index, (program, size, sha256) ->
                    DexCompilerInputIdentity(
                        role = if (program) DexCompilerInputRole.PROGRAM else DexCompilerInputRole.CLASSPATH,
                        ordinal = if (program) 0 else index - 1,
                        sizeBytes = size,
                        contentSha256 = DexSha256.fromBytes(sha256),
                    )
                },
            ).toHexString()
            val local = DexCompilerLocalInputSetFreezer.inputSetSha256(
                inputs.mapIndexed { index, (program, size, sha256) ->
                    DexCompilerLocalInputSetFreezer.Identity(
                        program = program,
                        ordinal = if (program) 0 else index - 1,
                        sizeBytes = size,
                        sha256 = sha256.joinToString("") { "%02x".format(it) },
                    )
                },
            )
            assertEquals("classpath of $classpathCount", contract, local)
        }
    }

}
