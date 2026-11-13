// Probe of tools/screen-capture/device_frame_queue_check.py (screen-capture roadmap P7.1, Q16): how the ImageReader of the
// capture session behaves while nobody captures. The runner prepends '"ui";' and "var CFG = {...};" and reads the
// "AJ6CAP <label> ..." lines of the console.
//
// Shows a spinning progress bar (CFG.ui 'flowing') or a still text (CFG.ui 'still'), requests consent, takes a few
// captures through images.captureScreen, then reads the ImageReader and the callback counter of the ScreenCapturer through
// reflection and, for each gap of CFG.gaps (ms), drains the reader and takes CFG.samples non-blocking acquireLatestImage
// calls that gap apart (no capture of the host runs meanwhile). Per gap it prints the hits (an image was queued), the
// callbacks (onImageAvailable) per sample, the age of the image (now - Image.getTimestamp()), the gap between the
// timestamps of consecutive images and the time the call took.
(function () {
    var label = CFG.label;
    var say = function (s) {
        console.log('AJ6CAP ' + label + ' ' + s);
    };
    var System = java.lang.System;

    function describe(e) {
        var t = e && e.javaException ? e.javaException : e;
        var name = t && t.getClass ? t.getClass().getSimpleName() : 'Error';
        var message = String(t && t.getMessage ? t.getMessage() : e);
        return (name + ': ' + message.slice(0, 60)).replace(/\s+/g, ' ');
    }

    function field(target, name) {
        var f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    function median(values) {
        if (!values.length) return -1;
        var sorted = values.slice().sort(function (a, b) {
            return a - b;
        });
        return sorted[Math.floor((sorted.length - 1) / 2)];
    }

    function round(v) {
        return Math.round(v * 10) / 10;
    }

    function run() {
        try {
            var granted = images.requestScreenCapture();
            say('request ' + granted);
            if (!granted) return;
            sleep(CFG.settleMs);
            for (var i = 0; i < CFG.warmup; i++) images.captureScreen();
            var capturer = runtime.images.getScreenCapturer();
            var reader = field(capturer, 'mImageReader');
            var callbacks = field(capturer, 'mImageCallbacks');
            var display = context.getSystemService(android.content.Context.WINDOW_SERVICE).getDefaultDisplay();
            say('display hz=' + round(display.getRefreshRate()) + ' maxImages=' + reader.getMaxImages()
                + ' size=' + reader.getWidth() + 'x' + reader.getHeight());
            CFG.gaps.forEach(function (gap) {
                var drained = reader.acquireLatestImage();
                if (drained != null) drained.close();
                var hits = 0, misses = 0, missesAfterCallback = 0, hitsWithoutCallback = 0;
                var ages = [], stamps = [], costs = [], perSample = [];
                var previousStamp = -1, cb = callbacks.get();
                var samples = gap >= 1000 ? CFG.longSamples : CFG.samples;
                for (var j = 0; j < samples; j++) {
                    if (gap > 0) sleep(gap);
                    var t0 = System.nanoTime();
                    var image = reader.acquireLatestImage();
                    var t1 = System.nanoTime();
                    var now = callbacks.get(), delta = now - cb;
                    cb = now;
                    perSample.push(delta);
                    costs.push((t1 - t0) / 1e6);
                    if (image == null) {
                        misses++;
                        if (delta > 0) missesAfterCallback++;
                        continue;
                    }
                    hits++;
                    if (delta === 0) hitsWithoutCallback++;
                    var stamp = image.getTimestamp();
                    ages.push((t1 - stamp) / 1e6);
                    if (previousStamp > 0) stamps.push((stamp - previousStamp) / 1e6);
                    previousStamp = stamp;
                    image.close();
                }
                var callbackTotal = perSample.reduce(function (a, b) {
                    return a + b;
                }, 0);
                say('gap ' + gap + ' samples=' + samples + ' hits=' + hits + ' misses=' + misses
                    + ' missesAfterCallback=' + missesAfterCallback + ' hitsWithoutCallback=' + hitsWithoutCallback
                    + ' callbacksPerSample=' + round(callbackTotal / samples)
                    + ' maxCallbacksPerSample=' + Math.max.apply(null, perSample)
                    + ' ageP50=' + round(median(ages)) + ' ageMax=' + round(ages.length ? Math.max.apply(null, ages) : -1)
                    + ' stampGapP50=' + round(median(stamps))
                    + ' costP50=' + round(median(costs)) + ' costMax=' + round(Math.max.apply(null, costs)));
            });
            // The host captures again afterwards: the probe must not leave the session without a frame.
            say('after ' + (images.captureScreen() != null));
        } catch (e) {
            say('error ' + describe(e));
        } finally {
            say('end');
            ui.post(function () {
                exit();
            });
        }
    }

    if (CFG.ui === 'flowing') {
        ui.layout('<frame bg="#ffffff"><progressbar indeterminate="true" layout_width="240dp" layout_height="240dp" layout_gravity="center"/></frame>');
    } else {
        ui.layout('<frame bg="#ffffff"><text text="AJ6CAP" textSize="24sp" textColor="#000000" layout_gravity="center"/></frame>');
    }
    threads.start(run);
})();
