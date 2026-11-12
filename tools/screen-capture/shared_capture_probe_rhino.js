// Rhino participant of tools/screen-capture/device_shared_capture_check.py. The runner prepends "var CFG = {...};" (after
// a "ui" directive for the timing mode) and reads the "AJ6CAP <label> ..." lines of the console.
//
// shots mode: requestScreenCapture, then CFG.shots captureScreen calls CFG.intervalMs apart. A poller thread watches
// runtime.images.getScreenCapturer(): every capturer seen is one granted consent of this script, every capturer released
// while the script runs is one MediaProjection onStop (the probe never calls stopScreenCapture itself). When the capturer
// was stopped, captureScreen requests consent again by itself; after CFG.rerequests such requests the remaining shots are
// skipped, so the number of consent dialogs stays bounded on a phone. After CFG.maxStale captures in a row that took
// CFG.staleMs or longer (no frame arrived and captureScreen answered a copy of the previous one) the remaining shots are
// skipped as well, which bounds the run when the capture session starves without onStop. CFG.child ({path, label, delayMs}) starts that probe
// file with engines.execScript CFG.child.delayMs after the first grant (scenario B).
//
// timing mode: shows a spinning progress bar (the display keeps producing frames, the host stays top-app), requests
// consent, captures CFG.warmup times untimed, then CFG.count times timed (System.nanoTime).
(function () {
    var label = CFG.label;
    var say = function (s) {
        console.log('AJ6CAP ' + label + ' ' + s);
    };
    var rtImages = runtime.images;
    var System = java.lang.System;

    function describe(e) {
        var t = e && e.javaException ? e.javaException : e;
        var name = t && t.getClass ? t.getClass().getSimpleName() : 'Error';
        var message = String(t && t.getMessage ? t.getMessage() : e);
        return (name + ': ' + message.slice(0, 60)).replace(/\s+/g, ' ');
    }

    function shotsMode() {
        var start = Date.now();
        var seen = {};
        var capturers = 0, stops = 0;
        var finished = false;

        function track() {
            var current = rtImages.getScreenCapturer();
            if (current != null) {
                var key = String(System.identityHashCode(current));
                if (!seen[key]) {
                    seen[key] = {capturer: current, stopped: false};
                    capturers++;
                    say('capturer ' + capturers + ' at=' + (Date.now() - start));
                }
            }
            for (var k in seen) {
                var entry = seen[k];
                if (!entry.stopped && entry.capturer.isReleased()) {
                    entry.stopped = true;
                    stops++;
                    say('stopped at=' + (Date.now() - start));
                }
            }
        }

        var poller = threads.start(function () {
            while (!finished) {
                track();
                sleep(40);
            }
        });

        var ok = 0, fail = 0, skip = 0, rerequests = 0, staleRun = 0, starved = false, firstFail = '';
        var times = [];
        var spawned = !CFG.child;
        try {
            var granted = images.requestScreenCapture();
            var grantedAt = Date.now();
            say('request ' + granted + ' ms=' + (grantedAt - start));
            if (!granted) return;
            for (var i = 0; i < CFG.shots; i++) {
                if (!spawned && Date.now() - grantedAt >= CFG.child.delayMs) {
                    spawned = true;
                    engines.execScript(CFG.child.label, files.read(CFG.child.path));
                    say('spawned ' + CFG.child.label + ' at=' + (Date.now() - start));
                }
                if (starved) {
                    skip++;
                    continue;
                }
                var active = rtImages.hasActiveScreenCapturer();
                if (!active) {
                    if (rerequests >= CFG.rerequests) {
                        skip++;
                        sleep(CFG.intervalMs);
                        continue;
                    }
                    rerequests++;
                    say('rerequest ' + rerequests + ' at=' + (Date.now() - start));
                }
                var t = Date.now();
                try {
                    if (images.captureScreen() == null) throw new Error('null image');
                    // Shots that waited for a consent dialog are not timed.
                    var ms = Date.now() - t;
                    if (active) times.push(ms);
                    ok++;
                    staleRun = active && ms >= CFG.staleMs ? staleRun + 1 : 0;
                    if (staleRun >= CFG.maxStale) {
                        starved = true;
                        say('starved at=' + (Date.now() - start));
                    }
                } catch (e) {
                    fail++;
                    if (!firstFail) firstFail = describe(e);
                }
                sleep(CFG.intervalMs);
            }
        } catch (e) {
            say('error ' + describe(e));
        } finally {
            finished = true;
            try {
                poller.join(500);
            } catch (e) {
                // The poller is a daemon of this script and ends with it.
            }
            track();
            say('times ' + times.join(','));
            say('summary ok=' + ok + ' fail=' + fail + ' skip=' + skip + ' rerequests=' + rerequests
                + ' capturers=' + capturers + ' stops=' + stops + ' firstFail=' + (firstFail || '-'));
            say('end');
        }
    }

    function timingMode() {
        try {
            var granted = images.requestScreenCapture();
            say('request ' + granted);
            if (!granted) return;
            sleep(CFG.settleMs);
            for (var i = 0; i < CFG.warmup; i++) images.captureScreen();
            say('timing-start');
            var times = [], fail = 0, firstFail = '';
            for (var j = 0; j < CFG.count; j++) {
                var t = System.nanoTime();
                try {
                    if (images.captureScreen() == null) throw new Error('null image');
                    times.push(((System.nanoTime() - t) / 1e4 | 0) / 100);
                } catch (e) {
                    fail++;
                    if (!firstFail) firstFail = describe(e);
                }
            }
            say('timing-end');
            say('times ' + times.join(','));
            say('summary ok=' + times.length + ' fail=' + fail + ' firstFail=' + (firstFail || '-'));
        } catch (e) {
            say('error ' + describe(e));
        } finally {
            say('end');
            ui.post(function () {
                exit();
            });
        }
    }

    if (CFG.mode === 'timing') {
        ui.layout('<frame bg="#ffffff"><progressbar indeterminate="true" layout_width="240dp" layout_height="240dp" layout_gravity="center"/></frame>');
        threads.start(timingMode);
    } else {
        shotsMode();
    }
})();
