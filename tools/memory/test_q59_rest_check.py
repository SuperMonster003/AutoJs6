"""Host-side checks for q59_rest_check.py: connection records, verdicts, sweeps and the generated scripts; no adb calls.

py -3.12 -I -m unittest discover -s tools/memory -p "test_*.py"
"""
import io
import re
import unittest
import zipfile

import q59_rest_check as rest

SERVICES = """ACTIVITY MANAGER SERVICES (dumpsys activity services)
  User 0 active services:
  * ServiceRecord{c2c476d u0 io.github.supermonster003.autojs6.plugin.archivemanager/.ExplorerActionService}
    intent={act=org.autojs.plugin.explorer.action cmp=io.github.supermonster003.autojs6.plugin.archivemanager/.ExplorerActionService}
    * IntentBindRecord{f63d9d1 CREATE}:
      requested=true received=true hasBound=true doRebind=false
      * Client AppBindRecord{d1a2737 ProcessRecord{67801dc 2450:org.autojs.autojs6/u0a778}}
        Per-process Connections:
          ConnectionRecord{b4e8f3e u0 CR io.github.supermonster003.autojs6.plugin.archivemanager/.ExplorerActionService:@7c213f9}
          ConnectionRecord{6696d96 u0 CR io.github.supermonster003.autojs6.plugin.archivemanager/.ExplorerActionService:@10e94b1}
      * Client AppBindRecord{a1b2c3d ProcessRecord{1234567 3100:com.example.other/u0a200}}
        Per-process Connections:
          ConnectionRecord{77aa001 u0 CR io.github.supermonster003.autojs6.plugin.archivemanager/.ExplorerActionService:@1}
    All Connections:
      ConnectionRecord{b4e8f3e u0 CR io.github.supermonster003.autojs6.plugin.archivemanager/.ExplorerActionService:@7c213f9}
      ConnectionRecord{6696d96 u0 CR io.github.supermonster003.autojs6.plugin.archivemanager/.ExplorerActionService:@10e94b1}
      ConnectionRecord{77aa001 u0 CR io.github.supermonster003.autojs6.plugin.archivemanager/.ExplorerActionService:@1}
  * ServiceRecord{5e5e5e5 u0 io.github.supermonster003.autojs6.plugin.archivemanager/.ArchiveSessionService}
    * IntentBindRecord{0f0f0f0 CREATE}:
      * Client AppBindRecord{0a0a0a0 ProcessRecord{67801dc 2450:org.autojs.autojs6/u0a778}}
        Per-process Connections:
          ConnectionRecord{c0ffee1 u0 CR io.github.supermonster003.autojs6.plugin.archivemanager/.ArchiveSessionService:@2}
    All Connections:
      ConnectionRecord{c0ffee1 u0 CR io.github.supermonster003.autojs6.plugin.archivemanager/.ArchiveSessionService:@2}
"""

PACKAGE = """Packages:
  Package [io.github.supermonster003.autojs6.plugin.three.stove.agent] (5a5a5a5):
    User 0: ceDataInode=75698 installed=true hidden=false suspended=false distractionFlags=0 stopped=%s notLaunched=false enabled=0
    User 999: ceDataInode=0 installed=false hidden=false suspended=false distractionFlags=0 stopped=true notLaunched=true enabled=0
"""


MCP_SERVICES = """ACTIVITY MANAGER SERVICES (dumpsys activity services)
  User 0 active services:
  * ServiceRecord{ae103fa u0 io.github.supermonster003.autojs6.plugin.mcp.server/.McpServerPluginService}
    intent={act=org.autojs.plugin.mcp.server cmp=io.github.supermonster003.autojs6.plugin.mcp.server/.McpServerPluginService}
    isForeground=false foregroundId=0 foregroundNoti=null
  * ServiceRecord{4a363c8 u0 io.github.supermonster003.autojs6.plugin.mcp.server/.McpServerService}
    isForeground=true foregroundId=19779 foregroundNoti=Notification(channel=mcp_server)
    startRequested=true delayedStop=false stopIfKilled=true callStart=true lastStartId=1

  Connection bindings to services:
  * ConnectionRecord{9d59845 u0 CR io.github.supermonster003.autojs6.plugin.mcp.server/.McpServerPluginService:@6110bc}
    isForeground=true
"""


