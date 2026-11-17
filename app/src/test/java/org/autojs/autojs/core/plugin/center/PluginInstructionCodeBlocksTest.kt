package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.plugin.center.PluginInstructionCodeBlocks.CodeBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The fenced code blocks of "Copy code" on the usage instruction page (plugin-center P16.2, D35): every fence is one
 * block whatever its language, tilde fences count, blank blocks are left out, and the chosen blocks join with two line
 * breaks.
 * zh-CN: 使用说明页 "复制代码" 的围栏代码块 (plugin-center P16.2, D35): 每个围栏都是一个代码块, 不限语言; 波浪线围栏同样计入; 空白代码块不列出;
 * 所选代码块以两个换行拼合.
 */
class PluginInstructionCodeBlocksTest {

    @Test
    fun everyFenceIsABlockWithItsLanguage() {
        val markdown = """
            # Usage

            ```js
            let r = ocr.detect(img);
            console.log(r);
            ```

            Text between.

            ```shell
            adb install plugin.apk
            ```

            ```JSON title="config"
            { "a": 1 }
            ```
        """.trimIndent()
        val blocks = PluginInstructionCodeBlocks.extract(markdown)
        assertEquals(listOf("js", "shell", "JSON"), blocks.map { it.language })
        assertEquals("let r = ocr.detect(img);\nconsole.log(r);", blocks[0].code)
        assertEquals(2, blocks[0].lineCount)
        assertEquals("let r = ocr.detect(img);", blocks[0].firstLine)
        assertEquals("""{ "a": 1 }""", blocks[2].code)
    }

    @Test
    fun fencesWithoutLanguageAndTildeFencesCount() {
        val markdown = "~~~\nplain();\n~~~\n\n~~~~kotlin\nval a = \"```\"\n~~~~\n\n```\nno language\n```"
        val blocks = PluginInstructionCodeBlocks.extract(markdown)
        assertEquals(listOf("", "kotlin", ""), blocks.map { it.language })
        assertEquals(listOf("plain();", "val a = \"```\"", "no language"), blocks.map { it.code })
    }

    @Test
    fun blankBlocksAreLeftOut() {
        val markdown = "```js\n```\n\n```\n   \n\n```\n\n```python\nprint(1)\n```"
        assertEquals(listOf(CodeBlock("python", "print(1)")), PluginInstructionCodeBlocks.extract(markdown))
        assertEquals(emptyList<CodeBlock>(), PluginInstructionCodeBlocks.extract(""))
        assertEquals(emptyList<CodeBlock>(), PluginInstructionCodeBlocks.extract("No code here, only `inline` code."))
    }

    @Test
    fun longerFencesKeepShorterOnesAndIndentationFollowsTheFence() {
        val markdown = """
            1. Step one:

               ````markdown
               ```js
               nested();
               ```
               ````

            2. Step two:

                ```js
                if (ok) {
                    run();
                }
                ```
        """.trimIndent()
        val blocks = PluginInstructionCodeBlocks.extract(markdown)
        assertEquals(listOf("markdown", "js"), blocks.map { it.language })
        assertEquals("```js\nnested();\n```", blocks[0].code)
        assertEquals("if (ok) {\n    run();\n}", blocks[1].code)
        assertEquals(3, blocks[1].lineCount)
    }

    @Test
    fun inlineTripleBackticksAreNotFencesAndUnclosedFencesRunToTheEnd() {
        val markdown = "Use ```code``` inline.\n\n```js\nlast();\n\n"
        val blocks = PluginInstructionCodeBlocks.extract(markdown)
        assertEquals(listOf(CodeBlock("js", "last();")), blocks)
    }

    @Test
    fun windowsLineBreaksAndBlankEdgesAreNormalized() {
        val blocks = PluginInstructionCodeBlocks.extract("```js\r\n\r\nfirst();  \r\nsecond();\r\n\r\n```\r\n")
        assertEquals(listOf(CodeBlock("js", "first();\nsecond();")), blocks)
        assertEquals("first();", blocks.single().firstLine)
    }

    @Test
    fun chosenBlocksJoinWithTwoLineBreaksInOrder() {
        val blocks = listOf(CodeBlock("js", "a();"), CodeBlock("", "b();\nc();"), CodeBlock("sh", "d"))
        assertEquals("a();\n\nb();\nc();\n\nd", PluginInstructionCodeBlocks.join(blocks))
        assertEquals("b();\nc();", PluginInstructionCodeBlocks.join(blocks.subList(1, 2)))
        assertTrue(PluginInstructionCodeBlocks.join(emptyList()).isEmpty())
    }
}
