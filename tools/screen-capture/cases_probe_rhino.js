// Rhino participant of tools/screen-capture/device_capture_cases_check.py. The runner writes "var CFG = {...};" in front of
// this file and reads the "AJ6CAP <label> ..." lines of the console.
//
// Every mode requests screen capture first (CFG.isAsync adds {isAsync: true}) and a poller thread reports the capturers it
// sees ("capturer N") and the ones released while the script runs ("stopped": the probe never calls stopScreenCapture, so a
// release means the system or a newer request stopped the session).
//   shots   CFG.shots captureScreen calls CFG.intervalMs apart; with CFG.tryRecord the first shot is followed by a
//           video.record call that is expected to be refused ("record-refused <message>").
//   record  video.record(CFG.recordPath) for CFG.recordMs, one captureScreen per second meanwhile, then stop() and report the
//           size of the saved file ("recorded size=N").
//   async   counts the screen_capture events of the asynchronous session for CFG.asyncMs ("events N" once a second).
//   stop    one captureScreen per second until the session is stopped from outside (the notification or status bar
//           "stop" of the system, confirmed by a person) or CFG.waitMs passed, then CFG.after captureScreen calls; each of
//           them requests screen capture again when needed (Images.captureScreen, Q7 (a)).
//   cache   the frame slot around a recording (P7.3, T19): captures on a still screen until the slot holds a frame, one
//           capture right before video.record and one right after it, one right before stop() (after CFG.recordMs) and
//           one right after it. Reports ("cache ...") whether the slot was void right after the start and the stop, whether
//           the captures during the recording were taken, and, for the capture after the stop, whether the slot took a new
//           frame (sequence) composed after stop() was called (Image.getTimestamp, CLOCK_MONOTONIC as uptimeMillis).
(function () {
    var label = CFG.label;
    var say = function (s) {
        console.log('AJ6CAP ' + label + ' ' + s);
    };
    var rtImages = runtime.images;
    var System = java.lang.System;
    var start = Date.now();
    var seen = {};
    var capturers = 0, stops = 0, finished = false;

    function describe(e) {
        var t = e && e.javaException ? e.javaException : e;
        var message = String(t && t.getMessage ? t.getMessage() : (e && e.message || e));
        return message.slice(0, 160).replace(/\s+/g, ' ');
    }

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

    var ok = 0, fail = 0, firstFail = '', extra = '';

    function shot() {
        try {
            var img = images.captureScreen();
            if (img == null) throw new Error('null image');
            ok++;
        } catch (e) {
            fail++;
            if (!firstFail) firstFail = describe(e);
        }
    }

    try {
        var granted = CFG.isAsync ? images.requestScreenCapture({isAsync: true}) : images.requestScreenCapture();
        say('request ' + granted + ' ms=' + (Date.now() - start));
        if (!granted) return;
        if (CFG.mode === 'shots') {
            for (var i = 0; i < CFG.shots; i++) {
                shot();
                if (i === 0 && CFG.tryRecord) {
                    try {
                        var other = video.record(CFG.recordPath);
                        say('record-started');
                        other.cancel();
                    } catch (e) {
                        say('record-refused ' + describe(e));
                    }
                }
                sleep(CFG.intervalMs);
            }
        } else if (CFG.mode === 'record') {
            var rec = video.record(CFG.recordPath);
            say('recording at=' + (Date.now() - start));
            var until = Date.now() + CFG.recordMs;
            while (Date.now() < until) {
                shot();
                sleep(1000);
            }
            rec.stop();
            var file = new java.io.File(CFG.recordPath);
            say('recorded size=' + (file.exists() ? file.length() : -1));
            extra = ' recorded=' + (file.exists() ? file.length() : -1);
        } else if (CFG.mode === 'cache') {
            var SystemClock = android.os.SystemClock;
            var frameField = function (target, name) {
                var f = target.getClass().getDeclaredField(name);
                f.setAccessible(true);
                return f.get(target);
            };
            // The composition time of the frame in the slot (ScreenCaptureFrames.slot, a Held since P8), -1 without one.
            var slotComposedAt = function (frames) {
                var held = frameField(frames, 'slot');
                return held === null ? -1 : frameField(held, 'composedAt');
            };
            var frames = frameField(rtImages.getScreenCapturer(), 'mFrames');
            var warm = 0;
            while (warm < 10 && !frames.getHasFrame()) {
                shot();
                warm++;
                sleep(300);
            }
            shot();
            var heldBefore = frames.getHasFrame();
            var sequenceBefore = frames.getSequence();
            var cachedComposedAt = slotComposedAt(frames);
            var startCalledAt = SystemClock.uptimeMillis();
            var cacheRec = video.record(CFG.recordPath);
            var voidAtStart = !frames.getHasFrame();
            say('recording at=' + (Date.now() - start));
            var okBefore = ok;
            shot();
            sleep(CFG.recordMs);
            shot();
            var recordedShots = ok - okBefore;
            var stopCalledAt = SystemClock.uptimeMillis();
            cacheRec.stop();
            var voidAtStop = !frames.getHasFrame();
            var sequenceAtStop = frames.getSequence();
            shot();
            var sequenceAfter = frames.getSequence();
            var composedAfter = slotComposedAt(frames);
            var cacheFile = new java.io.File(CFG.recordPath);
            say('cache heldBefore=' + heldBefore + ' warm=' + warm + ' voidAtStart=' + voidAtStart + ' recordedShots=' + recordedShots
                + ' voidAtStop=' + voidAtStop + ' newFrameAfterStop=' + (sequenceAfter > sequenceAtStop && sequenceAfter > sequenceBefore)
                + ' composedAfterStop=' + (composedAfter >= stopCalledAt) + ' cachedBeforeStart=' + (cachedComposedAt < startCalledAt)
                + ' afterStopAgeMs=' + (SystemClock.uptimeMillis() - composedAfter) + ' sequence=' + sequenceBefore + '/' + sequenceAtStop
                + '/' + sequenceAfter);
            extra = ' recorded=' + (cacheFile.exists() ? cacheFile.length() : -1);
        } else if (CFG.mode === 'async') {
            var events = 0;
            images.on('screen_capture', function () {
                events++;
            });
            var stopAt = Date.now() + CFG.asyncMs;
            while (Date.now() < stopAt) {
                sleep(1000);
                say('events ' + events + ' at=' + (Date.now() - start));
            }
            extra = ' events=' + events;
        } else if (CFG.mode === 'stop') {
            var waitUntil = Date.now() + CFG.waitMs;
            while (stops === 0 && Date.now() < waitUntil) {
                shot();
                sleep(1000);
            }
            var before = ok;
            say('after-stop stops=' + stops + ' at=' + (Date.now() - start));
            for (var j = 0; j < CFG.after; j++) {
                shot();
                sleep(500);
            }
            extra = ' before=' + before + ' after=' + (ok - before);
        }
    } catch (e) {
        say('error ' + describe(e));
    } finally {
        finished = true;
        try {
            poller.join(500);
        } catch (e) {
            // The poller ends with the script.
        }
        track();
        say('summary ok=' + ok + ' fail=' + fail + ' capturers=' + capturers + ' stops=' + stops + extra + ' firstFail=' + firstFail);
        say('end');
        if (CFG.mode === 'async') exit();
    }
})();
