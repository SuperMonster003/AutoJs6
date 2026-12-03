# JitPack mirror

Dependencies of AutoJs6 that were published only on [JitPack](https://jitpack.io), kept in the repository in Maven repository layout. The root `build.gradle.kts` declares this directory as the exclusive repository of the modules below, so their coordinates, versions and metadata stay as they were, and the build no longer reads JitPack.

zh-CN: AutoJs6 的依赖中只在 JitPack 上发布的几项, 按 Maven 仓库布局随仓库提供. 根目录的 `build.gradle.kts` 把本目录声明为下列模块的唯一仓库, 坐标, 版本与元数据保持不变, 构建不再访问 JitPack.

| Module | Version | Used by | License | Upstream |
|---|---|---|---|---|
| `com.github.ozodrukh:CircularReveal` | 2.0.1 | circular reveal animations (both flavors) | MIT | https://github.com/ozodrukh/CircularReveal |
| `com.github.getActivity:Toaster` | 12.6 | toasts (both flavors) | Apache-2.0 | https://github.com/getActivity/Toaster |
| `com.github.getActivity:EasyWindow` | 10.3 | floating windows of Toaster (both flavors) | Apache-2.0 | https://github.com/getActivity/EasyWindow |
| `com.github.atlassian.commonmark-java:commonmark` | commonmark-parent-0.9.0 | the update dialog (app flavor) | BSD-2-Clause | https://github.com/commonmark/commonmark-java |
| `com.github.atlassian.commonmark-java:commonmark-ext-heading-anchor` | commonmark-parent-0.9.0 | the update dialog (app flavor) | BSD-2-Clause | https://github.com/commonmark/commonmark-java |
| `com.github.atlassian.commonmark-java:commonmark-parent` | commonmark-parent-0.9.0 | parent POM of the two above (its own parent, `com.atlassian.pom:central-pom:3.0.98`, is on Maven Central) | BSD-2-Clause | https://github.com/commonmark/commonmark-java |

The license texts are in `licenses/`, taken from the upstream repositories at the tags of these versions.

## Files and SHA-256

The files are byte-for-byte copies of what JitPack served on 2026-12-03; the artifacts and POMs match the copies that earlier builds had downloaded into the Gradle cache. `.gitattributes` keeps every file here out of line-ending conversion.

| File | SHA-256 |
|---|---|
| `CircularReveal-2.0.1.aar` | `515e19dbe7a471e797ed5f4bc7ab3d7988263307b0073c0daebbd249391e0d14` |
| `CircularReveal-2.0.1.pom` | `7e769c740b80b4c0a8c7d224dde83386ad86f7a7f7dce68ca436d6bd9ad886fe` |
| `Toaster-12.6.aar` | `e2882cbfdef62a9cad84162b98b9393a42c85fd7c5dc4fab4afdaef9d92765e3` |
| `Toaster-12.6.module` | `5abd80ce890909176f28e4ed1e0cf04212bd90907b57136a02ffc029b0a4611d` |
| `Toaster-12.6.pom` | `b97ce916ba3fcc36dc749597293523360dcbe008ae335bd9170209a649b26d49` |
| `EasyWindow-10.3.aar` | `aca4853a8044c7ac87cc09a70a9004d279f4e87a337403792adb554171ad0fc4` |
| `EasyWindow-10.3.module` | `d09b1fa24654cad1b5a63132eb84fa077aa0aaa511eb4dced9b64d560143abd8` |
| `EasyWindow-10.3.pom` | `3d838e62ddb20b18d90224d7d72c185f1a8ba38b61aab0d1e1732188d36eaa1d` |
| `commonmark-commonmark-parent-0.9.0.jar` | `c6a022c63e0d6028a35725e0179d056b3f6877df0542c1cc3ea8e371bb1e2ba5` |
| `commonmark-commonmark-parent-0.9.0.pom` | `e9f29174ea26aafd93b319321decf1904d271a6af00038eba13a8c7c3fae6c20` |
| `commonmark-ext-heading-anchor-commonmark-parent-0.9.0.jar` | `883ee7c30f1bb9d3cfe22b2bcbb80a3317b52786703bc9d9a8f50514ae105272` |
| `commonmark-ext-heading-anchor-commonmark-parent-0.9.0.pom` | `8e340334539a3a03e83001315347e5c18ee46deac4334494348a44e85beb3cde` |
| `commonmark-parent-commonmark-parent-0.9.0.pom` | `51d87178f20baaedf7293ce280845edac2e2dc7b91041b4e53a77e8bef70d01f` |

The other `com.github.*` dependencies of the project (`com.github.bumptech.glide:glide`, `com.github.albfernandez:juniversalchardet`, `com.github.doyaaaaaken:kotlin-csv-jvm`) are published on Maven Central and are resolved from there.
