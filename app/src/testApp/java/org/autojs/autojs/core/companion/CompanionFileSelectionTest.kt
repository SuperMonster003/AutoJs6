package org.autojs.autojs.core.companion

import org.autojs.autojs.core.companion.CompanionFileSelection.Check
import org.autojs.autojs.core.companion.CompanionFileSelection.Node
import org.autojs.autojs.core.companion.CompanionFileSelection.Problem
import org.autojs.autojs.testing.SymbolicLinkAssumptions.assumeCanonicalFileResolvesSymbolicLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.nio.file.Files

/**
 * The scripts and project files of a companion pack (ROADMAP P2.3): the selection of files and folders of the working
 * directory turns into the relative paths of the pack; `backups/settings` and dot entries are neither listed nor
 * carried; symbolic links, over-long paths, names the format does not take and case conflicts are refused; unticking
 * under a ticked folder ticks the rest of it; the walk stops past the limits.
 * zh-CN: 伴生包里的脚本与项目文件 (ROADMAP P2.3): 工作目录下勾选的文件与文件夹转为伴生包的相对路径; `backups/settings` 与以点开头的条目既不列出
 * 也不携带; 拒绝符号链接, 过长的路径, 格式不接受的名称与大小写冲突; 在已勾选的文件夹下取消勾选时改为勾选其余内容; 超过上限时停止遍历.
 */
class CompanionFileSelectionTest {

    @get:Rule
    val temp = TemporaryFolder()

    private class FakeNode(
        override val name: String,
        private val children: List<FakeNode>? = null,
        override val length: Long = 0,
        override val isSymlink: Boolean = false,
        private val unreadable: Boolean = false,
    ) : Node {
        override val isDirectory: Boolean get() = children != null && !isSymlink
        override fun list(): List<Node>? = if (unreadable) null else children
        override fun open(): InputStream = ByteArrayInputStream(ByteArray(length.toInt()))
    }

    private fun dir(name: String, vararg children: FakeNode) = FakeNode(name, children.toList())
    private fun file(name: String, length: Long = 10) = FakeNode(name, length = length)

    private val root = dir(
        "Scripts",
        dir(
            "projects",
            dir("demo", file("main.js", 100), file("project.json", 20), dir("res", file("icon.png", 300)), file(".hidden.js", 5), dir(".git", file("HEAD", 1))),
            dir("other", file("a.js", 7)),
        ),
        dir("backups", dir("settings", file("auto-1.zip", 1000)), file("keep.zip", 40)),
        dir("Backups2", file("b.js", 1)),
        file("hello.js", 3),
        file(".nomedia", 0),
    )

    @Test
    fun excludedEntriesAreNeitherListedNorCarried() {
        assertTrue(CompanionFileSelection.isExcluded("backups/settings"))
        assertTrue(CompanionFileSelection.isExcluded("Backups/Settings/auto-1.zip"))
        assertTrue(CompanionFileSelection.isExcluded(".nomedia"))
        assertTrue(CompanionFileSelection.isExcluded("projects/demo/.git/HEAD"))
        assertFalse(CompanionFileSelection.isExcluded("backups"))
        assertFalse(CompanionFileSelection.isExcluded("backups/keep.zip"))
        assertFalse(CompanionFileSelection.isExcluded("backups/settingsx"))
        assertEquals(listOf("backups", "Backups2", "projects", "hello.js"), CompanionFileSelection.children(root, "")!!.map { it.name })
        assertEquals(listOf("keep.zip"), CompanionFileSelection.children(CompanionFileSelection.find(root, "backups")!!, "backups")!!.map { it.name })
        val all = CompanionFileSelection.resolve(root, listOf("backups", ".nomedia", "projects"))
        assertEquals(listOf("backups/keep.zip", "projects/demo/res/icon.png", "projects/demo/main.js", "projects/demo/project.json", "projects/other/a.js"), all.paths)
        assertEquals(40L + 300 + 100 + 20 + 7, all.bytes)
        assertEquals(5, all.count)
        assertTrue(all.rejected.isEmpty())
        assertFalse(all.overLimit)
    }

