package org.autojs.autojs.core.plugin.dex

/** Persisted R1 state is safe by default and never implies automatic provider selection. */
internal data class DexCompilerOptInOptions(
    val enabled: Boolean = false,
    val selectedComponent: DexCompilerComponent? = null,
)

internal enum class DexCompilerOptInUnavailableReason {
    NO_EXACT_MATCH,
    DISCOVERY_FAILED,
}

internal enum class DexCompilerOptInRejectionReason {
    CANDIDATE_POLICY,
    HOST_SIGNER_MISMATCH,
    MULTIPLE_EXACT_MATCHES,
}

internal sealed class DexCompilerOptInDecision {
    object Disabled : DexCompilerOptInDecision()

    object NoSelection : DexCompilerOptInDecision()

    data class Unavailable(
        val component: DexCompilerComponent,
        val reason: DexCompilerOptInUnavailableReason,
    ) : DexCompilerOptInDecision()

    data class Rejected(
        val component: DexCompilerComponent,
        val reason: DexCompilerOptInRejectionReason,
        val candidateRejection: DexCompilerCandidateRejection? = null,
    ) : DexCompilerOptInDecision()

    data class Selected(
        val identity: DexCompilerPinnedIdentity,
    ) : DexCompilerOptInDecision()
}

/**
 * Pure R1 opt-in gate. Discovery is lazy so the hard-off and no-selection states cannot query or
 * bind a provider accidentally. An enabled decision considers only the exact persisted component.
 */
internal object DexCompilerOptInPolicy {

    fun decide(
        options: DexCompilerOptInOptions = DexCompilerOptInOptions(),
        releaseBuild: Boolean,
        discoverCandidates: () -> Collection<DexCompilerServiceCandidate>,
    ): DexCompilerOptInDecision {
        if (!options.enabled) return DexCompilerOptInDecision.Disabled
        val selected = options.selectedComponent ?: return DexCompilerOptInDecision.NoSelection
        val candidates = try {
            discoverCandidates()
        } catch (_: Exception) {
            return DexCompilerOptInDecision.Unavailable(
                selected,
                DexCompilerOptInUnavailableReason.DISCOVERY_FAILED,
            )
        }
        val exactMatches = candidates.filter { it.component == selected }
        if (exactMatches.isEmpty()) {
            return DexCompilerOptInDecision.Unavailable(
                selected,
                DexCompilerOptInUnavailableReason.NO_EXACT_MATCH,
            )
        }
        if (exactMatches.size != 1) {
            return DexCompilerOptInDecision.Rejected(
                selected,
                DexCompilerOptInRejectionReason.MULTIPLE_EXACT_MATCHES,
            )
        }

        val candidate = exactMatches.single()
        val rejection = DexCompilerExperimentalPolicy.rejection(candidate, releaseBuild)
        if (rejection != null) {
            return DexCompilerOptInDecision.Rejected(
                selected,
                DexCompilerOptInRejectionReason.CANDIDATE_POLICY,
                rejection,
            )
        }
        if (!candidate.sameSignerAsHost) {
            return DexCompilerOptInDecision.Rejected(
                selected,
                DexCompilerOptInRejectionReason.HOST_SIGNER_MISMATCH,
            )
        }
        return DexCompilerOptInDecision.Selected(candidate.pin())
    }
}

/** Versioned, delimiter-safe persistence codec with no Android framework dependency. */
