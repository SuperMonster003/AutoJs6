package org.autojs.autojs.pluginclient

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.autojs.autojs.pluginclient.DevClientIdentity.Kind
import org.autojs.autojs6.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * Client identity in the hello of a dev connection and the minimum version check by client type
 * (JetBrains plugin roadmap P7.1, appendix B; the VSCode extension's protocol.md section 3).
 * zh-CN: 开发连接 hello 中的客户端身份, 以及按客户端类型的最低版本检查 (JetBrains 插件路线图 P7.1, 附录 B; VSCode 扩展 protocol.md 第 3 节).
 */
class DevClientIdentityTest {

    private fun hello(json: String): DevClientIdentity = DevClientIdentity.fromHelloData(JsonParser.parseString(json).asJsonObject)

    private fun DevClientIdentity.check() = check(VSCODE_REQUIRED, JETBRAINS_REQUIRED)

    @Test fun theRequiredVersionsComeFromVersionProperties() {
        assertEquals("1.0.13", BuildConfig.VSCODE_EXT_REQUIRED_VERSION)
        assertEquals("1.0.0", BuildConfig.JETBRAINS_PLUGIN_REQUIRED_VERSION)
    }

    @Test fun aHelloWithoutClientIsTheVSCodeExtensionCheckedByExtensionVersion() {
        val identity = hello("""{ "extensionVersion": "1.3.0", "protocolVersion": 2, "name": "DESKTOP-PC", "platform": "win32" }""")
        assertEquals(Kind.VSCODE, identity.kind)
        assertNull(identity.client)
        assertEquals("VSCode", identity.typeName)
        assertEquals("VSCode", identity.displayName)
        assertEquals("VSCode", identity.description)
        assertEquals("1.3.0", identity.displayVersion)
        assertSame(HelloCheck.Accepted, identity.check())
        assertSame(HelloCheck.Accepted, hello("""{ "extensionVersion": "1.0.13" }""").check())
    }

    @Test fun aVSCodeExtensionBelowTheMinimumIsRejected() {
        assertEquals(HelloCheck.VersionTooLow("1.0.13", "1.0.12"), hello("""{ "extensionVersion": "1.0.12", "protocolVersion": 1 }""").check())
        // No extensionVersion at all: rejected like 6.8.0 does, the dialog then says "lower than 1.0.13".
        // zh-CN: 完全没有 extensionVersion: 与 6.8.0 一样拒绝, 对话框随后显示 "低于 1.0.13".
        assertEquals(HelloCheck.VersionTooLow("1.0.13", null), hello("""{ "protocolVersion": 2 }""").check())
        assertEquals(HelloCheck.VersionTooLow("1.0.13", "abc"), hello("""{ "extensionVersion": "abc" }""").check())
    }

    @Test fun anExplicitVSCodeClientShowsItsClientVersion() {
        val identity = hello("""{ "extensionVersion": "1.3.0", "protocolVersion": 2, "client": "VSCode", "clientVersion": "1.3.0" }""")
        assertEquals(Kind.VSCODE, identity.kind)
        assertEquals("VSCode", identity.typeName)
        assertEquals("1.3.0", identity.displayVersion)
        assertSame(HelloCheck.Accepted, identity.check())
        // The VSCode check reads extensionVersion even when clientVersion is sent.
        // zh-CN: 即使发送了 clientVersion, VSCode 的检查仍读取 extensionVersion.
        assertEquals(HelloCheck.VersionTooLow("1.0.13", "1.0.5"),
            hello("""{ "extensionVersion": "1.0.5", "client": "vscode", "clientVersion": "9.0.0" }""").check())
    }

    @Test fun aJetBrainsClientIsCheckedByClientVersionAndShowsTheIde() {
        val identity = hello(
            """{ "extensionVersion": "1.1.0", "protocolVersion": 2, "name": "DESKTOP-PC", "platform": "win32",
                "client": "jetbrains", "clientVersion": "1.0.0", "ide": "WebStorm 2026.2" }"""
        )
        assertEquals(Kind.JETBRAINS, identity.kind)
        assertEquals("JetBrains IDE", identity.typeName)
        assertEquals("WebStorm 2026.2", identity.displayName)
        assertEquals("JetBrains IDE (WebStorm 2026.2)", identity.description)
        assertEquals("1.0.0", identity.displayVersion)
        assertSame(HelloCheck.Accepted, identity.check())

        val withoutIde = hello("""{ "extensionVersion": "1.1.0", "protocolVersion": 2, "client": "JetBrains", "clientVersion": "1.2.0" }""")
        assertEquals("JetBrains IDE", withoutIde.displayName)
        assertEquals("JetBrains IDE", withoutIde.description)
    }

    @Test fun aJetBrainsClientBelowItsMinimumIsRejectedWhateverItsCompatibilityExtensionVersion() {
        assertEquals(HelloCheck.VersionTooLow("1.0.0", "0.9.0"),
            hello("""{ "extensionVersion": "1.1.0", "protocolVersion": 2, "client": "jetbrains", "clientVersion": "0.9.0" }""").check())
        assertEquals(HelloCheck.VersionTooLow("1.0.0", null),
            hello("""{ "extensionVersion": "1.1.0", "protocolVersion": 2, "client": "jetbrains" }""").check())
    }

    @Test fun anotherClientOnlyNeedsProtocolVersionTwo() {
        val identity = hello("""{ "extensionVersion": "0.0.1", "protocolVersion": 2, "client": "autojs6-cli", "clientVersion": "0.3.0" }""")
        assertEquals(Kind.OTHER, identity.kind)
        assertEquals("autojs6-cli", identity.typeName)
        assertEquals("autojs6-cli", identity.displayName)
        assertEquals("0.3.0", identity.displayVersion)
        assertSame(HelloCheck.Accepted, identity.check())
        assertEquals(HelloCheck.ProtocolTooLow(2, 1), hello("""{ "client": "autojs6-cli", "protocolVersion": 1 }""").check())
        assertEquals(HelloCheck.ProtocolTooLow(2, 1), hello("""{ "client": "autojs6-cli" }""").check())
    }

    @Test fun blankOrMalformedFieldsFallBackToTheVSCodeDefaults() {
        val identity = hello("""{ "client": "  ", "clientVersion": "", "ide": { "name": "x" }, "protocolVersion": "abc", "extensionVersion": " 1.2.0 " }""")
        assertEquals(Kind.VSCODE, identity.kind)
        assertNull(identity.client)
        assertNull(identity.clientVersion)
        assertNull(identity.ide)
        assertEquals(1, identity.protocolVersion)
        assertEquals("1.2.0", identity.displayVersion)
        assertSame(DevClientIdentity.UNKNOWN, DevClientIdentity.fromHelloData(null))
        assertEquals(Kind.VSCODE, DevClientIdentity.fromHelloData(JsonObject()).kind)
    }

    @Test fun longNamesAreCutForDisplay() {
        val identity = hello("""{ "client": "jetbrains", "clientVersion": "1.0.0", "ide": "${"W".repeat(200)}" }""")
        assertEquals(64, identity.displayName.length)
    }

    private companion object {
        const val VSCODE_REQUIRED = "1.0.13"
        const val JETBRAINS_REQUIRED = "1.0.0"
    }

}
