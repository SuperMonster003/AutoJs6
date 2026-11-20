package org.autojs.autojs.runtime.api.pdf

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import org.autojs.autojs.core.plugin.pdf.PdfPluginException
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.autojs.plugin.pdf.api.PdfOps
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Options of the `pdf` script API and what they send to the plugin (3-Paper PDF roadmap P1.3, E1 "option serialization").
 * zh-CN: `pdf` 脚本 API 的选项及其发送给插件的内容 (3-Paper PDF 路线图 P1.3, E1 "选项序列化").
 */
class PdfScriptArgumentsTest {

    @Test
    fun renderSendsThePageOneSizeAndTheFileFormat() {
        val bitmap = PdfScriptArguments.render(j("2"), j("""{ "dpi": 150, "transparent": true, "password": "pw" }"""), toFile = false)
        assertEquals(2, bitmap.page)
        assertEquals("pw", bitmap.password)
        assertEquals(mapOf(PdfContract.KEY_PAGE to 2, PdfContract.KEY_DPI to 150, PdfContract.KEY_TRANSPARENT to true), bitmap.request.toMap())
        assertEquals(PdfContract.FORMAT_PNG, bitmap.format)

        val file = PdfScriptArguments.render(j("1"), j("""{ "width": 800, "format": "JPG", "quality": 80 }"""), toFile = true)
        assertEquals(PdfContract.FORMAT_JPEG, file.format)
        assertEquals(
            mapOf(PdfContract.KEY_PAGE to 1, PdfContract.KEY_WIDTH to 800, PdfContract.KEY_FORMAT to PdfContract.FORMAT_JPEG, PdfContract.KEY_QUALITY to 80),
            file.request.toMap(),
        )
        // The default file format is PNG and is sent. zh-CN: 默认文件格式为 PNG, 并且会发送.
        assertEquals(PdfContract.FORMAT_PNG, PdfScriptArguments.render(j("1"), null, toFile = true).request[PdfContract.KEY_FORMAT])
    }

    @Test
    fun renderRefusesTwoSizesFileOnlyKeysOnBitmapsAndUnknownOptions() {
        invalid("at most one of dpi, scale") { PdfScriptArguments.render(j("1"), j("""{ "dpi": 72, "scale": 2 }"""), toFile = false) }
        invalid("unknown option 'options.format'") { PdfScriptArguments.render(j("1"), j("""{ "format": "png" }"""), toFile = false) }
        invalid("unknown option 'options.colour'") { PdfScriptArguments.render(j("1"), j("""{ "colour": 1 }"""), toFile = true) }
        invalid("'options.format' must be one of") { PdfScriptArguments.render(j("1"), j("""{ "format": "gif" }"""), toFile = true) }
        invalid("'page' must be 1 to") { PdfScriptArguments.render(j("0"), null, toFile = false) }
        invalid("'page' must be an integer") { PdfScriptArguments.render(j("1.5"), null, toFile = false) }
        invalid("'page' is required") { PdfScriptArguments.render(null, null, toFile = false) }
        invalid("'options.dpi' must be 1 to 2400") { PdfScriptArguments.render(j("1"), j("""{ "dpi": 5000 }"""), toFile = false) }
        invalid("'options' must be an object") { PdfScriptArguments.render(j("1"), j("\"big\""), toFile = false) }
    }

    @Test
    fun onProgressIsAnOptionOfEveryMethod() {
        // The engines take the callback out of the options; the parsers accept the key. zh-CN: 引擎从选项中取出回调; 解析器接受该键.
        PdfScriptArguments.open(j("""{ "onProgress": null }"""))
        PdfScriptArguments.split(j("""{ "every": 2, "onProgress": 1 }"""))
        PdfScriptArguments.render(j("1"), j("""{ "onProgress": "f" }"""), toFile = true)
    }

