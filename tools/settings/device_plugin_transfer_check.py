"""Device checks of the plugin settings transfer (docs/settings/ROADMAP.md P19.1, smoke items 二期-1 to 二期-8 of 6.5).

Usage: py -3.12 -I tools/settings/device_plugin_transfer_check.py -s SERIAL PHASE [options]

The three pilots take part: 3-Macaw Speech, MCP Server and 3-Stove Agent (debug builds, so that run-as reads their
files). device/plugin_transfer_check.js runs the code of the wizards inside AutoJs6 (SettingsExporter,
SettingsImporter through SettingsOperations, the automatic backups) and the contract itself; this side keeps and
restores the files of the pilots and checks the archives with archive_inspect.py. Nothing is tapped on the device: the
steps a person has to confirm (the wizards, the plugin center, ColorOS restrictions) are left to the maintainer.

PHASE is one of
  keep      copies the settings files of the pilots to <file>.aj6keep next to them (absent files are recorded in
            __pycache__/plugin-transfer-keep-SERIAL.json); run once before the first seed.
  restore   force-stops the pilots and puts the kept files back (removes the ones that were absent).
  seed      --values A|B: writes the test values through the contract (3-Macaw Speech speed and endpoint, MCP port);
            --stove-profile adds an MCP server profile with a placeholder bearer token to 3-Stove Agent;
            --stove-access MODE sets its access mode through purpose `undo` (the only way `full` comes in, Q70), in
            place of the maintainer turning it on in the settings page of the plugin; --mcp-token writes a random
            test token (never printed) to MCP Server, for a device whose server never issued one (a fresh AVD).
  values    the values the pilots export now, and the same values read from their files with run-as
            (--expect A|B, --stove-profile, --stove-access MODE, --mcp-token check them; only presence of a token).
  status    the plugin items of settings.categories and the rows of the export wizard (default ticks, D2 warning).
  export    --file NAME [--password TEXT]: the default host categories and the three pilots into
            /sdcard/Download/aj6-plugin-transfer-check/NAME, pulled to --out and inspected (--expect-sealed N).
  push      --file NAME --to SERIAL: copies an archive pulled to --out to the same path on another device.
  scan      indexes the archives of that directory in the media store, so that the file picker lists them (export
            and push do it too).
  choices   --file NAME [--password TEXT]: the plugin rows of the import wizard, the password check.
  import    --file NAME [--password TEXT] [--plugins LIST] [--deploy]: imports the plugins (no host category).
  pending   the deployment items an import of --file would list (nothing is imported).
  enable    [--plugins LIST] [--enabled on|off]: the plugin center switch of the pilots (PluginEnableStore).
  undo      "Undo last import".
  timing    force-stops the pilots, then times one cold and one warm exportSettings per pilot (10 s timeout).
  backups   writes a periodic and a change backup now, inspects their plugin files and removes them again (any older
            backup the retention of 7 pruned is put back).
  mcp       the :mcp_server process and whether the MCP port listens.
  bearer    [--port N]: one MCP request without and one with the bearer token of the MCP settings document now (a
            ping, no tool call, so no pairing is asked for): 401 without, any other answer with it (P18.2).
  crash     FATAL / ANR lines of the host and the pilots in logcat since --since (device epoch seconds).
  screen    a screenshot to --out/NAME.

Output is one line per check, PASS / FAIL or INFO with counts, states, codes, times and the test values only (R6);
never a token. The exit status is 1 when a check fails.
"""
import argparse
import json
import pathlib
import re
import sys
import time
import zipfile

HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

import archive_inspect  # noqa: E402
import device_store_check as base  # noqa: E402

REMOTE_DIR = "/sdcard/Download/aj6-plugin-transfer-check"
MACAW = "io.github.supermonster003.autojs6.plugin.three.macaw.speech"
MCP = "io.github.supermonster003.autojs6.plugin.mcp.server"
STOVE = "io.github.supermonster003.autojs6.plugin.three.stove.agent"
PILOTS = [MACAW, MCP, STOVE]
SHORT = {MACAW: "macaw", MCP: "mcp", STOVE: "stove"}
FILES = {
    MACAW: [f"shared_prefs/{name}.xml" for name in ("speech-preferences", "trigger-preferences", "resident-wake", "app-appearance", "app-update-settings")],
    MCP: [f"no_backup/mcp_server/{name}.json" for name in ("config", "token", "tool_groups", "paired_clients")],
    STOVE: ["files/agent-settings.json", "files/app-appearance.json", "no_backup/mcp-profiles.enc"],
}
KEEP_SUFFIX = ".aj6keep"