    @Test
    fun aTickedFolderTakesItsFilesAndATickedFileItself() {
        val result = CompanionFileSelection.resolve(root, listOf("projects/demo", "hello.js"))
        assertEquals(listOf("projects/demo/res/icon.png", "projects/demo/main.js", "projects/demo/project.json", "hello.js"), result.paths)
        assertEquals(423L, result.bytes)
        assertEquals(emptyList<String>(), CompanionFileSelection.resolve(root, emptyList()).paths)
        result.paths.forEach { assertTrue(it, CompanionPack.isFilePath(it)) }
    }

    @Test
    fun checksAndToggling() {
        var selection = emptyList<String>()
        selection = CompanionFileSelection.toggle(root, selection, "projects/demo/main.js")
        assertEquals(Check.PARTIAL, CompanionFileSelection.check(selection, "projects"))
        assertEquals(Check.ALL, CompanionFileSelection.check(selection, "projects/demo/main.js"))
        assertEquals(Check.NONE, CompanionFileSelection.check(selection, "projects/other"))
        // Ticking a folder replaces what was ticked under it.
        selection = CompanionFileSelection.toggle(root, selection, "projects")
        assertEquals(listOf("projects"), selection)
        assertEquals(Check.ALL, CompanionFileSelection.check(selection, "projects/demo/res/icon.png"))
        // Unticking under a ticked folder ticks the rest of it, excluded entries left out.
        selection = CompanionFileSelection.toggle(root, selection, "projects/demo/res/icon.png")
        assertEquals(listOf("projects/other", "projects/demo/main.js", "projects/demo/project.json"), selection)
        assertEquals(Check.NONE, CompanionFileSelection.check(selection, "projects/demo/res"))
        assertEquals(Check.PARTIAL, CompanionFileSelection.check(selection, "projects/demo"))
        assertEquals(listOf("projects/other/a.js", "projects/demo/main.js", "projects/demo/project.json"), CompanionFileSelection.resolve(root, selection).paths)
        // Unticking a row ticked by itself removes it.
        selection = CompanionFileSelection.toggle(root, selection, "projects/other")
        assertEquals(listOf("projects/demo/main.js", "projects/demo/project.json"), selection)
        // A partly ticked row becomes ticked.
        selection = CompanionFileSelection.toggle(root, selection, "projects/demo")
        assertEquals(listOf("projects/demo"), selection)
        assertEquals(Check.NONE, CompanionFileSelection.check(selection, "projects/demox"))
    }

    @Test
    fun symbolicLinksAreRefusedAndNotFollowed() {
        val linked = dir("w", dir("real", file("x.js")), FakeNode("link", listOf(file("y.js")), isSymlink = true), FakeNode("alias.js", length = 4, isSymlink = true), file("z.js"))
        val result = CompanionFileSelection.resolve(linked, listOf("link", "alias.js", "z.js", "real"))
        assertEquals(listOf("z.js", "real/x.js"), result.paths)
        assertEquals(listOf(CompanionFileSelection.Rejected("link", Problem.SYMLINK), CompanionFileSelection.Rejected("alias.js", Problem.SYMLINK)), result.rejected)
        // A folder walked into a link refuses the link and keeps the rest.
        val walked = CompanionFileSelection.resolve(dir("r", linked), listOf("w"))
        assertEquals(listOf("w/real/x.js", "w/z.js"), walked.paths)
        assertEquals(listOf("w/alias.js", "w/link"), walked.rejected.map { it.path })
        // A path through a link is not found.
        assertNull(CompanionFileSelection.find(linked, "link/y.js"))
    }

    @Test
    fun overLongPathsAndNamesTheFormatRefusesAreRejected() {
        val longName = "a".repeat(256) + ".js"
        val deep = (1..9).fold(file("leaf.js")) { child, i -> dir("d".repeat(120) + i, child) }
        val tree = dir("w", file(longName), file("ok.js"), file("what?.js"), file("tab\tname.js"), deep)
        val result = CompanionFileSelection.resolve(tree, listOf(longName, "ok.js", "what?.js", "tab\tname.js", deep.name))
        assertEquals(listOf("ok.js"), result.paths)
        assertEquals(
            listOf(Problem.TOO_LONG, Problem.BAD_NAME, Problem.BAD_NAME, Problem.TOO_LONG),
            result.rejected.map { it.problem },
        )
        assertTrue(result.rejected.last().path.toByteArray().size > CompanionPack.MAX_PATH_BYTES)
        assertNull(CompanionFileSelection.problemOf("projects/demo/main.js"))
        assertEquals(Problem.TOO_LONG, CompanionFileSelection.problemOf("x".repeat(256)))
        assertEquals(Problem.BAD_NAME, CompanionFileSelection.problemOf("a:b.js"))
    }

