package org.autojs.autojs.ui.edit.editor.encoding

import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

enum class EditorEncodingRisk {
    SAFE,
    WARNING,
    ERROR,
}

data class EditorEncodingCandidate(
    val charset: Charset,
    val isCurrent: Boolean,
    val detectionConfidence: Int?,
    val reloadRisk: EditorEncodingRisk,
    val convertRisk: EditorEncodingRisk,
    val listRisk: EditorEncodingRisk,
)

data class EditorEncodingProbe(
    val bytes: ByteArray,
    val truncated: Boolean,
)

/** Computes the yellow/red candidate badges and the two action-specific risks. */
object EditorEncodingRiskEvaluator {

    fun evaluate(
        probe: EditorEncodingProbe,
        currentTextSample: String,
        currentTextTruncated: Boolean,
        currentCharset: Charset,
        currentHadBom: Boolean,
        detection: EditorEncodingDetection,
        currentTextHadDecodingErrors: Boolean = false,
        charsets: Collection<Charset> = candidateCharsets(),
    ): List<EditorEncodingCandidate> {
        val bomCharset = EditorEncodingDetector.bomCharset(probe.bytes)
        return charsets
            .asSequence()
            .distinctBy { it.name() }
            .map { charset ->
                val payload = EditorEncodingDetector.payloadWithoutMatchingBom(probe.bytes, charset)
                val decoded = if (bomCharset != null && bomCharset != charset) {
                    null
                } else {
                    EditorEncodingCodec.decodeStrictOrNull(
                        payload,
                        charset,
                        endOfInput = !probe.truncated,
                    )
                }
                val reloadRisk = when {
                    decoded == null -> EditorEncodingRisk.ERROR
                    probe.truncated || currentTextTruncated -> EditorEncodingRisk.WARNING
                    decoded != currentTextSample -> EditorEncodingRisk.WARNING
                    else -> EditorEncodingRisk.SAFE
                }

                val encodedBody = EditorEncodingCodec.encodeStrictOrNull(currentTextSample, charset)
                val convertsRoundTripSafely = encodedBody?.let { encoded ->
                    EditorEncodingCodec.decodeStrictOrNull(encoded, charset) == currentTextSample
                } == true
                val convertRisk = when {
                    encodedBody == null -> EditorEncodingRisk.ERROR
                    currentTextHadDecodingErrors -> EditorEncodingRisk.WARNING
                    currentTextTruncated -> EditorEncodingRisk.WARNING
                    !convertsRoundTripSafely -> EditorEncodingRisk.WARNING
                    else -> EditorEncodingRisk.SAFE
                }
                val shouldKeepBom = EditorEncodingDetector.shouldWriteBomOnConvert(
                    targetCharset = charset,
                    currentCharset = currentCharset,
                    currentHadBom = currentHadBom,
                )
                val encoded = encodedBody?.let { body ->
                    if (shouldKeepBom) EditorEncodingDetector.bomBytes(charset) + body else body
                }
                val listRisk = when {
                    encoded == null || reloadRisk == EditorEncodingRisk.ERROR ||
                        convertRisk == EditorEncodingRisk.ERROR -> EditorEncodingRisk.ERROR
                    probe.truncated || currentTextTruncated -> EditorEncodingRisk.WARNING
                    !encoded.contentEquals(probe.bytes) -> EditorEncodingRisk.WARNING
                    convertRisk != EditorEncodingRisk.SAFE -> EditorEncodingRisk.WARNING
                    reloadRisk != EditorEncodingRisk.SAFE -> EditorEncodingRisk.WARNING
                    else -> EditorEncodingRisk.SAFE
                }

                EditorEncodingCandidate(
                    charset = charset,
                    isCurrent = charset == currentCharset,
                    detectionConfidence = detection.matches.firstOrNull { it.charset == charset }?.confidence,
                    reloadRisk = reloadRisk,
                    convertRisk = convertRisk,
                    listRisk = listRisk,
                )
            }
            .sortedWith(
                compareByDescending<EditorEncodingCandidate> { it.isCurrent }
                    .thenByDescending { it.detectionConfidence ?: -1 }
                    .thenBy { charsetGroup(it.charset) }
                    .thenBy { it.charset.name() },
            )
            .toList()
    }

    fun candidateCharsets(): List<Charset> = Charset.availableCharsets().values
        .filterNot { charset ->
            val name = charset.name()
            name.equals("UTF-16", true) || name.equals("UTF-32", true) ||
                name.contains("BOM", true)
        }

    private fun charsetGroup(charset: Charset): Int = when {
        charset == StandardCharsets.UTF_8 -> 0
        charset.name().startsWith("UTF-", true) -> 1
        else -> 2
    }
}