class Run:
    def __init__(self, serial):
        self.serial = serial
        self.failed = 0

    def check(self, name, ok, detail=""):
        print(f"{'PASS' if ok else 'FAIL'} {name}{' ' + detail if detail else ''}")
        self.failed += not ok
        return ok

    def info(self, name, value):
        print(f"INFO {name} {value}")

    def shell(self, *args):
        return base.adb(self.serial, "shell", *args)

    def run_as(self, package, command):
        return self.shell(f"run-as {package} sh -c '{command}'")

    def to_front(self):
        """Starts the launcher activity of the host: in the background MIUI throttles and ColorOS freezes the script,
        which would show as times several times longer. The debug host has a LeakCanary launcher too (put last)."""
        if getattr(self, "launcher", None) is None:
            listed = self.shell("cmd", "package", "query-activities", "--brief", "-a", "android.intent.action.MAIN",
                                "-c", "android.intent.category.LAUNCHER", base.PACKAGE).stdout.split()
            found = sorted((c for c in listed if c.startswith(base.PACKAGE + "/")), key=lambda c: "leakcanary" in c)
            self.launcher = found[0] if found else ""
        if self.launcher:
            self.shell("am", "start", "-W", "-n", self.launcher)

    def script(self, phase, wait, **variables):
        self.to_front()
        values = {"AJ6_PHASE": phase, "AJ6_WAIT": wait, "AJ6_FILE": None, "AJ6_PASSWORD": None, "AJ6_PLUGINS": PILOTS,
                  "AJ6_DEPLOY": False, "AJ6_VALUES": None, "AJ6_STOVE_PROFILE": False, "AJ6_PENDING_ONLY": False,
                  "AJ6_ENABLED": None, "AJ6_STOVE_ACCESS": None, "AJ6_MCP_TOKEN": False}
        values.update(variables)
        prelude = "".join(f"var {name} = {json.dumps(value)};" for name, value in values.items())
        text = (HERE / "device" / "plugin_transfer_check.js").read_text(encoding="utf-8")
        lines = base.run_script(self.serial, prelude + chr(10) + text, wait + 30)
        info = {}
        outcome = None
        for line in lines:
            kind, _, rest = line.partition(" ")
            if kind in ("PASS", "FAIL"):
                print(f"{kind} {rest}")
                self.failed += kind == "FAIL"
            elif kind == "INFO":
                name, _, value = rest.partition(" ")
                info.setdefault(name, []).append(value)
                print(f"INFO {name} {value}")
            elif kind == "OUTCOME":
                outcome = json.loads(rest)
                print(f"INFO outcome {rest}")
        if "done" not in lines:
            self.check(f"{phase} finished", False, "(see logcat GlobalConsole)")
        return info, outcome


def keep_state(serial):
    return HERE / "__pycache__" / f"plugin-transfer-keep-{re.sub(r'[^A-Za-z0-9._-]', '_', serial)}.json"


def keep(run, args):
    state_file = keep_state(run.serial)
    if state_file.is_file():
        run.check("keep", False, f"files are kept already ({state_file.name}); restore first")
        return
    state = {}
    for package in PILOTS:
        present = []
        for path in FILES[package]:
            if run.run_as(package, f"test -f {path}").returncode == 0:
                copied = run.run_as(package, f"cp -p {path} {path}{KEEP_SUFFIX}").returncode == 0
                run.check(f"keep {SHORT[package]} {path}", copied)
                present.append(path)
        state[package] = {"present": present, "absent": [p for p in FILES[package] if p not in present]}
        run.info(f"kept-{SHORT[package]}", f"{len(present)} present, {len(FILES[package]) - len(present)} absent")
    state_file.parent.mkdir(exist_ok=True)
    state_file.write_text(json.dumps(state, indent=1), encoding="utf-8")


def restore(run, args):
    state_file = keep_state(run.serial)
    if not state_file.is_file():
        run.check("restore", False, "nothing kept")
        return
    state = json.loads(state_file.read_text(encoding="utf-8"))
    for package, files in state.items():
        run.shell("am", "force-stop", package)
        bad = 0
        for path in files["present"]:
            bad += run.run_as(package, f"cp -p {path}{KEEP_SUFFIX} {path} && rm {path}{KEEP_SUFFIX}").returncode != 0
        for path in files["absent"]:
            run.run_as(package, f"rm -f {path}")
            bad += run.run_as(package, f"test -e {path}").returncode == 0
        run.check(f"restore {SHORT[package]}", bad == 0, f"{len(files['present'])} put back, {len(files['absent'])} removed")
    if run.failed == 0:
        state_file.unlink()