    @Test
    fun textDefaultsToNoOcrAtThreeHundredDpi() {
        val plain = PdfScriptArguments.text(null)
        assertEquals(PdfOcrMode.OFF, plain.ocr)
        assertEquals(300, plain.ocrDpi)
        assertEquals(PdfScriptArguments.DEFAULT_OCR_DPI, plain.ocrDpi)
        assertNull(plain.pages)
        assertNull(plain.ocrOptions)

        val missing = PdfScriptArguments.text(j("""{ "ocr": true, "ocrDpi": 600, "pages": [1, 2, 3, 7], "ocrOptions": { "engine": "mlkit-ocr" } }"""))
        assertEquals(PdfOcrMode.MISSING, missing.ocr)
        assertEquals(600, missing.ocrDpi)
        assertEquals("1-3,7", missing.pages)
        assertEquals("mlkit-ocr", missing.ocrOptions!!.get("engine").asString)
        assertEquals(PdfOcrMode.ALWAYS, PdfScriptArguments.text(j("""{ "ocr": "always" }""")).ocr)
        assertEquals(PdfOcrMode.OFF, PdfScriptArguments.text(j("""{ "ocr": false }""")).ocr)

        invalid("'options.ocr' must be true, false or 'always'") { PdfScriptArguments.text(j("""{ "ocr": "sometimes" }""")) }
        invalid("'options.ocrDpi' must be 1 to 2400") { PdfScriptArguments.text(j("""{ "ocr": true, "ocrDpi": 0 }""")) }
        invalid("'options.ocrOptions' must be an object") { PdfScriptArguments.text(j("""{ "ocr": true, "ocrOptions": 3 }""")) }
        invalid("'options.layout' must be one of") { PdfScriptArguments.text(j("""{ "layout": "columns" }""")) }
    }

    @Test
    fun documentTextAndPagesTakeAPageRangeOrOptions() {
        assertEquals("2-4", PdfScriptArguments.documentText(j("\"2-4\"")).pages)
        assertEquals("5", PdfScriptArguments.documentText(j("5")).pages)
        assertEquals(PdfOcrMode.MISSING, PdfScriptArguments.documentText(j("""{ "ocr": true }""")).ocr)
        assertNull(PdfScriptArguments.documentText(null).pages)
        assertEquals("1,3", PdfScriptArguments.documentPages(j("[1, 3]")).pages)
        assertEquals("8-", PdfScriptArguments.documentPages(j("""{ "pages": "8-" }""")).pages)
    }

    @Test
    fun searchSendsTheKeywordAndFlagsAndKeepsItsLimit() {
        val search = PdfScriptArguments.search(j("\"Total\""), j("""{ "caseSensitive": true, "wholeWord": false, "pages": "1-2", "limit": 5 }"""))
        assertEquals("Total", search.keyword)
        assertEquals(5, search.limit)
        assertEquals(
            mapOf(PdfContract.KEY_KEYWORD to "Total", PdfContract.KEY_PAGES to "1-2", PdfContract.KEY_CASE_SENSITIVE to true, "wholeWord" to false),
            search.request.toMap(),
        )
        assertEquals(PdfContract.MAX_SEARCH_HITS, PdfScriptArguments.search(j("\"a\""), null).limit)
        invalid("'keyword' must have") { PdfScriptArguments.search(j("\"\""), null) }
        invalid("'keyword' must be a string") { PdfScriptArguments.search(j("3"), null) }
        invalid("'options.limit' must be 1 to 1000") { PdfScriptArguments.search(j("\"a\""), j("""{ "limit": 1001 }""")) }
    }

