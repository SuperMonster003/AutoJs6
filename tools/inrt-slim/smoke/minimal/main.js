// Minimal packaged sample of docs/inrt-slim/ROADMAP.md (S6 size baseline): one script, no library, default options.
// zh-CN: docs/inrt-slim/ROADMAP.md 的最小样例 (S6 体积基线): 只有一个脚本, 无附加库, 默认选项.
var file = new java.io.File(context.getExternalFilesDir(null), 'inrt-slim-smoke-result.json');
files.write(file.getAbsolutePath(), JSON.stringify({
    sdk: android.os.Build.VERSION.SDK_INT,
    packageName: String(context.getPackageName()),
    items: { launch: { ok: true, detail: 'main.js ran' } },
    done: true,
}));
