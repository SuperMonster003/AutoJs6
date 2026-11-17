package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.plugin.center.PluginAboutDevelopers.Developer
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The developer rows of the about page (plugin-center P16.5): the author first, then the collaborators without repeats;
 * profile links only with a known GitHub repository and a valid login.
 * zh-CN: 关于页的开发者行 (plugin-center P16.5): 先开发者, 再不重复的合作者; 只有已知 GitHub 仓库且名字是合法登录名时才链接主页.
 */
class PluginAboutDevelopersTest {

    private val repository = PluginGitHubRepository("SuperMonster003", "AutoJs6-Plugin-Three-Maple-Image")

    @Test
    fun theAuthorComesFirstAndCollaboratorsAreNotRepeated() {
        assertEquals(
            listOf(
                Developer("SuperMonster003", isAuthor = true, profileUrl = "https://github.com/SuperMonster003"),
                Developer("helper", isAuthor = false, profileUrl = "https://github.com/helper"),
                Developer("Jane Doe", isAuthor = false, profileUrl = null),
            ),
            PluginAboutDevelopers.of(" SuperMonster003 ", listOf("supermonster003", "helper", " ", "Jane Doe", "HELPER"), repository),
        )
    }

    @Test
    fun withoutARepositoryNothingLinksAndAnUnknownAuthorStays() {
        assertEquals(
            listOf(Developer("LZX284", isAuthor = true, profileUrl = null)),
            PluginAboutDevelopers.of("LZX284", emptyList(), null),
        )
        val unknown = PluginAboutDevelopers.of(null, emptyList(), repository).single()
        assertEquals(Developer(null, isAuthor = true, profileUrl = null), unknown)
        assertEquals("?", unknown.initial)
        assertEquals("S", Developer("super", true, null).initial)
        assertEquals("张", Developer("(张三)", true, null).initial)
    }
}