    @Test
    fun saveCombinesPagesDeleteOrderAndRotate() {
        val save = PdfScriptArguments.save(j("""{ "pages": "1-5", "delete": [2], "order": [5, 4, 3, 1], "rotate": { "degrees": -90, "pages": "1" } }"""))
        assertEquals(
            mapOf(
                PdfContract.KEY_PAGES to "1-5",
                PdfContract.KEY_DELETE_PAGES to "2",
                PdfContract.KEY_ORDER to listOf(5, 4, 3, 1),
                PdfContract.KEY_DEGREES to -90,
                PdfContract.KEY_ROTATE_PAGES to "1",
            ),
            save.request.toMap(),
        )
        assertEquals(mapOf(PdfContract.KEY_DEGREES to 180), PdfScriptArguments.save(j("""{ "rotate": 180 }""")).request.toMap())
        assertTrue(PdfScriptArguments.save(null).request.keys.isEmpty())
        invalid("'options.rotate' must be a multiple of 90") { PdfScriptArguments.save(j("""{ "rotate": 45 }""")) }
        invalid("unknown option 'options.rotate.angle'") { PdfScriptArguments.save(j("""{ "rotate": { "degrees": 90, "angle": 1 } }""")) }
        invalid("'options.order' must be a non-empty array") { PdfScriptArguments.save(j("""{ "order": [] }""")) }
    }

    @Test
    fun pageEditingMethodsSendOneKeyEach() {
        assertEquals(mapOf(PdfContract.KEY_PAGES to "1-3"), PdfScriptArguments.extract(j("\"1-3\""), null).request.toMap())
        assertEquals(mapOf(PdfContract.KEY_DELETE_PAGES to "2,4"), PdfScriptArguments.delete(j("[2, 4]"), null).request.toMap())
        assertEquals(mapOf(PdfContract.KEY_ORDER to listOf(3, 1, 2)), PdfScriptArguments.reorder(j("[3, 1, 2]"), null).request.toMap())
        assertEquals(
            mapOf(PdfContract.KEY_DEGREES to 90, PdfContract.KEY_ROTATE_PAGES to "2-"),
            PdfScriptArguments.rotate(j("90"), j("""{ "pages": "2-" }""")).request.toMap(),
        )
        invalid("'pages' is required") { PdfScriptArguments.extract(null, null) }
        invalid("'degrees' is required") { PdfScriptArguments.rotate(null, null) }
    }

    @Test
    fun splitTakesRangesOrEveryButNotBoth() {
        val ranges = PdfScriptArguments.split(j("""{ "ranges": ["1-2", [3, 4], 5], "namePattern": "part-{index}" }"""))
        assertArrayEquals(arrayOf("1-2", "3-4", "5"), ranges.request[PdfContract.KEY_RANGES] as Array<*>)
        assertEquals("part-{index}", ranges.namePattern)
        assertEquals(mapOf(PdfContract.KEY_EVERY to 10), PdfScriptArguments.split(j("""{ "every": 10 }""")).request.toMap())
        invalid("one of ranges and every, not both") { PdfScriptArguments.split(j("""{ "ranges": ["1"], "every": 1 }""")) }
        invalid("needs ranges or every") { PdfScriptArguments.split(null) }
        invalid("without path separators") { PdfScriptArguments.split(j("""{ "every": 1, "namePattern": "a/{index}" }""")) }
    }

    @Test
    fun mergeSendsOnePasswordPerInput() {
        val merge = PdfScriptArguments.merge(listOf("a.pdf", "b.pdf", "c.pdf"), j("""{ "outline": "none", "passwords": [null, "b", null] }"""))
        assertEquals(PdfOps.MERGE, merge.op)
        assertEquals("none", merge.request[PdfContract.KEY_OUTLINE])
        assertArrayEquals(arrayOf("", "b", ""), merge.request[PdfContract.KEY_PASSWORDS] as Array<*>)
        invalid("one password (or null) per input") { PdfScriptArguments.merge(listOf("a.pdf", "b.pdf"), j("""{ "passwords": ["a"] }""")) }
    }