    @Test
    fun pathsThatDifferOnlyInCaseConflict() {
        val tree = dir("w", file("Demo.js"), file("demo.js"), file("lib"), dir("LIB", file("x.js")))
        val result = CompanionFileSelection.resolve(tree, listOf("Demo.js", "demo.js", "lib", "LIB"))
        assertEquals(listOf("Demo.js", "lib"), result.paths)
        assertEquals(listOf("demo.js" to Problem.CONFLICT, "LIB/x.js" to Problem.CONFLICT), result.rejected.map { it.path to it.problem })
    }

    @Test
    fun unreadableFoldersAndMissingPathsAreReported() {
        val tree = dir("w", FakeNode("locked", emptyList(), unreadable = true), file("a.js"))
        val result = CompanionFileSelection.resolve(tree, listOf("locked", "gone.js", "a.js"))
        assertEquals(listOf("a.js"), result.paths)
        assertEquals(listOf("locked" to Problem.UNREADABLE, "gone.js" to Problem.UNREADABLE), result.rejected.map { it.path to it.problem })
        assertNull(CompanionFileSelection.children(FakeNode("locked", emptyList(), unreadable = true), "locked"))
    }

    @Test
    fun theWalkStopsPastTheLimits() {
        val many = dir("w", dir("many", *Array(30) { file("f%02d.js".format(it)) }))
        val limited = CompanionFileSelection.resolve(many, listOf("many"), maxFiles = 10)
        assertTrue(limited.overLimit)
        assertEquals(10, limited.count)
        val listed = CompanionFileSelection.resolve(many, listOf("many"), maxListedBytes = 3 * (140L + "many/f00.js".length))
        assertTrue(listed.overLimit)
        assertEquals(3, listed.count)
        assertFalse(CompanionFileSelection.resolve(many, listOf("many")).overLimit)
    }

    @Test
    fun theFileSystemNodeReadsRealFolders() {
        val work = temp.newFolder("Scripts")
        File(work, "projects/demo").mkdirs()
        File(work, "projects/demo/main.js").writeText("console.log(1)")
        File(work, "projects/demo/.cache").writeText("x")
        File(work, "backups/settings").mkdirs()
        File(work, "backups/settings/auto.zip").writeBytes(ByteArray(64))
        val root = CompanionFileSelection.FileNode(work)
        assertFalse(root.isSymlink)
        assertTrue(root.isDirectory)
        val result = CompanionFileSelection.resolve(root, listOf("projects", "backups"))
        assertEquals(listOf("projects/demo/main.js"), result.paths)
        assertEquals(14L, result.bytes)
        assertEquals("console.log(1)", result.entries.single().node.open().use { it.readBytes().decodeToString() })
    }

    @Test
    fun theFileSystemNodeRefusesARealSymbolicLink() {
        val work = temp.newFolder("Linked")
        val target = File(work, "real").apply { mkdirs() }
        File(target, "x.js").writeText("1")
        val link = File(work, "link")
        val created = runCatching { Files.createSymbolicLink(link.toPath(), target.toPath()) }.isSuccess
        assumeTrue("Symbolic links cannot be created here (Windows without the privilege)", created)
        assumeCanonicalFileResolvesSymbolicLinks()
        val root = CompanionFileSelection.FileNode(work)
        val result = CompanionFileSelection.resolve(root, listOf("link", "real"))
        assertEquals(listOf("real/x.js"), result.paths)
        assertEquals(listOf(CompanionFileSelection.Rejected("link", Problem.SYMLINK)), result.rejected)
    }
}
