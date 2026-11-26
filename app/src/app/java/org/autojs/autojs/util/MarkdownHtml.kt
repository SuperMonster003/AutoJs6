package org.autojs.autojs.util

import org.commonmark.ext.heading.anchor.HeadingAnchorExtension
import org.commonmark.parser.Parser
import org.commonmark.renderer.html.HtmlRenderer

/**
 * Markdown to HTML for the update dialog and the release notes of the host (commonmark-java). It lives in the app flavor
 * with its only callers, so a packaged application leaves the library out (docs/inrt-slim/ROADMAP.md P6.16, D35).
 *
 * zh-CN: 宿主更新对话框与发行说明使用的 Markdown 转 HTML (commonmark-java). 它与仅有的调用方一起放在 app 风味中, 打包应用因此不带
 * 这个库 (docs/inrt-slim/ROADMAP.md P6.16, D35).
 */
object MarkdownHtml {

    private val mMarkdownParser by lazy {
        Parser.builder().build()
    }

    private val mHtmlRender by lazy {
        HtmlRenderer.builder()
            .extensions(setOf(HeadingAnchorExtension.Builder().build()))
            .build()
    }

    @JvmStatic
    fun markdownToHtml(markdown: String): String = mMarkdownParser.parse(markdown).let { mHtmlRender.render(it) }

}