def file_values(run):
    """The test values read from the files of the pilots (not through the contract)."""
    xml = run.run_as(MACAW, "cat shared_prefs/speech-preferences.xml").stdout
    speed = re.search(r'name="speed" value="([^"]+)"', xml)
    endpoint = re.search(r'name="endpointMillis" value="([^"]+)"', xml)
    config = run.run_as(MCP, "cat no_backup/mcp_server/config.json").stdout
    port = re.search(r'"port"\s*:\s*"?(\d+)', config)
    return {"macaw-speed": speed.group(1) if speed else "-", "macaw-endpoint": endpoint.group(1) if endpoint else "-",
            "mcp-port": port.group(1) if port else "-"}


def values(run, args):
    info, _ = run.script("values", args.wait)
    stored = file_values(run)
    for name, value in stored.items():
        run.info(f"file-{name}", value)
    if args.expect:
        expected = {"A": {"macaw-speed": "1.5", "macaw-endpoint": "2000", "mcp-port": "9637"},
                    "B": {"macaw-speed": "0.75", "macaw-endpoint": "600", "mcp-port": "9638"}}[args.expect]
        for name, value in expected.items():
            exported = (info.get(name) or ["-"])[0]
            run.check(f"values {args.expect} {name}", float(exported) == float(value) and float(stored[name]) == float(value)
                      if exported != "-" and stored[name] != "-" else False, f"exported {exported}, file {stored[name]}")
        if args.stove_profile is not None:
            profile = (info.get("stove-profile") or ["-"])[0]
            run.check(f"values {args.expect} stove-profile", profile.startswith("present") == args.stove_profile, profile)
    if args.stove_access:
        access = (info.get("stove-access") or ["-"])[0]
        run.check(f"values stove-access {args.stove_access}", access == args.stove_access, access)
    if args.mcp_token:
        token = (info.get("mcp-token") or ["-"])[0]
        run.check("values mcp-token present", token == "present", token)


def inspect(run, local, expect_sealed, password_slot):
    inspector = archive_inspect.Inspector()
    result = inspector.inspect(local)
    for problem in inspector.problems:
        print(f"FAIL {local.name}: {problem}")
    run.check(f"{local.name} structure", not inspector.problems and result is not None, f"{len(inspector.problems)} problems")
    found = [(name, entries, bool(sensitive), slots) for name, entries, sensitive, slots in inspector.plugins]
    shown = ",".join(f"{SHORT.get(name, name)}={entries}{':sealed[' + '+'.join(sorted(map(str, slots))) + ']' if slots is not None else ''}"
                     for name, entries, _, slots in found) or "-"
    names = sorted(SHORT.get(name, name) for name, _, _, _ in found)
    run.check(f"{local.name} plugin files", names == sorted(SHORT.values()), f"{len(found)} ({shown})")
    sealed = [name for name, _, sensitive, slots in found if slots is not None]
    run.check(f"{local.name} sealed files", len(sealed) == expect_sealed and all(s for _, _, s, slots in found if slots is not None),
              f"{len(sealed)} sealed")
    if password_slot is not None:
        with_password = [name for name, _, _, slots in found if slots is not None and any("password" in str(s).lower() for s in slots)]
        run.check(f"{local.name} password slots", (len(with_password) == len(sealed)) == password_slot, f"{len(with_password)} of {len(sealed)}")
    if password_slot:
        salts = password_salts(local)
        run.check(f"{local.name} password salt", len(salts) > 0 and len(set(salts)) == 1,
                  f"{len(set(salts))} distinct in {len(salts)} password slots (one per export, appendix C Q69)")


def password_salts(local):
    """The salts of the password slots of every sealed file in the archive; since Q69 one export shares one salt. They are
    only compared, never printed."""
    salts = []
    with zipfile.ZipFile(local) as archive:
        for name in archive.namelist():
            if not name.endswith(".json"):
                continue
            try:
                doc = json.loads(archive.read(name).decode("utf-8"))
            except ValueError:
                continue
            sealed = doc.get("sealed") if isinstance(doc, dict) else None
            if isinstance(sealed, dict) and isinstance(sealed.get("slots"), list):
                salts += [str(slot.get("salt")) for slot in sealed["slots"] if isinstance(slot, dict) and slot.get("kind") == "password"]
    return salts


