// Rhino probe of tools/screen-capture/device_auto_request_check.py (docs/issues/ROADMAP.md P23, D22 / D23). The runner writes
// "var CFG = {...};" in front of this file and reads the "AJ6CAP <label> ..." lines of the console.
//
// role "denier": captureScreen() twice without requestScreenCapture(), so the first call requests screen capture
// automatically (the runner denies the consent dialog) and the second one must fail at once without asking again. With
// CFG.full it then waits for the flag file "go", requests explicitly (requestScreenCapture(), the runner has allowed
// PROJECT_MEDIA so no dialog shows), captures, waits for "resume", stops screen capture and captures again (an automatic
// request, allowed again after the granted explicit one), then waits for "a-exit".
// role "joiner": requestScreenCapture(), one capture, then waits for "b-exit" (a second capturer of the shared session).
// Each attempt prints "<tag> ok ms=<ms> size=<w>x<h>" or "<tag> threw ms=<ms> <message>".
var say = function (s) {
    console.log("AJ6CAP " + CFG.label + " " + s);
};
var describe = function (e) {
    return String(e && e.message || e).slice(0, 240).replace(/\s+/g, " ");
};
var waitFlag = function (name) {
    var path = CFG.dir + "/" + name;
    var deadline = Date.now() + CFG.flagTimeoutMs;
    while (!files.exists(path)) {
        if (Date.now() > deadline) throw new Error("flag " + name + " timed out");
        sleep(200);
    }
};
var attempt = function (tag) {
    var start = Date.now();
    try {
        var image = images.captureScreen();
        say(tag + " ok ms=" + (Date.now() - start) + " size=" + image.getWidth() + "x" + image.getHeight());
        return true;
    } catch (e) {
        say(tag + " threw ms=" + (Date.now() - start) + " " + describe(e));
        return false;
    }
};
try {
    if (CFG.role === "joiner") {
        say("request " + images.requestScreenCapture());
        attempt("capture");
        say("waiting b-exit");
        waitFlag("b-exit");
    } else {
        attempt("first");
        attempt("second");
        if (CFG.full) {
            say("waiting go");
            waitFlag("go");
            say("request " + images.requestScreenCapture());
            attempt("capture");
            say("waiting resume");
            waitFlag("resume");
            images.stopScreenCapture();
            attempt("resumed");
            say("waiting a-exit");
            waitFlag("a-exit");
        }
    }
} catch (e) {
    say("error " + describe(e));
} finally {
    say("end");
}
