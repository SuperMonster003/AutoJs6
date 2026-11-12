// Rhino participant of tools/screen-capture/device_capture_notice_check.py. The runner writes "var CFG = {...};" in front of
// this file and reads the "AJ6CAP <label> ..." lines of the console.
//
// requestScreenCapture (with CFG.orientation when given), then CFG.shots captureScreen calls CFG.intervalMs apart. Whenever
// the answer of images.getScreenCaptureOptions() changes, one "options" line reports shared (the bean property of isShared),
// isShared(), participants() and orientation(). A capture of a session that a newer request replaced requests screen capture
// again with the default options inside captureScreen (Q2 / Q7 (a)).
var say = function (s) {
    console.log("AJ6CAP " + CFG.label + " " + s);
};
var describe = function (e) {
    return String(e && e.message || e).slice(0, 96).replace(/\s+/g, " ");
};
var optionsLine = function () {
    var o = images.getScreenCaptureOptions();
    if (!o) return "null";
    return "shared=" + o.shared + " sharedType=" + typeof o.shared + " isShared=" + o.isShared()
        + " participants=" + o.participants() + " orientation=" + o.orientation();
};
var ok = 0, fail = 0;
try {
    var granted = CFG.orientation ? images.requestScreenCapture({ orientation: CFG.orientation }) : images.requestScreenCapture();
    say("request " + granted);
    var last = "";
    for (var i = 0; i < CFG.shots; i++) {
        try {
            if (images.captureScreen()) ok++; else fail++;
        } catch (e) {
            fail++;
            say("fail " + describe(e));
        }
        var now = optionsLine();
        if (now !== last) {
            say("options " + now);
            last = now;
        }
        sleep(CFG.intervalMs);
    }
} catch (e) {
    say("error " + describe(e));
} finally {
    say("summary ok=" + ok + " fail=" + fail);
    say("end");
}
