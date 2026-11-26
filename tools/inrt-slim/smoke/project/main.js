"ui";

// Packaged app smoke of docs/inrt-slim/ROADMAP.md P0.4, driven by tools/inrt-slim/smoke/smoke_check.py.
// Every item is written to <external files>/inrt-slim-smoke-result.json as soon as it is known; `done` ends the run.
// The driver grants the overlay, notification and accessibility access before the launch and checks the activity
// that app.startActivity('console') opens.
// zh-CN: docs/inrt-slim/ROADMAP.md P0.4 的打包应用冒烟, 由 tools/inrt-slim/smoke/smoke_check.py 驱动. 每一项一有结果就写入
// <外部文件目录>/inrt-slim-smoke-result.json, `done` 表示结束. 驱动脚本在启动前授予悬浮窗, 通知与无障碍权限,
// 并核对 app.startActivity('console') 打开的活动.

var MARKER = 'inrt-slim-smoke-marker';
var NOTICE = 'inrt-slim-smoke-notice-' + Date.now();
var resultFile = new java.io.File(context.getExternalFilesDir(null), 'inrt-slim-smoke-result.json');
var timedFile = new java.io.File(context.getExternalFilesDir(null), 'inrt-slim-smoke-timed.json');
var result = {
    sdk: android.os.Build.VERSION.SDK_INT,
    packageName: String(context.getPackageName()),
    started: Date.now(),
    items: {},
    done: false,
};

function save() {
    var writer = new java.io.OutputStreamWriter(new java.io.FileOutputStream(resultFile), 'UTF-8');
    try {
        writer.write(JSON.stringify(result));
    } finally {
        writer.close();
    }
}

function record(name, ok, detail) {
    result.items[name] = { ok: !!ok, detail: String(detail === undefined ? '' : detail).slice(0, 300) };
    save();
}

function attempt(name, body) {
    try {
        body();
    } catch (e) {
        record(name, false, 'throws ' + e);
    }
}

// The first Java throwable of class [type] behind the script error [e] (its Java or Rhino exception, then their causes), or null.
// zh-CN: 脚本错误 [e] 背后第一个 [type] 类的 Java 异常 (先看其 Java 或 Rhino 异常, 再看它们的 cause), 没有时为 null.
function causeOf(e, type) {
    var roots = [e && e.javaException, e && e.rhinoException, e instanceof java.lang.Throwable ? e : null];
    for (var i = 0; i < roots.length; i++) {
        for (var t = roots[i], depth = 0; t && depth < 8; t = t.getCause(), depth++) {
            if (t instanceof type) {
                return t;
            }
        }
    }
    return null;
}

// Whether this app declares a service; the build page may leave them out (docs/inrt-slim/ROADMAP.md P1.5).
// zh-CN: 本应用是否声明了某个服务; 打包页可以不声明它们 (docs/inrt-slim/ROADMAP.md P1.5).
function serviceDeclared(className) {
    try {
        context.getPackageManager().getServiceInfo(new android.content.ComponentName(context.getPackageName(), className),
            android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS);
        return true;
    } catch (e) {
        return false;
    }
}

// Runs [body], which must throw the error of an undeclared service. zh-CN: 运行 [body], 它应抛出服务未声明的错误.
function expectUndeclaredError(name, body) {
    try {
        body();
        record(name, false, 'no error');
    } catch (e) {
        var message = String(e);
        record(name, /declare|\u58f0\u660e/i.test(message), 'throws ' + message);
    }
}

var A11Y_DECLARED = serviceDeclared('org.autojs.autojs.core.accessibility.AccessibilityServiceUsher');
var LISTENER_DECLARED = serviceDeclared('org.autojs.autojs.core.notification.NotificationListenerService');
result.declared = { accessibility: A11Y_DECLARED, notificationListener: LISTENER_DECLARED };

function waitUntil(test, timeout) {
    var deadline = Date.now() + timeout;
    while (Date.now() < deadline) {
        if (test()) {
            return true;
        }
        sleep(250);
    }
    return test();
}

timedFile.delete();
save();

ui.layout(
    <vertical padding="16">
        <text id="marker" text="inrt-slim-smoke-marker" textSize="18sp"/>
        <img id="icon" src="@drawable/ic_android_black_48dp" w="48" h="48"/>
        <webview id="web" w="*" h="160"/>
    </vertical>
);

