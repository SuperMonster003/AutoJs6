package org.autojs.autojs.core.companion

import org.autojs.autojs.core.companion.CompanionPackManifestTest.Companion.repoFile
import org.autojs.autojs.core.companion.CompanionPackTestKit.tempDir
import org.autojs.autojs.core.pref.SettingsJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream

/**
 * docs/companion/ROADMAP.md P1.5 / T19: the sample packs of `tools/companion/samples/` (written by `make_samples.py`)
 * give the same result with [CompanionPackReader] as with `pack_inspect.py`: every valid sample verifies and its
 * entries extract, every malformed one fails with the error code `expected.json` lists.
 *
 * zh-CN: ROADMAP P1.5 / T19: `tools/companion/samples/` 中的样本包 (由 `make_samples.py` 生成) 经 [CompanionPackReader] 读取的结果与
 * `pack_inspect.py` 相同: 正常样本校验通过且条目可流出, 畸形样本以 `expected.json` 所列的错误码失败.
 */
class CompanionPackSamplesTest {

    @Test
    fun theReaderAgreesWithPackInspect() {
        val expected = repoFile("tools/companion/samples/expected.json")
        val samples = SettingsJson.parseMap(expected.readText(Charsets.UTF_8))["samples"] as List<*>
        val dir = tempDir("samples")
        val results = samples.map { sample ->
            sample as Map<*, *>
            val file = File(expected.parentFile, sample["file"] as String)
            file.name to (sample["expect"] as String) to resultOf(file, dir)
        }
        results.forEach { (sample, actual) -> assertEquals(sample.first, sample.second, actual) }
        assertTrue("valid samples", results.count { it.first.second == "PASS" } >= 3)
        assertTrue("malformed samples", results.count { it.first.second != "PASS" } >= 15)
        println("companion samples: ${results.size} checked with CompanionPackReader, ${results.count { it.first.second == "PASS" }} valid")
    }

    /** "PASS", or the reason of the first failure: the first pass with every digest, then every entry extracted. */
    private fun resultOf(file: File, dir: File): String = try {
        val reader = CompanionPackReader({ FileInputStream(file) })
        val verified = reader.verify(File(dir, "settings.zip"), hashPackages = true)
        reader.session().use { session ->
            verified.manifest.listed.forEach { session.extract(it.name, File(dir, "entry.bin")) }
        }
        "PASS"
    } catch (e: CompanionPackException) {
        e.reason.name
    }
}