    @Test
    fun mergeSendsTheFileNamesAsDisplayNames() {
        // Q31 = B: one name per input, a trailing .pdf of any case removed. zh-CN: 每个输入一个名称, 去掉任意大小写的末尾 .pdf.
        val merge = PdfScriptArguments.merge(listOf("Report 2026.pdf", "scan.PDF", "Chapter 1.2", ".pdf", "notes.pdf.bak"), null)
        assertArrayEquals(arrayOf("Report 2026", "scan", "Chapter 1.2", ".pdf", "notes.pdf.bak"), merge.request[PdfContract.KEY_DISPLAY_NAMES] as Array<*>)
        assertFalse(merge.request.has(PdfContract.KEY_OUTLINE))
        // The outline mode does not change what is sent. zh-CN: 书签模式不影响发送内容.
        assertArrayEquals(arrayOf("a"), PdfScriptArguments.merge(listOf("a.pdf"), j("""{ "outline": "none" }""")).request[PdfContract.KEY_DISPLAY_NAMES] as Array<*>)
    }

    @Test
    fun mergeTakesTheDisplayNamesOfTheScript() {
        // Q81 = B: one name per input; null takes the file name, a blank name goes out as it is (the plugin falls back to the
        // document title). zh-CN: 每个输入一个名称; null 取文件名, 空白名称原样发送 (插件回退为文档标题).
        val merge = PdfScriptArguments.merge(listOf("a.pdf", "b.PDF", "c.pdf"), j("""{ "displayNames": ["Cover", null, ""], "outline": "merge" }"""))
        assertArrayEquals(arrayOf("Cover", "b", ""), merge.request[PdfContract.KEY_DISPLAY_NAMES] as Array<*>)
        assertEquals("merge", merge.request[PdfContract.KEY_OUTLINE])
        // An explicit null option is no option. zh-CN: 显式 null 选项视为未给出.
        assertArrayEquals(arrayOf("a"), PdfScriptArguments.merge(listOf("a.pdf"), j("""{ "displayNames": null }""")).request[PdfContract.KEY_DISPLAY_NAMES] as Array<*>)
        invalid("'options.displayNames' must be an array with one name (or null) per input, got an array") {
            PdfScriptArguments.merge(listOf("a.pdf", "b.pdf"), j("""{ "displayNames": ["x"] }"""))
        }
        invalid("'options.displayNames' must be an array with one name (or null) per input, got \"x\"") {
            PdfScriptArguments.merge(listOf("a.pdf"), j("""{ "displayNames": "x" }"""))
        }
        invalid("'options.displayNames[1]' must be a string, got 2") {
            PdfScriptArguments.merge(listOf("a.pdf", "b.pdf"), j("""{ "displayNames": ["x", 2] }"""))
        }
    }

    @Test
    fun mergeRefusesDisplayNamesOfTheScriptPastTheBudget() {
        // Q110: names a script gave are never left out silently. zh-CN: 脚本给出的名称不会被悄悄省略.
        val longName = "n".repeat(120)
        val fits = (1..PdfContract.MAX_RUN_INPUTS).last { count ->
            PdfScriptArguments.merge(List(count) { "$longName.pdf" }, null).request.has(PdfContract.KEY_DISPLAY_NAMES)
        }
        val given = { count: Int -> j("""{ "displayNames": [${List(count) { "\"$longName\"" }.joinToString(",")}] }""") }
        assertEquals(fits, (PdfScriptArguments.merge(List(fits) { "x.pdf" }, given(fits)).request[PdfContract.KEY_DISPLAY_NAMES] as Array<*>).size)
        try {
            PdfScriptArguments.merge(List(fits + 1) { "x.pdf" }, given(fits + 1))
            fail("expected LIMIT_EXCEEDED")
        } catch (e: PdfPluginException) {
            assertEquals(e.error.message, PdfErrorCodes.LIMIT_EXCEEDED, e.code)
            assertTrue(e.error.message, e.error.message.contains("'options.displayNames' make the merge request larger than ${PdfScriptArguments.MERGE_REQUEST_BUDGET} bytes"))
        }
    }

