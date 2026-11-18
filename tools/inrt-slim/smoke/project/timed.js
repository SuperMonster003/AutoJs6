// Run by the disposable timed task that main.js adds; the receipt file tells main.js it ran.
// zh-CN: 由 main.js 添加的一次性定时任务运行; 回执文件告诉 main.js 它已运行.
var file = new java.io.File(context.getExternalFilesDir(null), 'inrt-slim-smoke-timed.json');
files.write(file.getAbsolutePath(), JSON.stringify({ ran: Date.now() }));