def export(run, args):
    run.shell("mkdir", "-p", REMOTE_DIR)
    remote = f"{REMOTE_DIR}/{args.file}"
    run.shell("rm", "-f", remote)
    run.script("export", args.wait, AJ6_FILE=remote, AJ6_PASSWORD=args.password)
    args.out.mkdir(parents=True, exist_ok=True)
    local = args.out / args.file
    if not run.check("export pulled", base.adb(run.serial, "pull", remote, str(local)).returncode == 0):
        return
    run.info("export-bytes", local.stat().st_size)
    scan(run)
    inspect(run, local, args.expect_sealed, bool(args.password))


def scan(run, args=None):
    """Indexes the archives of REMOTE_DIR: the system file picker of the import wizard lists them only once the media
    store knows them."""
    names = [n for n in run.shell("ls", REMOTE_DIR).stdout.split() if n.endswith(".zip")]
    sdk = int(run.shell("getprop", "ro.build.version.sdk").stdout.strip() or "0")
    if sdk >= 29:
        run.shell("content", "call", "--uri", "content://media/", "--method", "scan_volume", "--arg", "external_primary")
    else:
        for name in names:
            run.shell("am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE", "-d", f"file://{REMOTE_DIR}/{name}")
    run.info("scanned", f"{len(names)} archives in {REMOTE_DIR}")


def push(run, args):
    local = args.out / args.file
    target = Run(args.to)
    target.shell("mkdir", "-p", REMOTE_DIR)
    run.check(f"push to {args.to}", base.adb(args.to, "push", str(local), f"{REMOTE_DIR}/{args.file}").returncode == 0)
    scan(target)


def choices(run, args):
    run.script("choices", args.wait, AJ6_FILE=f"{REMOTE_DIR}/{args.file}", AJ6_PASSWORD=args.password)


def chosen(args, default=None):
    return [p for p in PILOTS if SHORT[p] in args.plugins.split(",")] if args.plugins else (default or PILOTS)


def do_import(run, args, pending_only=False):
    run.script("import", args.wait, AJ6_FILE=f"{REMOTE_DIR}/{args.file}", AJ6_PASSWORD=args.password, AJ6_PLUGINS=chosen(args),
               AJ6_DEPLOY=args.deploy, AJ6_PENDING_ONLY=pending_only)


def pending(run, args):
    do_import(run, args, pending_only=True)


def enable(run, args):
    run.script("enable", args.wait, AJ6_PLUGINS=chosen(args), AJ6_ENABLED=args.enabled)


def undo(run, args):
    run.script("undo", args.wait)


def seed(run, args):
    plugins = chosen(args, [MACAW, MCP])
    run.script("seed", args.wait, AJ6_VALUES=args.values, AJ6_PLUGINS=plugins, AJ6_STOVE_PROFILE=bool(args.stove_profile),
               AJ6_STOVE_ACCESS=args.stove_access, AJ6_MCP_TOKEN=bool(args.mcp_token))


def timing(run, args):
    for package in PILOTS:
        run.shell("am", "force-stop", package)
    time.sleep(2)
    info, _ = run.script("timing", args.wait)
    for package in PILOTS:
        line = (info.get(f"timing-{SHORT[package]}") or [""])[0]
        times = [int(t) for t in re.findall(r"(\d+) ms", line)]
        run.check(f"timing {SHORT[package]} within 10 s", len(times) == 2 and max(times) < 10000 and "failed" not in line,
                  f"margin {10000 - max(times)} ms" if times else "no time")


def backup_dir(run):
    lines = base.run_script(run.serial, "var d = Packages.org.autojs.autojs.core.pref.archive.AndroidSettingsAutoBackup.directory();"
                            "console.log('AJ6SET dir ' + d.getPath()); console.log('AJ6SET done');", 30)
    for line in lines:
        if line.startswith("dir "):
            return line[4:]
    return None


def listing(run, directory):
    return [n for n in run.shell("ls", directory).stdout.split() if n.endswith(".zip")]


def backups(run, args):
    directory = backup_dir(run)
    if not run.check("backup directory", directory is not None, directory or "-"):
        return
    before = listing(run, directory)
    saved = args.out / "backups-before"
    saved.mkdir(parents=True, exist_ok=True)
    for name in before:
        base.adb(run.serial, "pull", f"{directory}/{name}", str(saved / name))
    run.info("backups-before", len(before))
    info, _ = run.script("backups", args.wait)
    after = listing(run, directory)
    new = [n for n in after if n not in before]
    pruned = [n for n in before if n not in after]
    for kind in ("periodic", "change"):
        plugins = info.get(f"{kind}-plugin", [])
        run.info(f"{kind}-plugins", "; ".join(plugins) or "-")
    for name in new:
        local = args.out / name
        base.adb(run.serial, "pull", f"{directory}/{name}", str(local))
        inspector = archive_inspect.Inspector()
        inspector.inspect(local)
        found = ",".join(f"{SHORT.get(n, n)}={e}{':sealed' if s is not None else ''}" for n, e, _, s in inspector.plugins) or "-"
        run.check(f"backup {name} structure", not inspector.problems, f"{len(inspector.problems)} problems, plugins {found}")
        run.shell("rm", "-f", f"{directory}/{name}")
        local.unlink()
    for name in pruned:
        run.check(f"backup {name} put back", base.adb(run.serial, "push", str(saved / name), f"{directory}/{name}").returncode == 0)
    run.check("backups cleaned", sorted(listing(run, directory)) == sorted(before), f"{len(new)} new removed, {len(pruned)} pruned put back")
    for f in saved.iterdir():
        f.unlink()
    saved.rmdir()


