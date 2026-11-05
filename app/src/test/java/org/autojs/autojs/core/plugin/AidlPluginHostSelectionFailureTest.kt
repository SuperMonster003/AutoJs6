package org.autojs.autojs.core.plugin

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The failure of a selection by engine id, engine or variant (Pinyin, Pinyin4j, OpenCC and similar hosts) that matched no
 * plugin info: a missing plugin only when every discovered plugin answered with its info; an enabled plugin that could not
 * be reached makes it "no available enabled plugin" with the connection error (docs/feedback-680/ROADMAP.md P9.5, Q34 B).
 * zh-CN: 按 engine id, engine 或 variant 选择 (Pinyin, Pinyin4j, OpenCC 等宿主) 而没有匹配的插件信息时的失败: 只有每个发现的插件都应答了
 * 信息才报缺少插件; 有已启用的插件连不上时改报 "没有可用的已启用插件" 并附连接错误 (docs/feedback-680/ROADMAP.md P9.5, Q34 B).
 */
class AidlPluginHostSelectionFailureTest {

    @Test
    fun everyInfoReadAndNoneMatchingIsAMissingPlugin() {
        assertTrue(AidlPluginHost.reportsMissingForCriteria(explicitCriteria = true, infoRead = listOf(true)))
        assertTrue(AidlPluginHost.reportsMissingForCriteria(explicitCriteria = true, infoRead = listOf(true, true)))
    }

    @Test
    fun aPluginThatCouldNotBeReachedIsNotReportedAsMissing() {
        assertFalse(AidlPluginHost.reportsMissingForCriteria(explicitCriteria = true, infoRead = listOf(false)))
        assertFalse(AidlPluginHost.reportsMissingForCriteria(explicitCriteria = true, infoRead = listOf(true, false)))
    }

    @Test
    fun withoutCriteriaTheSelectionKeepsTheGeneralFailure() {
        assertFalse(AidlPluginHost.reportsMissingForCriteria(explicitCriteria = false, infoRead = listOf(true)))
        assertFalse(AidlPluginHost.reportsMissingForCriteria(explicitCriteria = false, infoRead = listOf(false)))
    }
}