    @Test
    fun mergeLeavesTheDisplayNamesOutWhenTheRequestWouldExceedTheOptionsCeiling() {
        val longName = "n".repeat(120) + ".pdf"
        // 1000 names of 120 characters take about 248 KiB, far above MAX_OPTIONS_BYTES. zh-CN: 1000 个 120 字符的名称约 248 KiB, 远超上限.
        val many = PdfScriptArguments.merge(List(PdfContract.MAX_RUN_INPUTS) { longName }, j("""{ "outline": "merge" }"""))
        assertFalse(many.request.has(PdfContract.KEY_DISPLAY_NAMES))
        assertEquals("merge", many.request[PdfContract.KEY_OUTLINE])
        // The largest count that still fits is sent in full and stays within the budget. zh-CN: 仍能放下的最大数量完整发送且不超预算.
        val fits = (1..PdfContract.MAX_RUN_INPUTS).last { count ->
            PdfScriptArguments.merge(List(count) { longName }, null).request.has(PdfContract.KEY_DISPLAY_NAMES)
        }
        assertTrue(fits in 100 until PdfContract.MAX_RUN_INPUTS)
        val atLimit = PdfScriptArguments.merge(List(fits) { longName }, null).request
        assertTrue(atLimit.estimatedParcelBytes() <= PdfScriptArguments.MERGE_REQUEST_BUDGET)
        assertFalse(PdfScriptArguments.merge(List(fits + 1) { longName }, null).request.has(PdfContract.KEY_DISPLAY_NAMES))
        // Passwords count against the same budget. zh-CN: 密码计入同一预算.
        val withPasswords = PdfScriptArguments.merge(List(fits) { longName }, j("""{ "passwords": [${List(fits) { "\"p\"" }.joinToString(",")}] }"""))
        assertFalse(withPasswords.request.has(PdfContract.KEY_DISPLAY_NAMES))
    }

    @Test
    fun parcelSizeEstimateFollowsTheParcelLayout() {
        // writeString16: length + (chars + terminator) * 2 padded to 4. zh-CN: 长度 + (字符 + 结束符) * 2 补齐到 4.
        assertEquals(8, PdfRequest.parcelStringBytes(""))
        assertEquals(8, PdfRequest.parcelStringBytes("a"))
        assertEquals(12, PdfRequest.parcelStringBytes("ab"))
        assertEquals(12, PdfRequest.parcelStringBytes("abc"))
        // Key "op" (12) + type tag (4) + "merge" (16). zh-CN: 键 "op" (12) + 类型标记 (4) + "merge" (16).
        assertEquals(32, PdfRequest().put("op", "merge").estimatedParcelBytes())
        // Array: length (4) + each string. zh-CN: 数组: 长度 (4) + 各字符串.
        assertEquals(12 + 4 + 4 + 8 + 12, PdfRequest().put("op", arrayOf("a", "bc")).estimatedParcelBytes())
        assertEquals(12 + 4 + 8, PdfRequest().put("op", 1L).estimatedParcelBytes())
        assertEquals(12 + 4 + 4, PdfRequest().put("op", true).estimatedParcelBytes())
    }

