// TypeScript project sample of docs/inrt-slim/ROADMAP.md P6.13, driven by tools/inrt-slim/smoke/smoke_check.py: the host
// compiles the TypeScript of the project when it packages it, so the packaged app runs JavaScript only (it has no
// TypeScript compiler since P6.13). `launch`: this entry ran; `module`: the import of lib/value resolved.
// zh-CN: docs/inrt-slim/ROADMAP.md P6.13 的 TypeScript 项目样例, 由 tools/inrt-slim/smoke/smoke_check.py 驱动: 宿主打包时编译项目里的
// TypeScript, 打包应用只运行 JavaScript (P6.13 起它没有 TypeScript 编译器). `launch`: 本入口已运行; `module`: lib/value 的导入已解析.
import { answer } from "./lib/value";

const ctx: any = context;
const storage: any = files;
const path = String(ctx.getExternalFilesDir(null).getAbsolutePath()) + "/inrt-slim-smoke-result.json";
storage.write(path, JSON.stringify({
    packageName: String(ctx.getPackageName()),
    items: {
        launch: { ok: true, detail: "main.ts ran" },
        module: { ok: answer === 42, detail: "answer " + answer },
    },
    done: true,
}));
console.log("inrt-slim typescript answer " + answer);
