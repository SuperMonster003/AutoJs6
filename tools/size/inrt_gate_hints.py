"""How to fix a failing inrt-slim gate (docs/inrt-slim/ROADMAP.md P7.1): the text each gate prints after its findings.

The gates (tools/size/inrt_gates.py runs them all) report what is wrong; the hint says where the code, resource, string
or component belongs instead and how the shared code reaches it. The full rules are in docs/dev/inrt-source-sets.md
(the section "源集布局" of the host's AGENTS.md, which is not tracked, sums them up for coding sessions). Every hint has an
English and a Simplified Chinese text with ASCII punctuation.

zh-CN: inrt-slim 门禁失败时的改法 (docs/inrt-slim/ROADMAP.md P7.1): 每道门禁在列出问题之后打印的说明. 门禁 (tools/size/inrt_gates.py
一次运行全部) 报出哪里不对, 说明写清代码, 资源, 字符串或清单组件应放在哪里, 共用代码怎样用到它. 完整规则见
docs/dev/inrt-source-sets.md (宿主 AGENTS.md 的 "源集布局" 一节是给编码会话的摘要, 不入库). 每条说明有英文与简体中文两段, 都用 ASCII 标点.

Created by Claude (Opus 5.5) on Nov 27, 2026.
"""
from __future__ import annotations

import sys

RULES = "docs/dev/inrt-source-sets.md"

REGISTRATION_POINTS = (
    "HostUi, engine.HostEngines, engine.compile.CompileSupport, ApkBuilder.registerRemoteBuildBackend, "
    "NodeBridgePluginModules, NodeBridgeOfflineDocs, runtime.ScriptRuntimeHostServices, "
    "ScriptPluginBackends / HostScriptPluginBackends, DebugHooks"
)