    @Test
    fun encryptNeedsAPasswordAndKeepsUnnamedPermissionsGranted() {
        val encrypt = PdfScriptArguments.encrypt(j("""{ "userPassword": "u", "permissions": { "copy": false, "modify": false }, "keyLength": 256 }"""))
        assertEquals(PdfOps.ENCRYPT, encrypt.op)
        assertEquals("u", encrypt.request[PdfContract.KEY_USER_PASSWORD])
        assertEquals(256, encrypt.request[PdfContract.KEY_KEY_LENGTH])
        // Q25: a permission the object does not name stays granted. zh-CN: Q25: 对象未列出的权限保持授予.
        assertEquals(PdfContract.PERMISSIONS.filter { it != PdfContract.PERMISSION_COPY && it != PdfContract.PERMISSION_MODIFY }, (encrypt.request[PdfContract.KEY_PERMISSIONS] as Array<*>).toList())
        val listed = PdfScriptArguments.encrypt(j("""{ "ownerPassword": "o", "permissions": ["copy", "print"] }"""))
        assertEquals(listOf(PdfContract.PERMISSION_PRINT, PdfContract.PERMISSION_COPY), (listed.request[PdfContract.KEY_PERMISSIONS] as Array<*>).toList())

        invalid("needs userPassword or ownerPassword") { PdfScriptArguments.encrypt(j("""{ "permissions": [] }""")) }
        invalid("'options.keyLength' must be 128 or 256") { PdfScriptArguments.encrypt(j("""{ "userPassword": "u", "keyLength": 192 }""")) }
        invalid("unknown permission 'share'") { PdfScriptArguments.encrypt(j("""{ "userPassword": "u", "permissions": ["share"] }""")) }
        invalid("'options.permissions.print' must be a boolean") { PdfScriptArguments.encrypt(j("""{ "userPassword": "u", "permissions": { "print": 1 } }""")) }
        assertEquals(mapOf(PdfContract.KEY_PASSWORD to "x"), PdfScriptArguments.decrypt(j("""{ "password": "x" }""")).request.toMap())
    }

    @Test
    fun creationOptionsSendThePageLayout() {
        val images = PdfScriptArguments.fromImages(j("""{ "pageSize": "a4", "margin": 12, "fit": "contain", "quality": "lossless" }"""))
        assertEquals(PdfOps.FROM_IMAGES, images.op)
        assertEquals(PdfContract.PAGE_SIZE_A4, images.request[PdfContract.KEY_PAGE_SIZE])
        assertEquals(12f, images.request[PdfContract.KEY_MARGIN])
        assertEquals(PdfContract.QUALITY_LOSSLESS, images.request[PdfContract.KEY_QUALITY])
        val custom = PdfScriptArguments.fromImages(j("""{ "pageSize": [300, 400.5], "quality": 90 }"""))
        assertEquals(listOf(300f, 400.5f), custom.request.toMap()[PdfContract.KEY_PAGE_SIZE])
        assertEquals(90, custom.request[PdfContract.KEY_QUALITY])
        invalid("'options.quality' must be 1 to 100 or 'lossless'") { PdfScriptArguments.fromImages(j("""{ "quality": "best" }""")) }
        invalid("'options.pageSize' must be one of") { PdfScriptArguments.fromImages(j("""{ "pageSize": "b5" }""")) }

        val text = PdfScriptArguments.fromText(j("""{ "fontSize": 14, "title": "Notes", "fontPath": "fonts/a.ttf" }"""))
        assertEquals(14f, text.run.request[PdfContract.KEY_FONT_SIZE])
        assertEquals("Notes", text.run.request[PdfContract.KEY_TITLE])
        assertEquals("fonts/a.ttf", text.fontPath)
        assertEquals(30_000L, PdfScriptArguments.fromHtml(j("""{ "timeout": 30000 }""")).request[PdfContract.KEY_TIMEOUT])
    }

