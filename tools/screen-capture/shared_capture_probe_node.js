// Node participant of tools/screen-capture/device_shared_capture_check.py (scenario C). The runner writes '"nodejs";' and
// "const CFG = {...};" in front of this file as main.js next to a project.json declaring the image and screen_capture
// capabilities, and reads the "AJ6CAP <label> ..." lines of the console.
//
// requestScreenCapture, then CFG.shots captureScreen calls CFG.intervalMs apart. A capture rejected for missing
// permission after a grant means the system stopped the projection of this execution (one MediaProjection onStop); the
// probe then requests consent again, at most CFG.rerequests times, and skips the remaining shots afterwards.
const image = require("image");

const say = (s) => console.log("AJ6CAP " + CFG.label + " " + s);
const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
const describe = (e) => String((e && (e.category ? e.category + ": " : "") + (e.message || e)) || e).slice(0, 72).replace(/\s+/g, " ");
const stopped = (e) => e && (e.category === "permission-denied" || /permission|consent/i.test(String(e.message)));

// throughput mode (scenario T, P6.2): requestScreenCapture, CFG.warmup untimed captures, then CFG.count timed captures back to
// back (each handle recycled right after). It does not wait for the other participants: the runner starts it last, and the Rhino
// participants wait in their barrier until its warm-up shots are in the timing log of the session.
async function throughput() {
  const now = () => (typeof performance !== "undefined" ? performance.now() : Number(process.hrtime.bigint()) / 1e6);
  const times = [], ends = [];
  let fail = 0, firstFail = "";
  try {
    await image.requestScreenCapture({ timeoutMs: CFG.consentTimeoutMs });
    say("request true");
    for (let i = 0; i < CFG.warmup; i++) {
      try {
        await image.recycle(await image.captureScreen());
      } catch (e) {
        // A failed warm-up capture shows up in the timed ones as well.
      }
    }
    const startEpoch = Date.now(), t0 = now();
    say("timing-start");
    for (let j = 0; j < CFG.count; j++) {
      const t = now();
      try {
        const handle = await image.captureScreen();
        const done = now();
        times.push(Math.round((done - t) * 100) / 100);
        ends.push(Math.round((done - t0) * 10) / 10);
        await image.recycle(handle);
      } catch (e) {
        fail++;
        firstFail = firstFail || describe(e);
      }
    }
    say("timing-end");
    say("times " + times.join(","));
    say("window start=" + startEpoch + " ends=" + ends.join(","));
    say("summary ok=" + times.length + " fail=" + fail + " firstFail=" + (firstFail || "-"));
  } catch (e) {
    say("error " + describe(e));
  } finally {
    say("end");
    try {
      await image.stopScreenCapture();
    } catch (e) {
      // Ending the execution releases the session as well.
    }
  }
}

(async function main() {
  if (CFG.mode === "throughput") return throughput();
  const start = Date.now();
  let ok = 0, fail = 0, skip = 0, rerequests = 0, grants = 0, stops = 0, firstFail = "";
  const times = [];
  try {
    await image.requestScreenCapture({ timeoutMs: CFG.consentTimeoutMs });
    grants++;
    say("request true ms=" + (Date.now() - start));
    let active = true;
    for (let i = 0; i < CFG.shots; i++) {
      if (!active) {
        if (rerequests >= CFG.rerequests) {
          skip++;
          await sleep(CFG.intervalMs);
          continue;
        }
        rerequests++;
        say("rerequest " + rerequests + " at=" + (Date.now() - start));
        try {
          await image.requestScreenCapture({ timeoutMs: CFG.consentTimeoutMs });
          grants++;
          active = true;
        } catch (e) {
          fail++;
          firstFail = firstFail || describe(e);
          await sleep(CFG.intervalMs);
          continue;
        }
      }
      const t = Date.now();
      try {
        const handle = await image.captureScreen();
        times.push(Date.now() - t);
        ok++;
        await image.recycle(handle);
      } catch (e) {
        fail++;
        firstFail = firstFail || describe(e);
        if (stopped(e)) {
          stops++;
          active = false;
          say("stopped at=" + (Date.now() - start));
        }
      }
      await sleep(CFG.intervalMs);
    }
  } catch (e) {
    say("error " + describe(e));
  } finally {
    say("times " + times.join(","));
    say("summary ok=" + ok + " fail=" + fail + " skip=" + skip + " rerequests=" + rerequests
      + " capturers=" + grants + " stops=" + stops + " firstFail=" + (firstFail || "-"));
    say("end");
    try {
      await image.stopScreenCapture();
    } catch (e) {
      // Ending the execution releases the session as well.
    }
  }
})();