HINTS = {
    "list-source": (
        "A file of a package in tools/size/inrt-host-ui-cluster.txt is in a shared source set, so the packaged app carries "
        "it. Move it with `git mv` to the app flavor source set printed above (the package name stays). If shared code "
        "needs it, the shared code goes through a registration point instead (see the next hint). If the file really is "
        "used by packaged apps, keep it in the shared source set with a `!entry` line in the list.",
        "名单 tools/size/inrt-host-ui-cluster.txt 里的包有文件在共用源集中, 打包应用会带上它. 用 `git mv` 移到上面写的 app 风味源集 "
        "(包名不变). 共用代码要用到它时改经登记点 (见下一条). 打包应用确实要用的文件留在共用源集, 在名单里加一行 `!条目`.",
    ),
    "shared-source": (
        "Shared code (src/main, src/debug, src/release, src/inrt*) names a declaration that only the app flavor declares, so "
        "the packaged app template does not compile (`Unresolved reference`), although the AutoJs6 build passes. Either move "
        "the referring code to src/app/java as well (when only AutoJs6 uses it), or reach the host feature through a "
        "registration point: the registration point lives in src/main with the packaged app behavior as its default, and "
        "src/app/java/org/autojs/autojs/FlavorRegistrations.kt registers the AutoJs6 implementation (existing ones: "
        + REGISTRATION_POINTS + "). A feature scripts cannot use in packaged apps reports PackagedAppUnavailable "
        "(script modules: error code PACKAGED_APP_UNAVAILABLE); it never fails silently.",
        "共用代码 (src/main, src/debug, src/release, src/inrt*) 用到了只有 app 风味声明的类或函数: AutoJs6 能构建, 打包应用模板却编译不过 "
        "(`Unresolved reference`). 改法二选一: 只有 AutoJs6 用的代码连同引用方一起移到 src/app/java; 或者经登记点接入: 登记点放在 "
        "src/main, 默认值就是打包应用的行为, 由 src/app/java/org/autojs/autojs/FlavorRegistrations.kt 注册 AutoJs6 的实现 (已有的登记点: "
        + REGISTRATION_POINTS + "). 打包应用里用不了的脚本功能报 PackagedAppUnavailable (脚本模块用错误码 PACKAGED_APP_UNAVAILABLE), "
        "不允许静默失败.",
    ),
    "shared-test": (
        "A shared test (src/test, src/androidTest, ...) names a declaration of the app flavor source sets or of their tests, "
        "so the tests of the packaged app template do not compile. Move the test to the app flavor test source set printed "
        "above (src/testApp, src/androidTestApp, src/testAppDebug, src/testAppRelease).",
        "共用测试 (src/test, src/androidTest 等) 用到了 app 风味源集或其测试中的声明, 打包应用模板的测试编译不过. 把测试移到上面写的 "
        "app 风味测试源集 (src/testApp, src/androidTestApp, src/testAppDebug, src/testAppRelease).",
    ),
    "mixed": (
        "The file declares both listed and kept top-level declarations. Split it: the listed declarations go to a file in "
        "src/app/java, the rest stays in the shared source set.",
        "这个文件里既有名单内的顶层声明, 也有名单外的. 先拆分: 名单内的声明放到 src/app/java 下的新文件, 其余留在共用源集.",
    ),
    "string-move": (
        "Strings only AutoJs6 uses are in src/main/res. Move them with `py -3.12 -I tools/size/inrt_string_owner.py --apply` "
        "(all 11 values directories, sorted by name; it stages only its own changes). New AutoJs6-only strings go straight "
        "to src/app/res/values*/strings.xml.",
        "只有 AutoJs6 用的字符串在 src/main/res 里. 用 `py -3.12 -I tools/size/inrt_string_owner.py --apply` 搬走 (11 个 values 目录, "
        "按 name 升序, 只暂存它自己的改动). 新增的 AutoJs6 专用文案直接写进 src/app/res/values*/strings.xml.",
    ),
    "string-broken": (
        "Shared code or a shared resource names a string that only src/app/res declares, so the packaged app template does "
        "not build. Put the string back in src/main/res/values* (all 11 directories), or move the referring code or "
        "resource to the app flavor as well.",
        "共用代码或共用资源用到了只在 src/app/res 声明的字符串, 打包应用模板构建不过. 把字符串放回 src/main/res/values* (11 个目录), "
        "或者把引用它的代码或资源也移到 app 风味.",
    ),
    "res-move": (
        "Resources only AutoJs6 uses are in src/main/res. Move them with `py -3.12 -I tools/size/inrt_res_owner.py --apply`. "
        "New AutoJs6-only layouts, menus, xml files, drawables, raw files and colors go straight to src/app/res.",
        "只有 AutoJs6 用的资源在 src/main/res 里. 用 `py -3.12 -I tools/size/inrt_res_owner.py --apply` 搬走. 新增的 AutoJs6 专用布局, "
        "菜单, xml, drawable, raw 与 color 直接放 src/app/res.",
    ),
    "res-broken": (
        "Shared code or a shared resource names a resource that only src/app/res declares, so the packaged app template does "
        "not build. Put the resource back in src/main/res, or move the referring code or resource to the app flavor as well.",
        "共用代码或共用资源用到了只在 src/app/res 声明的资源, 打包应用模板构建不过. 把资源放回 src/main/res, 或者把引用它的代码或资源也"
        "移到 app 风味.",
    ),
    "reach-refs": (
        "Classes compiled into the packaged app template reference classes of the list. Move the referrer to src/app/java, "
        "or replace the direct reference by a registration point (" + REGISTRATION_POINTS + "; registered in "
        "FlavorRegistrations of the app flavor). A ViewBinding referrer means that a layout in src/main/res uses a view of "
        "the list: move the layout to src/app/res.",
        "编进打包应用模板的类引用了名单内的类. 把引用方移到 src/app/java, 或者把直接引用改成经登记点 (" + REGISTRATION_POINTS
        + "; 在 app 风味的 FlavorRegistrations 里注册). 引用方是 ViewBinding 时, 说明 src/main/res 里的布局用了名单内的 View: 把布局移到 "
        "src/app/res.",
    ),
    "reach-packages": (
        "Classes of the packaged app template reference libraries or plugin API stubs the template does not include "
        "(tools/size/inrt-excluded-packages.txt); release builds do not minify, so this fails only at run time. Move the "
        "referrer to the app flavor or go through a registration point; shared code may use their `const val` constants "
        "(inlined at compile time). If packaged apps really need the library, declare it with `implementation` in "
        "app/build.gradle.kts, remove its packages from the list and check the size with tools/size/inrt_size_gate.py.",
        "打包应用模板的类引用了模板不包含的库或插件 API 存根 (tools/size/inrt-excluded-packages.txt); release 不开 minify, 这类引用只会在"
        "运行时失败. 把引用方移到 app 风味或改经登记点; 共用代码可以用它们的 `const val` 常量 (编译时内联). 打包应用确实需要这个库时, "
        "在 app/build.gradle.kts 里改用 `implementation`, 从名单删掉它的包, 再用 tools/size/inrt_size_gate.py 核对体积.",
    ),
    "manifest": (
        "The packaged app template declares a component (activity, activity-alias, service, receiver, provider) or an "
        "intent-filter action that tools/size/inrt-manifest-allowlist.txt does not allow. AutoJs6-only components belong in "
        "app/src/app/AndroidManifest.xml (debug probes in app/src/appDebug/AndroidManifest.xml); src/main and src/inrt "
        "declare only what packaged apps use. If packaged apps need it, add the line `--suggest` prints to the allowlist and "
        "give the reason in the commit message.",
        "打包应用模板声明了允许名单 tools/size/inrt-manifest-allowlist.txt 之外的组件 (activity, activity-alias, service, receiver, "
        "provider) 或 intent-filter action. AutoJs6 专用的组件声明在 app/src/app/AndroidManifest.xml (debug 探针放 "
        "app/src/appDebug/AndroidManifest.xml); src/main 与 src/inrt 只声明打包应用要用的. 打包应用确实需要时, 把 `--suggest` 打印的"
        "行加进允许名单, 并在提交说明里写明理由.",
    ),
    "size": (
        "The packaged app template grew more than the limit since the baseline of tools/size/inrt-size-budget.json. Read "
        "the tables above: AutoJs6-only code, libraries or resources in the shared source sets (new packages are the usual "
        "suspects) go to the app flavor (src/app/java, src/app/res, `appImplementation` with its packages in "
        "tools/size/inrt-excluded-packages.txt). If the growth is intended, update the baseline in the same commit with "
        "`py -3.12 -I tools/size/inrt_size_gate.py --update --source \"<commit and build>\"` and give the reason in the "
        "commit message.",
        "打包应用模板比 tools/size/inrt-size-budget.json 的基线涨得超过了上限. 看上面的表: 误入共用源集的 AutoJs6 专用代码, 库或资源 "
        "(新出现的包最可疑) 移到 app 风味 (src/app/java, src/app/res, 库用 `appImplementation` 并把包名写进 "
        "tools/size/inrt-excluded-packages.txt). 增长是有意的, 就在同一个提交里用 "
        "`py -3.12 -I tools/size/inrt_size_gate.py --update --source \"<提交与构建>\"` 更新基线, 并在提交说明里写明原因.",
    ),
}


def text(key: str) -> str:
    english, chinese = HINTS[key]
    return "how to fix: %s\n  rules: %s\nzh-CN 改法: %s" % (english, RULES, chinese)


def show(key: str, stream=None) -> None:
    """Print the hint of [key] (UTF-8 on pipes); a stream that cannot encode the Chinese text gets replacement characters."""
    stream = stream or sys.stdout
    message = text(key)
    # Pipes (CI logs, the pre-push check) read UTF-8; a console writes Unicode whatever its code page.
    # zh-CN: 管道 (CI 日志, 推送前检查) 按 UTF-8 读取; 控制台不受代码页影响.
    if hasattr(stream, "reconfigure") and not stream.isatty():
        stream.flush()
        stream.reconfigure(encoding="utf-8", errors="replace")
    try:
        print(message, file=stream)
    except UnicodeEncodeError:
        encoding = getattr(stream, "encoding", None) or "ascii"
        print(message.encode(encoding, errors="replace").decode(encoding), file=stream)