    /**
     * The numbers the plugin engine bounds are bounded here too (plugin roadmap Q310 (a)): the ceiling itself passes, one
     * step beyond fails with the option path.
     * zh-CN: 插件引擎限定范围的数值在宿主同样限定 (插件路线图 Q310 (a)): 恰好等于上限时通过, 超出一点即以带选项路径的错误失败.
     */
    @Test
    fun creationAndRenderNumbersStopAtTheCeilingsOfThePluginEngine() {
        val text = PdfScriptArguments.fromText(j("""{ "fontSize": 1000, "lineSpacing": 10 }""")).run.request
        assertEquals(1000f, text[PdfContract.KEY_FONT_SIZE])
        assertEquals(10f, text[PdfContract.KEY_LINE_SPACING])
        invalid("'options.fontSize' must be greater than 0 and at most 1000, got 1000.5") { PdfScriptArguments.fromText(j("""{ "fontSize": 1000.5 }""")) }
        invalid("'options.lineSpacing' must be greater than 0 and at most 10, got 10.01") { PdfScriptArguments.fromText(j("""{ "lineSpacing": 10.01 }""")) }
        invalid("'options.fontSize' must be a positive number, got 0") { PdfScriptArguments.fromText(j("""{ "fontSize": 0 }""")) }

        assertEquals(listOf(1f, 14_400f), PdfScriptArguments.fromImages(j("""{ "pageSize": [1, 14400] }""")).request.toMap()[PdfContract.KEY_PAGE_SIZE])
        assertEquals(listOf(14_400f, 1f), PdfScriptArguments.fromText(j("""{ "pageSize": [14400, 1] }""")).run.request.toMap()[PdfContract.KEY_PAGE_SIZE])
        assertEquals(listOf(1f, 1f), PdfScriptArguments.fromHtml(j("""{ "pageSize": [1, 1] }""")).request.toMap()[PdfContract.KEY_PAGE_SIZE])
        invalid("'options.pageSize[0]' must be 1.0 to 14400.0, got 0.5") { PdfScriptArguments.fromImages(j("""{ "pageSize": [0.5, 100] }""")) }
        invalid("'options.pageSize[1]' must be 1.0 to 14400.0, got 14400.5") { PdfScriptArguments.fromText(j("""{ "pageSize": [100, 14400.5] }""")) }
        invalid("'options.pageSize[1]' must be 1.0 to 14400.0, got 14401") { PdfScriptArguments.fromHtml(j("""{ "pageSize": [100, 14401] }""")) }

        // A scale gives scale x 72 dpi; the bounds are those of dpi. zh-CN: 倍数对应 scale x 72 dpi, 范围与 dpi 相同.
        val highest = PdfContract.MAX_DPI / 72.0
        val lowest = PdfContract.MIN_DPI / 72.0
        assertEquals(highest, PdfScriptArguments.render(j("1"), j("""{ "scale": $highest }"""), toFile = false).request[PdfContract.KEY_SCALE])
        assertEquals(lowest, PdfScriptArguments.render(j("1"), j("""{ "scale": $lowest }"""), toFile = true).request[PdfContract.KEY_SCALE])
        invalid("'options.scale' times 72 must be 1 to 2400 dpi, got 33.34") { PdfScriptArguments.render(j("1"), j("""{ "scale": 33.34 }"""), toFile = false) }
        invalid("'options.scale' times 72 must be 1 to 2400 dpi, got 0.0138") { PdfScriptArguments.render(j("1"), j("""{ "scale": 0.0138 }"""), toFile = true) }
        invalid("'options.scale' must be a positive number, got 0") { PdfScriptArguments.render(j("1"), j("""{ "scale": 0 }"""), toFile = false) }
    }

    @Test
    fun fromHtmlSendsJavaScriptOnlyWhenGiven() {
        // Q35 = C, Q61 = A: absent means the plugin runs the page's JavaScript. zh-CN: 缺省时插件执行页面 JavaScript.
        assertFalse(PdfScriptArguments.fromHtml(null).request.has(PdfContract.KEY_JAVA_SCRIPT))
        assertFalse(PdfScriptArguments.fromHtml(j("""{ "javaScript": null }""")).request.has(PdfContract.KEY_JAVA_SCRIPT))
        assertEquals(false, PdfScriptArguments.fromHtml(j("""{ "javaScript": false }""")).request[PdfContract.KEY_JAVA_SCRIPT])
        assertEquals(true, PdfScriptArguments.fromHtml(j("""{ "javaScript": true, "timeout": 5000 }""")).request[PdfContract.KEY_JAVA_SCRIPT])
        invalid("'options.javaScript' must be a boolean") { PdfScriptArguments.fromHtml(j("""{ "javaScript": "no" }""")) }
        invalid("'options.javaScript' must be a boolean") { PdfScriptArguments.fromHtml(j("""{ "javaScript": 0 }""")) }
        // Other creation methods do not take it. zh-CN: 其他创建方法不接受该选项.
        invalid("unknown option 'options.javaScript'") { PdfScriptArguments.fromText(j("""{ "javaScript": true }""")) }
    }

