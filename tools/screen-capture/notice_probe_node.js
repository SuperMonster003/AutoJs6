// Node participant of tools/screen-capture/device_capture_notice_check.py. The runner writes '"nodejs";' and
// "const CFG = {...};" in front of this file as main.js next to a project.json declaring the image and screen_capture
// capabilities, and reads the "AJ6CAP <label> ..." lines of the console.
//
// requestScreenCapture (with CFG.orientation when given), then CFG.shots captureScreen calls CFG.intervalMs apart. A capture
// rejected for missing permission means a newer request replaced the session of this execution; the probe then requests
// again with the default options (it joins the newer session). Whenever image.getScreenCaptureOptions() changes, one
// "options" line reports shared, participants and orientation.
const image = require("image");

const say = (s) => console.log("AJ6CAP " + CFG.label + " " + s);
const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
const describe = (e) => String((e && (e.category ? e.category + ": " : "") + (e.message || e)) || e).slice(0, 96).replace(/\s+/g, " ");
const stopped = (e) => e && (e.category === "permission-denied" || /permission|consent/i.test(String(e.message)));

async function optionsLine() {
  const o = await image.getScreenCaptureOptions();
  return o ? `shared=${o.shared} participants=${o.participants} orientation=${o.orientation}` : "null";
}

(async function main() {
  let ok = 0, fail = 0, rerequests = 0;
  try {
    const first = { timeoutMs: CFG.consentTimeoutMs };
    if (CFG.orientation) first.orientation = CFG.orientation;
    await image.requestScreenCapture(first);
    say("request true");
    let last = "";
    for (let i = 0; i < CFG.shots; i++) {
      try {
        const handle = await image.captureScreen();
        ok++;
        await image.recycle(handle);
      } catch (e) {
        fail++;
        say("fail " + describe(e));
        if (stopped(e) && rerequests < 2) {
          rerequests++;
          await image.requestScreenCapture({ timeoutMs: CFG.consentTimeoutMs });
          say("rerequest " + rerequests);
        }
      }
      const now = await optionsLine();
      if (now !== last) {
        say("options " + now);
        last = now;
      }
      await sleep(CFG.intervalMs);
    }
  } catch (e) {
    say("error " + describe(e));
  } finally {
    say("summary ok=" + ok + " fail=" + fail + " rerequests=" + rerequests);
    say("end");
    try {
      await image.stopScreenCapture();
    } catch (e) {
      // Ending the execution releases the lease as well.
    }
  }
})();