// Layout from XML and a drawable referenced by name (the package of the resource table is the packaged app's).
// zh-CN: XML 布局与按名字引用的 drawable (资源表的包名是打包应用自己的).
attempt('uiDrawable', function () {
    var id = context.getResources().getIdentifier('ic_android_black_48dp', 'drawable', context.getPackageName());
    var drawable = ui.icon.getDrawable();
    record('uiDrawable', id !== 0 && drawable != null && String(ui.marker.getText()) === MARKER,
        'id 0x' + java.lang.Integer.toHexString(id) + ', drawable ' + (drawable != null));
});

// A JavaAdapter subclass of android.webkit.WebViewClient (class generated and dexed at runtime).
// zh-CN: 继承 android.webkit.WebViewClient 的 JavaAdapter (运行时生成类并转换为 dex).
var pageFinished = null;
attempt('webViewClient', function () {
    var client = new JavaAdapter(android.webkit.WebViewClient, {
        onPageFinished: function (view, url) {
            pageFinished = String(url);
        },
    });
    result.webViewClientClass = String(client.getClass().getName());
    ui.web.setWebViewClient(client);
    ui.web.loadData('<html><body>' + MARKER + '</body></html>', 'text/html', 'utf-8');
});

threads.start(function () {
    // A disposable timed task running timed.js of the project about 20 s later.
    // zh-CN: 约 20 秒后运行项目内 timed.js 的一次性定时任务.
    attempt('timedTask', function () {
        var task = tasks.addDisposableTask({ path: files.path('./timed.js'), date: Date.now() + 20000 });
        result.timedTaskId = String(task && task.id);
        save();
    });

    // JavaAdapter over an abstract class. zh-CN: 抽象类的 JavaAdapter.
    attempt('javaAdapterAbstract', function () {
        var ran = false;
        var task = new JavaAdapter(java.util.TimerTask, {
            run: function () {
                ran = true;
            },
        });
        task.run();
        record('javaAdapterAbstract', ran, String(task.getClass().getName()));
    });

    // runtime.loadJar of a jar inside the project (converted to dex at runtime).
    // zh-CN: runtime.loadJar 加载项目内的 jar (运行时转换为 dex).
    attempt('loadJar', function () {
        // At the project root: MIUI refuses `adb push` into nested directories below Android/data.
        // zh-CN: 放在项目根目录: MIUI 拒绝 `adb push` 到 Android/data 下的多级目录.
        var jar = files.path('./inrt-slim-smoke.jar');
        runtime.loadJar(jar);
        var value = String(new Packages.org.autojs.inrtslim.SmokeJar().echo('ok'));
        record('loadJar', value === 'smoke-jar:ok', value);
    });

    // runtime.loadAar of an AAR inside the project (packaging converts its classes.jar to DEX, P2.5).
    // zh-CN: runtime.loadAar 加载项目内的 AAR (打包时把其中的 classes.jar 转换为 DEX, P2.5).
    attempt('loadAar', function () {
        runtime.loadAar(files.path('./inrt-slim-smoke.aar'));
        var value = String(new Packages.org.autojs.inrtslim.SmokeAar().echo('ok'));
        record('loadAar', value === 'smoke-aar:ok', value);
    });

    // runtime.loadJar of a jar of class files that only appears at runtime: loaded where the app has D8 ("Runtime DEX
    // compilation"), refused with the error that names the file where it has not (docs/inrt-slim/ROADMAP.md P2.2).
    // zh-CN: runtime.loadJar 加载运行时才出现的含 class 文件的 jar: 应用带 D8 ("运行时 DEX 编译") 时加载成功, 不带时以给出该文件的错误拒绝.
    attempt('loadJarRuntime', function () {
        var d8 = Packages.org.autojs.autojs.rhino.ClassFileDexer.isD8Available();
        var jar = new java.io.File(context.getCacheDir(), 'inrt-slim-smoke-runtime.jar');
        files.copy(files.path('./inrt-slim-smoke-runtime.bin'), jar.getAbsolutePath());
        try {
            runtime.loadJar(jar.getAbsolutePath());
        } catch (e) {
            var cause = e.javaException && e.javaException.getCause();
            var refused = cause instanceof Packages.org.autojs.autojs.rhino.RuntimeDexCompilationUnavailableException
                && String(cause.getMessage()).indexOf(String(jar.getAbsolutePath())) >= 0;
            record('loadJarRuntime', !d8 && refused, 'D8 ' + (d8 ? 'present' : 'absent') + ', refused: ' + (cause ? cause.getMessage() : e));
            return;
        }
        var loaded = String(new Packages.org.autojs.inrtslim.SmokeRuntimeJar().echo('ok'));
        record('loadJarRuntime', d8 && loaded === 'smoke-runtime-jar:ok', 'D8 ' + (d8 ? 'present' : 'absent') + ', loaded: ' + loaded);
    });

    // runtime.loadJarWithClasspath of a jar compiled against another jar, both written at runtime: where the app has D8
    // ("Runtime DEX compilation") it compiles the program jar locally with that classpath, as before P6.13 (the packaged app
    // has no DEX compiler plugin client since then); where not, it is refused with the error that names the program jar
    // (docs/inrt-slim/ROADMAP.md P6.13). The classpath jar is a compile-time input only and is not loaded, so the program
    // class uses its inlined constant only (jar-src/SmokeClasspathProgram.java).
    // zh-CN: runtime.loadJarWithClasspath 加载依赖另一个 jar 编译的 jar, 两者都在运行时写出: 应用带 D8 ("运行时 DEX 编译") 时带着该 classpath
    // 在本地编译程序 jar, 与 P6.13 之前相同 (此后打包应用没有 DEX 编译插件客户端); 不带时以给出程序 jar 的错误拒绝 (docs/inrt-slim/ROADMAP.md P6.13).
    // classpath jar 只是编译期输入, 不会被加载, 所以程序类只用它被内联的常量 (jar-src/SmokeClasspathProgram.java).
    attempt('loadJarWithClasspath', function () {
        var d8 = Packages.org.autojs.autojs.rhino.ClassFileDexer.isD8Available();
        var base = new java.io.File(context.getCacheDir(), 'inrt-slim-smoke-cp-base.jar');
        var program = new java.io.File(context.getCacheDir(), 'inrt-slim-smoke-cp-program.jar');
        files.copy(files.path('./inrt-slim-smoke-cp-base.bin'), base.getAbsolutePath());
        files.copy(files.path('./inrt-slim-smoke-cp-program.bin'), program.getAbsolutePath());
        try {
            runtime.loadJarWithClasspath(program.getAbsolutePath(), base.getAbsolutePath());
        } catch (e) {
            var refusal = causeOf(e, Packages.org.autojs.autojs.rhino.RuntimeDexCompilationUnavailableException);
            var refused = refusal !== null && String(refusal.getMessage()).indexOf(String(program.getAbsolutePath())) >= 0;
            record('loadJarWithClasspath', !d8 && refused, 'D8 ' + (d8 ? 'present' : 'absent') + ', refused: ' + (refusal ? refusal.getMessage() : e));
            return;
        }
        var loaded = String(new Packages.org.autojs.inrtslim.SmokeClasspathProgram().echo('ok'));
        record('loadJarWithClasspath', d8 && loaded === 'smoke-classpath-jar:ok', 'D8 ' + (d8 ? 'present' : 'absent') + ', loaded: ' + loaded);
    });

    // runtime.loadJarWithR8 and runtime.retraceR8Stack throw "only available in AutoJs6" with the R8_COMPILER feature: the R8
    // compiler plugin client is in AutoJs6 only (docs/inrt-slim/ROADMAP.md P6.13, D39).
    // zh-CN: runtime.loadJarWithR8 与 runtime.retraceR8Stack 抛出带 R8_COMPILER 的 "只在 AutoJs6 中可用": R8 编译插件的客户端只在 AutoJs6 中
    // (docs/inrt-slim/ROADMAP.md P6.13, D39).
    attempt('r8Unavailable', function () {
        var jar = files.path('./inrt-slim-smoke.jar');
        var calls = {
            loadJarWithR8: function () {
                runtime.loadJarWithR8(jar, ['-keep class org.autojs.inrtslim.** { *; }']);
            },
            retraceR8Stack: function () {
                runtime.retraceR8Stack('at a.a(SourceFile:1)', files.path('./mapping.txt'), files.path('./retrace-metadata.json'));
            },
        };
        var details = [];
        var ok = true;
        Object.keys(calls).forEach(function (name) {
            try {
                calls[name]();
                ok = false;
                details.push(name + ' returned');
            } catch (e) {
                var error = causeOf(e, Packages.org.autojs.autojs.runtime.exception.PackagedAppUnavailableException);
                var feature = error ? String(error.getFeature()) : 'none';
                ok = ok && feature === 'R8_COMPILER';
                details.push(name + ': ' + feature + (error ? '' : ' (' + e + ')'));
                if (name === 'loadJarWithR8') {
                    details.push(String(error ? error.getMessage() : e));
                }
            }
        });
        record('r8Unavailable', ok, details.join('; '));
    });

    // A JVM source file (`.java`) launched like engines.execScriptFile launches it ends with "only available in AutoJs6" and
    // the JVM_SOURCE feature, reported to the execution listener, instead of failing silently or crashing: the JVM source
    // engine is in AutoJs6 only (docs/inrt-slim/ROADMAP.md P6.27, D58). The driver expects it with --jvm-source.
    // zh-CN: 像 engines.execScriptFile 那样启动的 JVM 源码文件 (`.java`) 以带 JVM_SOURCE 的 "只在 AutoJs6 中可用" 结束, 并报给执行监听器,
    // 而不是静默失败或崩溃: JVM 源码引擎只在 AutoJs6 中 (docs/inrt-slim/ROADMAP.md P6.27, D58). 驱动脚本在 --jvm-source 时要求通过.
    attempt('jvmSourceUnavailable', function () {
        var file = new java.io.File(context.getCacheDir(), 'Main.java');
        files.write(file.getAbsolutePath(), 'public class Main { public static void main(String[] args) { System.out.println("inrt-slim"); } }');
        var source = Packages.org.autojs.autojs.script.ScriptLaunchSourceFactory.createPathLaunch(file.getAbsolutePath()).getSource();
        var isJvm = source instanceof Packages.org.autojs.autojs.script.JvmFileSource;
        var outcome = null;
        var listener = new Packages.org.autojs.autojs.execution.ScriptExecutionListener({
            onStart: function (execution) {
            },
            onSuccess: function (execution, value) {
                outcome = { error: null };
            },
            onException: function (execution, e) {
                outcome = { error: e };
            },
        });
        Packages.org.autojs.autojs.engine.ScriptEngineService.getInstance()
            .execute(source, listener, new Packages.org.autojs.autojs.execution.ExecutionConfig());
        if (!waitUntil(function () {
            return outcome !== null;
        }, 15000)) {
            record('jvmSourceUnavailable', false, 'source ' + source.getClass().getSimpleName() + ', no result after 15 s');
            return;
        }
        var error = causeOf(outcome.error, Packages.org.autojs.autojs.runtime.exception.PackagedAppUnavailableException);
        var feature = error ? String(error.getFeature()) : 'none';
        record('jvmSourceUnavailable', isJvm && feature === 'JVM_SOURCE', 'source ' + source.getClass().getSimpleName()
            + ', ' + feature + ': ' + (error ? error.getMessage() : outcome.error));
    });

    // The docs example of a project that brings its own ZXing core jar (doc site api/scriptingJava.md "打包应用不包含的库",
    // docs/inrt-slim/ROADMAP.md D51 / Q106 C): only when the driver put libs/core-3.4.1.jar into the project (--zxing-jar).
    // zh-CN: 项目自带 ZXing 核心 jar 的文档示例 (文档站 api/scriptingJava.md "打包应用不包含的库", docs/inrt-slim/ROADMAP.md D51 / Q106 C):
    // 仅当驱动脚本把 libs/core-3.4.1.jar 放进项目时 (--zxing-jar).
    if (files.exists('./libs/core-3.4.1.jar')) {
        attempt('zxing', function () {
            runtime.loadJar('./libs/core-3.4.1.jar');
            var matrix = new com.google.zxing.MultiFormatWriter().encode('AutoJs6', com.google.zxing.BarcodeFormat.QR_CODE, 240, 240);
            record('zxing', matrix.getWidth() === 240 && matrix.getHeight() === 240, matrix.getWidth() + ' x ' + matrix.getHeight());
        });
    }

    attempt('webViewClient', function () {
        var finished = waitUntil(function () {
            return pageFinished !== null;
        }, 15000);
        record('webViewClient', finished, result.webViewClientClass + ', onPageFinished ' + pageFinished);
    });

    // Without the service declared, auto() and selectors throw (P1.5). zh-CN: 未声明服务时 auto() 与选择器抛出错误 (P1.5).
    if (!A11Y_DECLARED) {
        expectUndeclaredError('accessibilityUndeclared', function () {
            auto();
        });
        expectUndeclaredError('accessibilitySelectorUndeclared', function () {
            text(MARKER).findOne(3000);
        });
    }

    // Accessibility selector on the marker of this layout. zh-CN: 用无障碍选择器找到本布局的标记文本.
    if (A11Y_DECLARED) attempt('accessibilitySelector', function () {
        var since = Date.now();
        var running = waitUntil(function () {
            return auto.service != null;
        }, 30000);
        if (!running) {
            record('accessibilitySelector', false, 'accessibility service not running after 30 s');
            return;
        }
        var found = text(MARKER).findOne(8000);
        record('accessibilitySelector', found != null, (found ? 'found ' + found.className() : 'not found')
            + ', service after ' + (Date.now() - since) + ' ms');
    });

    // Floating window. zh-CN: 悬浮窗.
    attempt('floaty', function () {
        if (!floaty.checkPermission()) {
            record('floaty', false, 'no overlay permission');
            return;
        }
        var window = floaty.rawWindow(<frame><text id="label" text="inrt-slim-smoke-floaty"/></frame>);
        sleep(800);
        var shown = String(window.label.getText()) === 'inrt-slim-smoke-floaty' && window.getWidth() > 0;
        var size = window.getWidth() + 'x' + window.getHeight();
        window.close();
        record('floaty', shown, 'window ' + size);
    });

    // Layout inspection (docs/inrt-slim/ROADMAP.md D23): the broadcast opens the bounds window over this page, and its menu
    // has no "generate code", which only the host offers. The window and its menu are read by reflection (the template is
    // not minified). The driver expects it with --layout-inspection (templates from D23 on).
    // zh-CN: 布局分析 (docs/inrt-slim/ROADMAP.md D23): 广播在本页面上打开布局范围窗口, 其菜单里没有只有宿主提供的 "生成代码".
    // 窗口与菜单经反射读取 (模板未混淆). 驱动脚本在 --layout-inspection 时 (D23 起的模板) 要求通过.
    if (A11Y_DECLARED) attempt('layoutInspection', function () {
        if (auto.service == null || !floaty.checkPermission()) {
            record('layoutInspection', false, 'needs the accessibility service and the overlay permission');
            return;
        }
        var loader = context.getClassLoader();
        var accessible = function (member) {
            member.setAccessible(true);
            return member;
        };
        var windowsField = accessible(loader.loadClass('org.autojs.autojs.ui.enhancedfloaty.FloatyService').getDeclaredField('windows'));
        var boundsClass = loader.loadClass('org.autojs.autojs.ui.floating.layoutinspector.LayoutBoundsFloatyWindow');
        var layoutClass = loader.loadClass('org.autojs.autojs.ui.floating.LayoutFloatyWindow');
        var actionsGetter = accessible(layoutClass.getDeclaredMethod('getPopMenuActions'));
        var menuGetter = accessible(layoutClass.getDeclaredMethod('getBubblePopMenu'));
        var contextField = accessible(layoutClass.getDeclaredField('context'));
        var listField = accessible(loader.loadClass('org.autojs.autojs.ui.widget.BubblePopupMenu').getDeclaredField('mRecyclerView'));
        var dataField = accessible(loader.loadClass('org.autojs.autojs.ui.widget.SimpleRecyclerViewAdapter').getDeclaredField('mDataList'));
        var findWindow = function () {
            var windows = windowsField.get(null);
            var iterator = windows == null ? null : windows.iterator();
            while (iterator != null && iterator.hasNext()) {
                var candidate = iterator.next();
                if (boundsClass.isInstance(candidate)) {
                    return candidate;
                }
            }
            return null;
        };
        var since = Date.now();
        app.sendBroadcast('inspect_layout_bounds');
        var window = null;
        var opened = waitUntil(function () {
            return (window = findWindow()) != null;
        }, 15000);
        if (!opened) {
            record('layoutInspection', false, 'no bounds window 15 s after the broadcast');
            return;
        }
        var opening = Date.now() - since;
        var outcome = null;
        ui.post(function () {
            try {
                var windowContext = contextField.get(window);
                var actions = actionsGetter.invoke(window);
                var generateTitle = null;
                var firstTitle = null;
                for (var i = 0; i < actions.size(); i++) {
                    var pair = actions.get(i);
                    if (pair == null) {
                        continue;
                    }
                    var title = String(windowContext.getString(Number(pair.getFirst())));
                    if (String(pair.getSecond().getName()) === 'generateCode') {
                        generateTitle = title;
                    }
                    if (firstTitle === null) {
                        firstTitle = title;
                    }
                }
                var data = dataField.get(listField.get(menuGetter.invoke(window)).getAdapter());
                var titles = [];
                for (var j = 0; j < data.size(); j++) {
                    titles.push(String(data.get(j)));
                }
                outcome = { generateTitle: generateTitle, firstTitle: firstTitle, titles: titles };
            } catch (e) {
                outcome = { error: String(e) };
            }
        });
        waitUntil(function () {
            return outcome !== null;
        }, 8000);
        ui.post(function () {
            window.close();
        });
        var closed = waitUntil(function () {
            return findWindow() == null;
        }, 5000);
        if (outcome === null || outcome.error) {
            record('layoutInspection', false, 'menu not read: ' + (outcome ? outcome.error : 'timed out'));
            return;
        }
        var offered = outcome.titles.indexOf(outcome.generateTitle) >= 0;
        var ok = outcome.generateTitle !== null && !offered && outcome.titles.indexOf(outcome.firstTitle) >= 0 && closed;
        record('layoutInspection', ok, 'window after ' + opening + ' ms, menu of ' + outcome.titles.length + ' items '
            + (offered ? 'offers' : 'without') + ' "' + outcome.generateTitle + '"' + (closed ? '' : ', window not closed'));
    });

    if (!LISTENER_DECLARED) {
        expectUndeclaredError('notificationListenerUndeclared', function () {
            events.observeNotification();
        });
    }

    // Notification listener: the app posts a notice and reads it back. zh-CN: 通知监听: 应用发出通知并读回.
    if (LISTENER_DECLARED) attempt('notificationListener', function () {
        var seen = null;
        events.observeNotification();
        events.onNotification(function (notification) {
            var content = String(notification.getText());
            if (content.indexOf(NOTICE) >= 0) {
                seen = String(notification.getPackageName());
            }
        });
        sleep(500);
        notice('inrt-slim smoke', NOTICE);
        var received = waitUntil(function () {
            return seen !== null;
        }, 15000);
        record('notificationListener', received, received ? 'from ' + seen : 'not received');
    });

    attempt('timedTask', function () {
        if (!result.timedTaskId) {
            return;
        }
        var ran = waitUntil(function () {
            return timedFile.exists();
        }, 45000);
        record('timedTask', ran, ran ? files.read(timedFile.getAbsolutePath()) : 'timed.js did not run (task ' + result.timedTaskId + ')');
    });

    // Activity short forms of a packaged app (docs/inrt-slim/ROADMAP.md D6, P1.2): the four groups of host pages throw an
    // error that names the short form. The driver expects it with --packaged-short-forms (templates from P1.2 on).
    // zh-CN: 打包应用的页面简称 (docs/inrt-slim/ROADMAP.md D6, P1.2): 四组宿主页面抛出含该简称的错误. 驱动脚本在
    // --packaged-short-forms 时 (P1.2 起的模板) 要求通过.
    attempt('startActivityHostOnly', function () {
        var names = ['homepage', 'home', 'documentation', 'docs', 'doc', 'about', 'build'];
        var wrong = [];
        names.forEach(function (name) {
            try {
                app.startActivity(name);
                wrong.push(name + ' opened');
            } catch (e) {
                if (String(e).indexOf('"' + name + '"') < 0) {
                    wrong.push(name + ': ' + e);
                }
            }
        });
        record('startActivityHostOnly', wrong.length === 0, wrong.length ? wrong.join('; ') : 'all ' + names.length + ' threw with the name');
    });

    // settings opens the packaged app's own settings page (D6). zh-CN: settings 打开打包应用自己的设置页 (D6).
    attempt('startActivitySettings', function () {
        app.startActivity('settings');
        var manager = context.getSystemService(android.content.Context.ACTIVITY_SERVICE);
        var top = 'none';
        var opened = waitUntil(function () {
            var tasks = manager.getAppTasks();
            for (var i = 0; i < tasks.size(); i++) {
                var activity = tasks.get(i).getTaskInfo().topActivity;
                if (activity) {
                    top = String(activity.getClassName());
                    if (/\.SettingsActivity$/.test(top)) {
                        return true;
                    }
                }
            }
            return false;
        }, 8000);
        record('startActivitySettings', opened && top === 'org.autojs.autojs.inrt.SettingsActivity', 'top ' + top);
    });

    // Last: it leaves this activity. The driver checks the activity on top. zh-CN: 最后一项, 会离开本页面; 由驱动脚本核对顶层活动.
    attempt('startActivityConsole', function () {
        app.startActivity('console');
        record('startActivityConsole', true, 'returned');
    });
    result.done = true;
    result.finished = Date.now();
    save();
});