    @Test
    fun viewAndCloseOptions() {
        val view = PdfScriptArguments.view(j("""{ "page": 3, "search": "abc", "password": "p" }"""))
        assertEquals("p", view.password)
        assertEquals(mapOf(PdfContract.KEY_PAGE to 3, PdfContract.KEY_KEYWORD to "abc"), view.request.toMap())
        assertFalse(PdfScriptArguments.close(null).finish)
        assertTrue(PdfScriptArguments.close(j("""{ "finish": true }""")).finish)
        invalid("'options.finish' must be a boolean") { PdfScriptArguments.close(j("""{ "finish": "yes" }""")) }
    }

    @Test
    fun viewOptionsAreCheckedBeforeTheViewerOpens() {
        // No options open the first page without a search (P3.2). zh-CN: 无选项时打开第一页且不搜索 (P3.2).
        assertEquals(emptyMap<String, Any>(), PdfScriptArguments.view(null).request.toMap())
        assertEquals(null, PdfScriptArguments.view(null).password)
        invalid("'options.page' must be 1 to ${Int.MAX_VALUE}, got 0") { PdfScriptArguments.view(j("""{ "page": 0 }""")) }
        invalid("'options.search' must have ${PdfContract.MIN_KEYWORD_LENGTH} to ${PdfContract.MAX_KEYWORD_LENGTH} characters, got 0") {
            PdfScriptArguments.view(j("""{ "search": "" }"""))
        }
        val tooLong = "a".repeat(PdfContract.MAX_KEYWORD_LENGTH + 1)
        invalid("got ${tooLong.length}") { PdfScriptArguments.view(j("""{ "search": "$tooLong" }""")) }
        invalid("unknown option 'options.keyword'") { PdfScriptArguments.view(j("""{ "keyword": "abc" }""")) }
    }

    @Test
    fun pathsAreFilePathsNotUris() {
        assertEquals("./a.pdf", PdfScriptArguments.path(j("\"./a.pdf\""), "path"))
        assertEquals("C:\\docs\\a.pdf", PdfScriptArguments.path(j("\"C:\\\\docs\\\\a.pdf\""), "path"))
        invalid("URIs are not accepted") { PdfScriptArguments.path(j("\"content://media/1\""), "path") }
        invalid("'path' must not be blank") { PdfScriptArguments.path(j("\"  \""), "path") }
        invalid("'path' must be a string") { PdfScriptArguments.path(j("1"), "path") }
        invalid("'inputs' must hold 1 to 2 paths") { PdfScriptArguments.paths(j("""["a", "b", "c"]"""), "inputs", 1, 2) }
        assertEquals(listOf("a", "b"), PdfScriptArguments.paths(j("""["a", "b"]"""), "inputs", 1, 2))
    }

    @Test
    fun everyArgumentErrorIsInvalidArgument() {
        val error = try {
            PdfScriptArguments.open(j("""{ "pasword": "x" }"""))
            fail("unknown option accepted")
            return
        } catch (e: PdfPluginException) {
            e
        }
        assertEquals(PdfErrorCodes.INVALID_ARGUMENT, error.code)
        assertEquals("unknown option 'options.pasword'", error.error.message)
    }

    private fun j(text: String): JsonElement = JsonParser.parseString(text)

    private fun invalid(expected: String, block: () -> Unit) {
        try {
            block()
        } catch (e: PdfPluginException) {
            assertEquals(e.error.message, PdfErrorCodes.INVALID_ARGUMENT, e.code)
            assertTrue("'${e.error.message}' should contain '$expected'", e.error.message.contains(expected))
            return
        }
        fail("expected INVALID_ARGUMENT containing '$expected'")
    }
}