class FakeDevice:
    def __init__(self, output):
        self.output = output

    def shell(self, command, timeout=60):
        return self.output


THREE_STACK_ARCHIVE = "io.github.supermonster003.autojs6.plugin.three.stack.archive"
ARCHIVE_MANAGER = "io.github.supermonster003.autojs6.plugin.archivemanager"


class InstalledDevice:
    """Answers `dumpsys package <name>` with a version for the installed packages and nothing for the others."""

    def __init__(self, *installed):
        self.installed = installed
        self.commands = []

    def shell(self, command, timeout=60):
        self.commands.append(command)
        package = command.split()[-1]
        if command.startswith("dumpsys package ") and package in self.installed:
            return f"Packages:\n  Package [{package}] (1a2b3c4):\n    versionCode=138 minSdk=24 targetSdk=37\n    versionName=3.1.5\n"
        return "Unable to find package: " + package


class PluginForTest(unittest.TestCase):
    def test_the_archive_case_prefers_3_stack_archive(self):
        self.assertEqual(rest.plugin_for(InstalledDevice(THREE_STACK_ARCHIVE, ARCHIVE_MANAGER), "archive"), THREE_STACK_ARCHIVE)
        self.assertEqual(rest.plugin_for(InstalledDevice(THREE_STACK_ARCHIVE), "archive"), THREE_STACK_ARCHIVE)

    def test_the_archive_case_falls_back_to_archive_manager(self):
        self.assertEqual(rest.plugin_for(InstalledDevice(ARCHIVE_MANAGER), "archive"), ARCHIVE_MANAGER)

    def test_the_archive_case_has_no_plugin_when_neither_is_installed(self):
        self.assertIsNone(rest.plugin_for(InstalledDevice(), "archive"))
        self.assertNotIn("archive", rest.PLUGINS)

    def test_the_other_cases_keep_their_package_whatever_is_installed(self):
        for case in ("mcp", "stove", "apkbuild", "q60"):
            device = InstalledDevice()
            self.assertEqual(rest.plugin_for(device, case), rest.PLUGINS[case])
            self.assertEqual(device.commands, [])

    def test_the_archive_case_is_skipped_without_an_archive_plugin(self):
        result = rest.run_case("archive", InstalledDevice(), None, None)
        self.assertEqual(result.verdict, "SKIP")
        self.assertEqual(result.note, f"no archive plugin is installed (none of {THREE_STACK_ARCHIVE}, {ARCHIVE_MANAGER})")

    def test_a_missing_plugin_of_another_case_is_skipped_as_before(self):
        result = rest.run_case("stove", InstalledDevice(), None, None)
        self.assertEqual(result.verdict, "SKIP")
        self.assertEqual(result.note, f"{rest.PLUGINS['stove']} is not installed")

    def test_the_evidence_header_names_the_archive_plugin_it_found(self):
        self.assertEqual(rest.plugin_label(InstalledDevice(THREE_STACK_ARCHIVE), "archive"), f"archive 3.1.5 (138) ({THREE_STACK_ARCHIVE})")
        self.assertEqual(rest.plugin_label(InstalledDevice(ARCHIVE_MANAGER), "archive"), f"archive 3.1.5 (138) ({ARCHIVE_MANAGER})")
        self.assertEqual(rest.plugin_label(InstalledDevice(), "archive"), "archive not installed")
        self.assertEqual(rest.plugin_label(InstalledDevice(rest.PLUGINS["mcp"]), "mcp"), "mcp 3.1.5 (138)")
        self.assertEqual(rest.plugin_label(InstalledDevice(), "mcp"), "mcp not installed")


