package org.autojs.autojs.apkbuilder.template

import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import com.android.apksig.KeyConfig
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Security
import java.security.cert.X509Certificate
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * The build page's "V1" scheme alone fails for packaged apps that target SDK 30 or later; the host names the reason
 * instead of a generic signature failure (docs/feedback-680/ROADMAP.md Q152 B). zh-CN: 打包页单独的 "V1" 方案对
 * targetSdk >= 30 的打包应用必然失败, 宿主给出原因而不是笼统的签名失败 (Q152 B).
 */
class RemoteBuildSignatureSchemeTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun v1Only_targetSdk35_isRejectedWithTheTargetSdkAndMinimumScheme() {
        val apk = signedApk(targetSdk = 35, v1 = true, v2 = false)

        val error = assertThrows(RemoteBuildSignatureSchemeTooOldException::class.java) {
            RemoteBuildApkValidator.verifyCryptographicSignature(apk, defaultSignerDigest())
        }

        assertEquals(35, error.targetSdkVersion)
        assertEquals(2, error.minimumSchemeVersion)
    }

    @Test
    fun v1AndV2_targetSdk35_passes() {
        val apk = signedApk(targetSdk = 35, v1 = true, v2 = true)

        RemoteBuildApkValidator.verifyCryptographicSignature(apk, defaultSignerDigest())
    }

    @Test
    fun v1Only_targetSdk29_passes() {
        val apk = signedApk(targetSdk = 29, v1 = true, v2 = false)

        RemoteBuildApkValidator.verifyCryptographicSignature(apk, defaultSignerDigest())
    }

    @Test
    fun signatureSchemeTooOld_readsOnlyTheMinimumSchemeIssue() {
        val minimum = ApkVerifier.IssueWithParams(ApkVerifier.Issue.MIN_SIG_SCHEME_FOR_TARGET_SDK_NOT_MET, arrayOf<Any>(34, 2))
        val other = ApkVerifier.IssueWithParams(ApkVerifier.Issue.JAR_SIG_NO_SIGNATURES, arrayOf<Any>())
        val malformed = ApkVerifier.IssueWithParams(ApkVerifier.Issue.MIN_SIG_SCHEME_FOR_TARGET_SDK_NOT_MET, arrayOf<Any>("x"))

        val found = RemoteBuildApkValidator.signatureSchemeTooOld(listOf(other, minimum))

        assertEquals(34, found?.targetSdkVersion)
        assertEquals(2, found?.minimumSchemeVersion)
        assertNull(RemoteBuildApkValidator.signatureSchemeTooOld(listOf(other)))
        assertNull(RemoteBuildApkValidator.signatureSchemeTooOld(listOf(malformed)))
        assertNull(RemoteBuildApkValidator.signatureSchemeTooOld(emptyList()))
    }

    @Test
    fun transferFailureMessages_putsTheLocalizedReasonFirst() {
        val tooOld = RemoteBuildSignatureSchemeTooOldException(targetSdkVersion = 35, minimumSchemeVersion = 2)
        val localized = { targetSdk: Int -> "V1 only, targetSdk $targetSdk" }

        val direct = RemoteApkBuildClient.transferFailureMessages(tooOld, localized)
        val wrapped = RemoteApkBuildClient.transferFailureMessages(IOException("outer", tooOld), localized)
        val generic = RemoteApkBuildClient.transferFailureMessages(
            IOException("Remote output APK signature verification failed."),
            localized,
        )

        assertEquals(2, direct.size)
        assertEquals("V1 only, targetSdk 35", direct[0])
        assertTrue(direct[1].startsWith("Failed to receive remote output APK: "))
        assertTrue(direct[1].contains("targetSdkVersion 35"))
        assertEquals("V1 only, targetSdk 35", wrapped[0])
        assertEquals(listOf("Failed to receive remote output APK: Remote output APK signature verification failed."), generic)
    }

    private fun signedApk(targetSdk: Int, v1: Boolean, v2: Boolean): File {
        val unsigned = temporaryFolder.newFile("unsigned-$targetSdk-$v1-$v2.apk")
        ZipOutputStream(unsigned.outputStream()).use { zip ->
            val manifest = binaryManifest(minSdk = 24, targetSdk = targetSdk)
            zip.putNextEntry(ZipEntry("AndroidManifest.xml").apply {
                method = ZipEntry.STORED
                size = manifest.size.toLong()
                compressedSize = manifest.size.toLong()
                crc = CRC32().apply { update(manifest) }.value
            })
            zip.write(manifest)
            zip.closeEntry()
        }
        val keyStore = KeyStore.getInstance("BKS", "BC").apply {
            sourceAsset(DEFAULT_KEY_STORE_ASSET).inputStream().use { load(it, DEFAULT_CREDENTIAL.toCharArray()) }
        }
        val alias = keyStore.aliases().asSequence().first()
        val key = keyStore.getKey(alias, DEFAULT_CREDENTIAL.toCharArray()) as PrivateKey
        val certificate = keyStore.getCertificate(alias) as X509Certificate
        val signed = File(temporaryFolder.root, "signed-$targetSdk-$v1-$v2.apk")
        ApkSigner.Builder(listOf(ApkSigner.SignerConfig.Builder("CERT", KeyConfig.Jca(key), listOf(certificate)).build()))
            .setInputApk(unsigned)
            .setOutputApk(signed)
            .setMinSdkVersion(24)
            .setV1SigningEnabled(v1)
            .setV2SigningEnabled(v2)
            .setV3SigningEnabled(false)
            .build()
            .sign()
        return signed
    }

    private fun defaultSignerDigest(): String = sourceAsset(DEFAULT_DIGEST_ASSET).readText().trim()

    private fun sourceAsset(name: String): File = sequenceOf(
        File("src/main/assets", name),
        File("app/src/main/assets", name),
    ).firstOrNull(File::isFile)
        ?: error("Missing test source asset: $name")

    companion object {
        private const val DEFAULT_KEY_STORE_ASSET = "default_key_store.bks"
        private const val DEFAULT_DIGEST_ASSET = "apk_builder_default_signer_certificate_sha256.txt"
        private const val DEFAULT_CREDENTIAL = "AutoJs6"

        private const val MIN_SDK_VERSION_ATTR = 0x0101020c
        private const val TARGET_SDK_VERSION_ATTR = 0x01010270
        private const val NO_INDEX = -1

        @JvmStatic
        @BeforeClass
        fun registerBouncyCastleAsBc() {
            if (Security.getProvider("BC") == null) {
                Security.addProvider(BouncyCastleProvider())
            }
        }

        /**
         * A binary AndroidManifest.xml with only `<manifest><uses-sdk minSdkVersion targetSdkVersion/></manifest>`, which
         * is all apksig reads when it verifies. zh-CN: 只含 `<manifest><uses-sdk .../></manifest>` 的二进制清单, apksig
         * 校验时只读这些.
         */
        private fun binaryManifest(minSdk: Int, targetSdk: Int): ByteArray {
            // The attribute names come first so that the resource map can give their ids by string index.
            val strings = listOf(
                "minSdkVersion", "targetSdkVersion", "http://schemas.android.com/apk/res/android", "manifest", "uses-sdk",
            )
            val body = ByteArrayOutputStream().apply {
                write(stringPool(strings))
                write(chunk(0x0180, ByteArray(0), le { putInt(MIN_SDK_VERSION_ATTR); putInt(TARGET_SDK_VERSION_ATTR) }))
                write(startElement(name = 3))
                write(startElement(name = 4, attributes = listOf(0 to minSdk, 1 to targetSdk)))
                write(endElement(name = 4))
                write(endElement(name = 3))
            }.toByteArray()
            return chunk(0x0003, ByteArray(0), body)
        }

        private fun stringPool(strings: List<String>): ByteArray {
            val data = ByteArrayOutputStream()
            val offsets = strings.map { value ->
                val offset = data.size()
                data.write(le { putShort(value.length.toShort()); value.forEach { putChar(it) }; putShort(0) })
                offset
            }
            while (data.size() % 4 != 0) data.write(0)
            val header = le {
                putInt(strings.size)
                putInt(0)
                putInt(0)
                putInt(28 + strings.size * 4)
                putInt(0)
            }
            val body = le { offsets.forEach { putInt(it) } } + data.toByteArray()
            return chunk(0x0001, header, body)
        }

        private fun startElement(name: Int, attributes: List<Pair<Int, Int>> = emptyList()): ByteArray {
            val body = le {
                putInt(NO_INDEX)
                putInt(name)
                putShort(20)
                putShort(20)
                putShort(attributes.size.toShort())
                putShort(0)
                putShort(0)
                putShort(0)
                attributes.forEach { (attributeName, value) ->
                    putInt(2)
                    putInt(attributeName)
                    putInt(NO_INDEX)
                    putShort(8)
                    put(0)
                    put(0x10)
                    putInt(value)
                }
            }
            return chunk(0x0102, le { putInt(1); putInt(NO_INDEX) }, body)
        }

        private fun endElement(name: Int): ByteArray =
            chunk(0x0103, le { putInt(1); putInt(NO_INDEX) }, le { putInt(NO_INDEX); putInt(name) })

        private fun chunk(type: Int, headerExtra: ByteArray, body: ByteArray): ByteArray {
            val headerSize = 8 + headerExtra.size
            return le {
                putShort(type.toShort())
                putShort(headerSize.toShort())
                putInt(headerSize + body.size)
            } + headerExtra + body
        }

        private fun le(block: ByteBuffer.() -> Unit): ByteArray {
            val buffer = ByteBuffer.allocate(64 * 1024).order(ByteOrder.LITTLE_ENDIAN)
            buffer.block()
            return buffer.array().copyOf(buffer.position())
        }
    }
}