def mcp(run, args):
    pid = run.shell("pidof", f"{MCP}:mcp_server").stdout.strip()
    run.info("mcp-pid", pid or "-")
    port = args.port
    listening = False
    for table in ("/proc/net/tcp", "/proc/net/tcp6"):
        for line in run.shell("cat", table).stdout.splitlines()[1:]:
            fields = line.split()
            if len(fields) > 3 and fields[1].endswith(f":{port:04X}") and fields[3] == "0A":
                listening = True
    run.info(f"mcp-listen-{port}", "yes" if listening else "no")


def bearer(run, args):
    info, _ = run.script("bearer", args.wait, AJ6_PORT=args.port)
    without = (info.get("without-token") or ["-"])[0]
    with_token = (info.get("with-token") or ["-"])[0]
    run.check("request without the token refused", without == "401", without)
    run.check("request with the token accepted", with_token.isdigit() and with_token not in ("401", "403"), with_token)


def crash(run, args):
    since = args.since or base.device_epoch(run.serial)
    text = base.adb(run.serial, "logcat", "-d", "-v", "epoch", "-T", f"{since}.000", "-b", "crash,main,system").stdout
    names = ["org.autojs.autojs6"] + PILOTS
    fatal = [l for l in text.splitlines() if ("FATAL EXCEPTION" in l or "ANR in" in l or "Process: " in l) and any(n in l for n in names)]
    run.check("no crash or ANR", not [l for l in fatal if "FATAL" in l or "ANR in" in l], f"{len(fatal)} lines since {since}")
    for line in fatal[:5]:
        print(f"INFO crash-line {line[:160]}")
    run.info("host-pid", run.shell("pidof", "org.autojs.autojs6").stdout.strip() or "-")


def screen(run, args):
    base.screenshot(run.serial, args.out / (args.file or "screen.png"))


PHASES = {"keep": keep, "restore": restore, "seed": seed, "values": values, "status": None, "export": export, "push": push,
          "choices": choices, "import": do_import, "pending": pending, "enable": enable, "undo": undo, "timing": timing, "backups": backups, "mcp": mcp,
          "bearer": bearer, "crash": crash, "screen": screen, "scan": scan}


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("phase", choices=sorted(PHASES))
    parser.add_argument("--out", type=pathlib.Path, default=HERE / "__pycache__" / "plugin-transfer")
    parser.add_argument("--file")
    parser.add_argument("--password")
    parser.add_argument("--plugins", help="comma separated short names: macaw,mcp,stove")
    parser.add_argument("--deploy", action="store_true")
    parser.add_argument("--values", choices=["A", "B"])
    parser.add_argument("--expect", choices=["A", "B"])
    parser.add_argument("--stove-profile", type=lambda v: v.lower() in ("1", "true", "yes"), nargs="?", const=True)
    parser.add_argument("--stove-access", choices=["standard", "cautious", "full"])
    parser.add_argument("--mcp-token", action="store_true")
    parser.add_argument("--expect-sealed", type=int, default=2)
    parser.add_argument("--enabled", type=lambda v: v.lower() in ("1", "true", "yes", "on"), help="enable: on / off")
    parser.add_argument("--to")
    parser.add_argument("--port", type=int, default=9637)
    parser.add_argument("--since")
    parser.add_argument("--wait", type=int, default=90)
    args = parser.parse_args()
    run = Run(args.serial)
    print(f"device {args.serial}: {run.shell('getprop', 'ro.product.model').stdout.strip()}, host versionCode {base.host_version(args.serial)}")
    phase = PHASES[args.phase]
    if phase is None:
        run.script(args.phase, args.wait)
    else:
        phase(run, args)
    print(f"{args.phase}: {'FAIL' if run.failed else 'PASS'} ({run.failed} failed)")
    return 1 if run.failed else 0


if __name__ == "__main__":
    sys.exit(main())