class RecordsTest(unittest.TestCase):
    def test_records_of_the_host_by_service_ignoring_other_clients_and_the_all_connections_list(self):
        found = rest.records(FakeDevice(SERVICES), "io.github.supermonster003.autojs6.plugin.archivemanager")
        self.assertEqual(found, {"ExplorerActionService": {"b4e8f3e", "6696d96"}, "ArchiveSessionService": {"c0ffee1"}})
        self.assertEqual(rest.counts(found), {"ExplorerActionService": 2, "ArchiveSessionService": 1})

    def test_no_services(self):
        self.assertEqual(rest.records(FakeDevice("ACTIVITY MANAGER SERVICES (dumpsys activity services)\n  (nothing)\n"), "x"), {})

    def test_a_baseline_record_that_went_away_does_not_hide_a_new_one(self):
        # The archive case on a host before Q59: the pooled binding of the baseline unbinds while the case settles and the
        # late session's binding stays; a count (1 -> 1) shows nothing.
        baseline = {"ExplorerActionService": {"b4e8f3e"}}
        settled = {"ExplorerActionService": {"6696d96"}}
        self.assertEqual(rest.new_records(baseline, settled), 1)
        self.assertEqual(rest.verdict(baseline, settled), ("HELD", 1))

    def test_records_kept_from_the_baseline_are_not_held(self):
        baseline = {"ExplorerActionService": {"b4e8f3e"}}
        self.assertEqual(rest.verdict(baseline, {"ExplorerActionService": {"b4e8f3e"}}), ("RELEASED", 0))
        self.assertEqual(rest.verdict(baseline, {}), ("RELEASED", 0))

    def test_new_records_count_per_service(self):
        baseline = {"A": {"1"}}
        settled = {"A": {"1", "2"}, "B": {"3", "4"}}
        self.assertEqual(rest.new_records(baseline, settled), 3)

    def test_services_in_the_foreground_and_started(self):
        found = rest.services(FakeDevice(MCP_SERVICES), "io.github.supermonster003.autojs6.plugin.mcp.server")
        self.assertEqual(found, {"McpServerPluginService": (False, False), "McpServerService": (True, True)})

    def test_stopped_state_of_user_0(self):
        package = "io.github.supermonster003.autojs6.plugin.three.stove.agent"
        self.assertTrue(rest.stopped(FakeDevice(PACKAGE % "true"), package))
        self.assertFalse(rest.stopped(FakeDevice(PACKAGE % "false"), package))
        self.assertFalse(rest.stopped(FakeDevice("Unable to find package"), package))


class SweepTest(unittest.TestCase):
    def test_q60_delays_cover_the_end_of_the_cold_call(self):
        delays = rest.q60_delays(500)
        self.assertEqual(len(delays), len(rest.Q60_FRACTIONS))
        self.assertEqual(delays[0], 350)
        self.assertEqual(delays[-1], 500)
        self.assertEqual(delays, sorted(set(delays)))

    def test_q60_delays_are_positive_for_a_tiny_call(self):
        self.assertTrue(all(d >= 1 for d in rest.q60_delays(1)))

    def test_sweep_from_zero_is_the_shared_sweep(self):
        self.assertEqual(rest.sweep_delays(100, 13), rest.q59.sweep_delays(100, 13))
        self.assertEqual(rest.sweep_delays(100, 13, 0.0)[0], 0)

    def test_owner_sweep_can_start_late_in_the_opening(self):
        delays = rest.sweep_delays(100, 61, 0.6)
        self.assertEqual(delays[0], 60)
        self.assertEqual(delays[-1], 120)
        self.assertEqual(len(delays), 61)
        self.assertEqual(delays, sorted(set(delays)))

    def test_large_zip_has_the_requested_entries(self):
        with zipfile.ZipFile(io.BytesIO(rest.large_zip(1200))) as z:
            names = z.namelist()
        self.assertEqual(len(names), 1200)
        self.assertEqual(names[0], "d000/f000000.txt")
        self.assertEqual(names[-1], "d002/f001199.txt")


