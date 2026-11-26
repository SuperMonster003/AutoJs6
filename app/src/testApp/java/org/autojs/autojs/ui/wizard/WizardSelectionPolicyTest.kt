package org.autojs.autojs.ui.wizard

import org.autojs.autojs.ui.wizard.WizardSelectionPolicy.Candidate
import org.autojs.autojs.ui.wizard.WizardSelectionPolicy.CheckBoxState
import org.autojs.autojs.ui.wizard.WizardSelectionPolicy.NameValidation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WizardSelectionPolicyTest {

    private val candidates = listOf(
        Candidate("editor", inStandard = true, inMinimal = true, selectable = true),
        Candidate("docs", inStandard = true, inMinimal = true, selectable = false, done = true),
        Candidate("opencv", inStandard = true, inMinimal = false, selectable = true),
        Candidate("lua", inStandard = false, inMinimal = false, selectable = true),
        Candidate("broken", inStandard = false, inMinimal = false, selectable = false),
        Candidate("player", inStandard = false, inMinimal = false, selectable = false, done = true),
    )

    @Test
    fun aPreselectionTicksItsSelectableMembersAndShowsItsDoneMembersAsDone() {
        // companion P3.4: ids handed to the wizard for one run. zh-CN: companion P3.4: 交给向导本次使用的 id.
        val profile = WizardSelectionPolicy.preselectionProfile(listOf("lua", "docs", "broken", "missing", "editor"))
        assertEquals(WizardSelectionPolicy.PRESELECTION_PROFILE_ID, profile.id)
        assertTrue(profile.isCustom)
        // Candidate order, selectable members only. zh-CN: 按候选顺序, 只含可选的成员.
        assertEquals(listOf("editor", "lua"), WizardSelectionPolicy.resolveSelection(profile, candidates).toList())
        val docs = candidates.first { it.id == "docs" }
        val player = candidates.first { it.id == "player" }
        assertEquals(CheckBoxState.DONE_IN_PROFILE, WizardSelectionPolicy.checkBoxState(docs.done, docs.selectable, WizardSelectionPolicy.isMember(profile, docs)))
        assertEquals(CheckBoxState.HIDDEN, WizardSelectionPolicy.checkBoxState(player.done, player.selectable, WizardSelectionPolicy.isMember(profile, player)))
        // It is no profile a store could hold. zh-CN: 它不是存储里可能有的配置.
        assertTrue(WizardProfile.builtIns.none { it.id == profile.id })
        assertFalse(profile.id.startsWith("custom-"))
        assertEquals(emptySet<String>(), WizardSelectionPolicy.resolveSelection(WizardSelectionPolicy.preselectionProfile(emptyList()), candidates))
    }

    @Test
    fun builtInProfilesResolveFromMarkersAndSkipUnselectable() {
        assertEquals(listOf("editor", "opencv"), WizardSelectionPolicy.resolveSelection(WizardProfile.STANDARD, candidates).toList())
        assertEquals(listOf("editor"), WizardSelectionPolicy.resolveSelection(WizardProfile.MINIMAL, candidates).toList())
        assertEquals(listOf("editor", "opencv", "lua"), WizardSelectionPolicy.resolveSelection(WizardProfile.ALL, candidates).toList())
    }

    @Test
    fun customProfilesResolveFromTheirMemberSet() {
        val profile = WizardProfile.custom("mine", setOf("lua", "docs", "missing"), id = "custom-1")
        assertEquals(listOf("lua"), WizardSelectionPolicy.resolveSelection(profile, candidates).toList())
    }

    @Test
    fun membershipIgnoresSelectability() {
        val docs = candidates.first { it.id == "docs" }
        val player = candidates.first { it.id == "player" }
        assertTrue(WizardSelectionPolicy.isMember(WizardProfile.STANDARD, docs))
        assertFalse(WizardSelectionPolicy.isMember(WizardProfile.STANDARD, player))
        assertTrue(WizardSelectionPolicy.isMember(WizardProfile.ALL, player))
    }

    @Test
    fun doneEntriesShowADisabledTickInTheirProfileAndNoCheckBoxOtherwise() {
        assertEquals(CheckBoxState.DONE_IN_PROFILE, WizardSelectionPolicy.checkBoxState(isDone = true, isSelectable = false, isMemberOfProfile = true))
        assertEquals(CheckBoxState.HIDDEN, WizardSelectionPolicy.checkBoxState(isDone = true, isSelectable = false, isMemberOfProfile = false))
        assertEquals(CheckBoxState.SELECTABLE, WizardSelectionPolicy.checkBoxState(isDone = false, isSelectable = true, isMemberOfProfile = false))
        assertEquals(CheckBoxState.UNAVAILABLE, WizardSelectionPolicy.checkBoxState(isDone = false, isSelectable = false, isMemberOfProfile = true))
    }

    @Test
    fun doneRowsDisappearOnlyWhileTheyAreHidden() {
        assertTrue(WizardSelectionPolicy.isRowVisible(isDone = true, showDone = true))
        assertFalse(WizardSelectionPolicy.isRowVisible(isDone = true, showDone = false))
        assertTrue(WizardSelectionPolicy.isRowVisible(isDone = false, showDone = false))
    }

    @Test
    fun savedMembersKeepTickedAndDoneMembersInCandidateOrder() {
        val saved = WizardSelectionPolicy.membersToSave(WizardProfile.STANDARD, candidates, selectedIds = setOf("lua", "editor", "broken"))
        assertEquals(listOf("editor", "docs", "lua"), saved.toList())
    }

    @Test
    fun savedCustomMembersKeepEntriesUnknownToTheList() {
        val profile = WizardProfile.custom("mine", linkedSetOf("player", "gone.pkg"), id = "custom-1")
        val saved = WizardSelectionPolicy.membersToSave(profile, candidates, selectedIds = setOf("opencv"))
        assertEquals(listOf("opencv", "player", "gone.pkg"), saved.toList())
    }

    @Test
    fun pluginProfilesSaveAllLockedInstalledEntriesIncludingThoseOutsideThePreset() {
        val saved = WizardSelectionPolicy.membersToSave(
            WizardProfile.STANDARD, candidates, selectedIds = setOf("editor", "lua", "broken"), includeAllDone = true,
        )
        assertEquals(listOf("editor", "docs", "lua", "player"), saved.toList())
        val restored = WizardProfile.custom("plugins", saved, id = "custom-plugins")
        assertEquals(setOf("editor", "lua"), WizardSelectionPolicy.resolveSelection(restored, candidates))
    }

    @Test
    fun pluginCustomProfilesKeepUnknownMembersAndInstalledEntriesAfterClearingSelection() {
        val profile = WizardProfile.custom("plugins", setOf("lua", "gone.pkg"), id = "custom-plugins")
        val saved = WizardSelectionPolicy.membersToSave(profile, candidates, selectedIds = emptySet(), includeAllDone = true)
        assertEquals(listOf("docs", "player", "gone.pkg"), saved.toList())
    }

    @Test
    fun customNamesMustBeNonBlankAndUnique() {
        val existing = listOf(WizardProfile.STANDARD, WizardProfile.custom("Work", setOf("a"), id = "custom-1"))
        assertEquals(NameValidation.BLANK, WizardSelectionPolicy.validateCustomName("   ", existing))
        assertEquals(NameValidation.DUPLICATE, WizardSelectionPolicy.validateCustomName(" work ", existing))
        assertEquals(NameValidation.OK, WizardSelectionPolicy.validateCustomName("work", existing, excludingId = "custom-1"))
        assertEquals(NameValidation.OK, WizardSelectionPolicy.validateCustomName("Home", existing))
    }

}
