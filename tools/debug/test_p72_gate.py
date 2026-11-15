"""Host-side checks for p72_gate.py (report parsing and verdicts); no SDK tools or devices.

py -3.12 -I -m unittest discover -s tools/debug -p "test_*.py"
"""
import json
import tempfile
import unittest
from pathlib import Path

import p72_gate


def report(failures=(), baseline=True):
    time = {'rounds': 5, 'pairTolerance': 0.15, 'loopBefore': 101.0, 'callsBefore': 46.0, 'loopAfter': 99.0, 'callsAfter': 47.0,
            'loopRatio': 0.98, 'callsRatio': 1.02, 'loopBeforeRuns': [101.0] * 5, 'callsBeforeRuns': [46.0] * 5,
            'loopAfterRuns': [99.0] * 5, 'callsAfterRuns': [47.0] * 5}
    if baseline:
        time.update({'baselineLoop': 100.3, 'baselineCalls': 45.9, 'baselineTolerance': 0.2, 'loopOff': 100.0, 'callsOff': 46.5,
                     'loopVsBaseline': 0.997, 'callsVsBaseline': 1.013})
    return {'device': 'Sony G8441 API 28', 'hooks': {'offRuns': 10, 'hookedRuns': 0, 'debuggedRunHooks': 2},
            'residue': {'stops': 1, 'enabled': False, 'targets': 0, 'listenersBefore': 3, 'listenersAfter': 3,
                        'uiThreadPaused': False, 'targetCollected': True},
            'time': time, 'status': 'fail' if failures else 'pass', 'failures': list(failures)}


class ParseReportTest(unittest.TestCase):

    def test_the_status_line_of_raw_instrumentation_output_is_read(self):
        output = ('INSTRUMENTATION_STATUS: class=org.autojs.autojs.core.debug.DebugOffGateDeviceTest\n'
                  'INSTRUMENTATION_STATUS: p72_json=' + json.dumps(report()) + '\n'
                  'INSTRUMENTATION_STATUS_CODE: 2\nINSTRUMENTATION_CODE: -1\n')
        self.assertEqual(0, p72_gate.parse_report(output)['hooks']['hookedRuns'])

    def test_no_status_line_gives_none(self):
        self.assertIsNone(p72_gate.parse_report('INSTRUMENTATION_RESULT: shortMsg=Process crashed.\nINSTRUMENTATION_CODE: 0\n'))


class DeviceItemsTest(unittest.TestCase):

    def verdicts(self, failures, baseline=True):
        return {name: ok for name, ok, _ in p72_gate.device_items(report(failures, baseline))}

    def test_a_passing_report_passes_every_item(self):
        self.assertEqual({'hooks': True, 'residue': True, 'time': True}, self.verdicts(()))

    def test_each_failure_lands_on_its_item(self):
        self.assertEqual({'hooks': False, 'residue': True, 'time': True},
                         self.verdicts(['debug hooks in 2 of 10 runs with the service off']))
        self.assertEqual({'hooks': True, 'residue': False, 'time': True}, self.verdicts(['1 targets left']))
        self.assertEqual({'hooks': True, 'residue': False, 'time': True}, self.verdicts(['the target of the session is still reachable']))
        self.assertEqual({'hooks': True, 'residue': True, 'time': False},
                         self.verdicts(['loop off x1.31 of the baseline (tolerance 0.20)']))
        self.assertEqual({'hooks': True, 'residue': True, 'time': False},
                         self.verdicts(['calls after the session x1.22 of before (tolerance 0.15)']))

    def test_the_time_detail_names_the_baseline_only_when_given(self):
        details = {name: detail for name, _, detail in p72_gate.device_items(report())}
        self.assertIn('baseline 100.3 / 45.9', details['time'])
        details = {name: detail for name, _, detail in p72_gate.device_items(report(baseline=False))}
        self.assertNotIn('baseline', details['time'])


class JunitSummaryTest(unittest.TestCase):

    def test_counts_and_missing_results(self):
        with tempfile.TemporaryDirectory() as directory:
            suite = 'org.autojs.autojs.core.debug.DebugResidueTest'
            Path(directory, f'TEST-{suite}.xml').write_text(
                f'<testsuite name="{suite}" tests="2" skipped="0" failures="1" errors="0" timestamp="2026-11-16T10:00:00"/>',
                encoding='utf-8')
            self.assertEqual((2, 1, 0, '2026-11-16T10:00:00'), p72_gate.junit_summary(directory, suite))
            self.assertIsNone(p72_gate.junit_summary(directory, 'org.autojs.autojs.memory.StaticReferenceGuardTest'))
            items = dict((name, ok) for name, ok, _ in p72_gate.run_jvm(directory))
            self.assertEqual({'jvm DebugResidueTest': False, 'jvm StaticReferenceGuardTest': False}, items)


class MarkdownTest(unittest.TestCase):

    def test_the_report_lists_every_item_and_the_runs(self):
        meta = {'date': '20261116', 'identity': {'serial': 'X', 'model': 'G8441', 'sdk': '28', 'versionCode': '6641',
                                                 'versionName': '6.8.1', 'debuggable': True}}
        items = [('guard', True, '173 generated rows'), ('hooks', False, 'hooked runs 1 / 10')]
        text = p72_gate.markdown(meta, items, report(['debug hooks in 1 of 10 runs with the service off']))
        self.assertIn('| guard | PASS | 173 generated rows |', text)
        self.assertIn('| hooks | FAIL | hooked runs 1 / 10 |', text)
        self.assertIn('| before | 101.0, 101.0, 101.0, 101.0, 101.0 |', text)
        self.assertIn('- debug hooks in 1 of 10 runs with the service off', text)


if __name__ == '__main__':
    unittest.main()