class ScriptTest(unittest.TestCase):
    SUBS = {"__ARCHIVE__": '"/sdcard/Download/aj6-q59/q59r.zip"', "__PLUGIN__": '"io.github.supermonster003.autojs6.plugin.three.stack.archive"'}

    def test_every_case_fills_every_placeholder(self):
        for case in rest.CASES:
            for delay in (-1, 0, 250):
                source = rest.script_for(case, delay, self.SUBS if case == "archive" else {})
                self.assertEqual(re.findall(r"__[A-Z]+__", source), [], f"{case} {delay}")
                self.assertIn(f"let delay = {delay};", source)

    def test_owner_cases_drive_the_main_thread_and_session_cases_stop_the_engine(self):
        for case in ("mcp", "stove"):
            source = rest.script_for(case, 10, {})
            self.assertIn("onMain(", source)
            self.assertNotIn("forceStop", source)
        for case in ("archive", "apkbuild", "q60"):
            source = rest.script_for(case, 10, self.SUBS if case == "archive" else {})
            self.assertIn("engine.forceStop()", source)

    def test_only_q60_calibrates_a_cold_call(self):
        self.assertIn("if (true) {", rest.script_for("q60", -1, {}))
        self.assertIn("if (false) {", rest.script_for("archive", -1, self.SUBS))

    def test_mcp_starts_as_the_switch_does_without_its_guide_dialog(self):
        source = rest.script_for("mcp", 0, {})
        self.assertIn('getDeclaredMethod("connect", java.lang.Boolean.TYPE)', source)
        self.assertIn("manual[0] = java.lang.Boolean.FALSE;", source)
        self.assertIn("let start = () => { ownerConnect.invoke(mcpOwner, manual); };", source)
        self.assertNotIn("tool.connect();", source)
        self.assertNotIn("tool.connectIfNotNormallyClosed();", source)

    def test_owner_cases_record_the_controller_only_where_there_is_one(self):
        self.assertIn("let detail = () => String(controller.getStatus().getValue().getState());", rest.script_for("mcp", 0, {}))
        self.assertIn("let detail = () => null;", rest.script_for("stove", 0, {}))

    def test_mcp_restore_opens_once_to_completion_before_the_switch_state(self):
        source = rest.RESTORE_MCP.replace("__DELAY__", "0").replace("__VALUE__", "true")
        self.assertEqual(re.findall(r"__[A-Z]+__", source), [])
        self.assertLess(source.index("onMain(start);"), source.index("tool.setNormallyClosed(true)"))
        self.assertIn("state.reset = waitPhase(", source)
        # The owner's bindings are top-level lets, where waitPhase (declared before them) can reach phase.
        self.assertLess(source.index("let phase = "), source.index("if (!idle(onMain(phase)))"))

    def test_mcp_tears_down_its_tool(self):
        self.assertIn("tool.dispose()", rest.script_for("mcp", 0, {}))
        self.assertNotIn("tool.dispose()", rest.script_for("stove", 0, {}))

    def test_apkbuild_skips_on_a_compatibility_warning(self):
        self.assertIn("state.skip", rest.script_for("apkbuild", 0, {}))


class PluginCallTest(unittest.TestCase):
    def test_a_cancellation_while_the_controller_was_starting_and_never_ran(self):
        self.assertTrue(rest.in_plugin_call({"phaseAtStop": "STARTING", "detailAtStop": "starting", "detailsAfter": ["starting", "stopped"]}))

    def test_an_opening_published_after_the_stop_was_not_cancelled_in_the_plugin(self):
        self.assertFalse(rest.in_plugin_call({"phaseAtStop": "STARTING", "detailAtStop": "starting", "detailsAfter": ["running", "stopped"]}))

    def test_a_cancellation_before_the_plugin_call_or_after_a_refusal(self):
        self.assertFalse(rest.in_plugin_call({"phaseAtStop": "CHECKING", "detailAtStop": "stopped", "detailsAfter": ["stopped"]}))
        self.assertFalse(rest.in_plugin_call({"phaseAtStop": "FAILED", "detailAtStop": "starting", "detailsAfter": ["stopped"]}))
        self.assertFalse(rest.in_plugin_call({"phaseAtStop": "attaching"}))

    def test_the_state_column_names_the_controller(self):
        self.assertEqual(rest.state_at_cancel({"phaseAtStop": "STOPPING", "detailAtStop": "starting", "inPluginCall": True}),
                         "STOPPING (controller starting, in the plugin call)")
        self.assertEqual(rest.state_at_cancel({"phaseAtStop": "attaching"}), "attaching")


class CaseResultTest(unittest.TestCase):
    def test_refused_counts_failed_openings_and_owner_failures(self):
        result = rest.CaseResult("mcp")
        result.runs = [{"openError": "boom"}, {"phaseAtStop": "FAILED"}, {"phaseAtStop": "failed"}, {"phaseAtStop": "RUNNING"}, {}]
        self.assertEqual(result.refused, 3)

    def test_inside_counts_cancellations_before_completion(self):
        result = rest.CaseResult("archive")
        result.runs = [{"inside": True}, {"inside": False}, {"inside": True}]
        self.assertEqual(result.inside, 2)


if __name__ == "__main__":
    unittest.main()
