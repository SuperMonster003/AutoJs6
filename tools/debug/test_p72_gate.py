"""Host-side checks for p72_gate.py (report parsing and verdicts); no SDK tools or devices.

py -3.12 -I -m unittest discover -s tools/debug -p "test_*.py"
"""
import json
import tempfile
import unittest
from pathlib import Path

import p72_gate


def report(failures=(), baseline=True):
    time = {'warmUp': 3, 'rounds': 5, 'pairTolerance': 0.15, 'loopBefore': 101.0, 'callsBefore': 46.0, 'loopAfter': 99.0, 'callsAfter': 47.0,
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

    def test_the_time_detail_names_the_warm_up_runs(self):
        details = {name: detail for name, _, detail in p72_gate.device_items(report())}
        self.assertTrue(details['time'].startswith('3 warm-up + 5 runs each; '))
        old = report()
        del old['time']['warmUp']
        details = {name: detail for name, _, detail in p72_gate.device_items(old)}
        self.assertTrue(details['time'].startswith('1 warm-up + 5 runs each; '))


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


def run_line(label, mode, local, prop, elem, closure=500.0, fib=60.0, tail='r=599994/199999/199685/100000/6765 watched=0'):
    return f'RUN {label} {mode} local={local:.3f} prop={prop:.3f} elem={elem:.3f} closure={closure:.3f} fib={fib:.3f} {tail}'


def process(label, factor=1.0, rounds=3, modes=('m0', 'm1'), tail=None):
    """The parsed runs of one benchmark process of one jar: m0 100 / 200 / 300 ms times factor, m1 10 % slower."""
    lines = ['PROCESS pid=1 labels=[%s] modes=%s' % (label, ','.join(modes)), 'WARM %s m0 local=999.0 prop=999.0' % label]
    for r in range(rounds):
        for mode in modes:
            slow = {'m0': 1.0, 'm1': 1.1, 'h': 1.5}[mode] * factor
            extra = tail or ('r=599994/199999/199685/100000/6765 ' + (
                'watched=4 registers=1 hits=200001/200000/195/100000' if mode == 'h' else 'watched=0'))
            lines.append(run_line(label, mode, (100 + r) * slow, 200 * slow, 300 * slow, 500 * slow, 60 * slow, extra))
    return p72_gate.parse_dbp('\n'.join(lines) + '\n')


def dbp_report(b_factor=1.0, aa_factor=1.0, problems=(), watch_problems=()):
    processes = []
    for _ in range(3):
        processes += [process('A'), process('B', b_factor), process('A2', aa_factor)]
    values = {label: {mode: p72_gate.dbp_values(processes, label, mode)[0] for mode in ('m0', 'm1')} for label in ('A', 'B', 'A2')}
    hits, per = p72_gate.dbp_hit_costs([process('B', modes=('m1', 'h'))])
    return {'original': {'source': 'git blob 66c53fc060', 'sha256': 'cc9bdd7a' * 8}, 'hooked': {'path': 'libs/x.jar', 'sha256': 'af6eb5bb' * 8},
            'processes': 3, 'hitProcesses': 1, 'warmup': 1, 'rounds': 3, 'tolerance': 0.05, 'values': values,
            'ratios': {m: p72_gate.dbp_ratio(values['B'][m], values['A'][m]) for m in ('m0', 'm1')},
            'aa': {m: p72_gate.dbp_ratio(values['A2'][m], values['A'][m]) for m in ('m0', 'm1')},
            'perProcess': {label: p72_gate.dbp_values(processes, label, 'm0')[1] for label in ('A', 'B', 'A2')},
            'hits': hits, 'hitsPerProcess': per, 'hitCounts': '200001/200000/195/100000', 'problems': list(problems),
            'watchProblems': list(watch_problems)}


class DbpTest(unittest.TestCase):

    def test_run_lines_are_parsed_and_warm_up_lines_skipped(self):
        runs = process('B')
        self.assertEqual(6, len(runs))
        self.assertEqual({'label': 'B', 'mode': 'm0', 'local': 100.0, 'prop': 200.0, 'elem': 300.0, 'closure': 500.0, 'fib': 60.0,
                          'r': '599994/199999/199685/100000/6765', 'watched': '0'}, runs[0])

    def test_the_value_of_a_jar_is_the_median_of_the_per_process_medians(self):
        processes = [process('A'), process('A', 1.2), process('A', 0.9), process('B')]
        value, per = p72_gate.dbp_values(processes, 'A', 'm0')
        self.assertEqual(3, len(per))
        self.assertAlmostEqual(101.0, value['local'])  # medians 101, 121.2, 90.9
        self.assertAlmostEqual(200.0, value['prop'])
        self.assertIsNone(p72_gate.dbp_values(processes, 'A2', 'm0')[0])
        self.assertAlmostEqual(1.1, p72_gate.dbp_ratio(p72_gate.dbp_values(processes, 'A', 'm1')[0], value)['elem'])

    def test_the_cost_of_a_hit_is_h_minus_m1_per_write_in_us(self):
        hits, per = p72_gate.dbp_hit_costs([process('B', modes=('m1', 'h'))])
        self.assertEqual(1, len(per))
        self.assertAlmostEqual((151.5 - 111.1) * 1000 / 200000, hits['local'])  # medians of 101 x 1.5 and 101 x 1.1
        self.assertAlmostEqual((300 - 220) * 1000 / 200000, hits['prop'])
        self.assertAlmostEqual((750 - 550) * 1000 / 100000, hits['closure'])
        self.assertIsNone(p72_gate.dbp_hit_costs([process('B')])[0])

    def test_problems_name_missing_runs_differing_results_and_watches_not_placed(self):
        complete = [process('A'), process('B')]
        self.assertEqual(([], []), p72_gate.dbp_problems(complete, [process('B', modes=('m1', 'h'))], 6, 6))
        problems, _ = p72_gate.dbp_problems([process('A', rounds=2), process('B')], [], 6, 6)
        self.assertEqual(['process 1 (A): 4 of 6 runs'], problems)
        problems, _ = p72_gate.dbp_problems([process('A'), process('B', tail='r=1/2/3/4/5 watched=0')], [], 6, 6)
        self.assertIn('the results differ', problems[0])
        unwatched = process('B', modes=('m1', 'h'), tail='r=599994/199999/199685/100000/6765 watched=3 registers=0 hits=0/1/1/1')
        _, watch_problems = p72_gate.dbp_problems(complete, [unwatched], 6, 6)
        self.assertEqual(['hit process 1: watched 3, registers 0, hits 0/1/1/1'], watch_problems)

    def test_dbp_passes_within_the_tolerance_and_names_the_workloads_over_it(self):
        items = {name: (ok, detail) for name, ok, detail in p72_gate.dbp_items(dbp_report(1.04))}
        self.assertTrue(items['dbp'][0])
        self.assertIn('B/A local / prop / elem 1.040 / 1.040 / 1.040 (A / A 1.000 / 1.000 / 1.000)', items['dbp'][1])
        self.assertTrue(items['dbp hits'][0])
        self.assertIn('register local 0.20, property 0.40', items['dbp hits'][1])
        items = {name: (ok, detail) for name, ok, detail in p72_gate.dbp_items(dbp_report(1.06, aa_factor=1.03))}
        self.assertFalse(items['dbp'][0])
        self.assertIn('over the tolerance: local, prop, elem', items['dbp'][1])
        self.assertIn('A / A 1.030', items['dbp'][1])

    def test_a_noisy_control_does_not_rescue_a_ratio_over_the_tolerance_nor_problems_pass(self):
        self.assertFalse(p72_gate.dbp_items(dbp_report(1.051, aa_factor=1.06))[0][1])
        self.assertFalse(p72_gate.dbp_items(dbp_report(1.0, problems=['process 2 (B): 0 of 6 runs']))[0][1])
        items = p72_gate.dbp_items(dbp_report(1.0, watch_problems=['hit process 1: watched 3, registers 1, hits 1/1/0/1']))
        self.assertEqual([('dbp', True), ('dbp hits', False)], [(name, ok) for name, ok, _ in items])
        self.assertEqual([('dbp', False)], [(name, ok) for name, ok, _ in p72_gate.dbp_items({'error': 'no javac'})])

    def test_the_original_jar_given_is_used_as_is(self):
        args = type('Args', (), {'dbp_original_jar': 'E:/x/original.jar'})()
        jar, source = p72_gate.original_jar(args, Path('unused'))
        self.assertEqual(Path('E:/x/original.jar'), jar)
        self.assertEqual('given: E:/x/original.jar', source)

    def test_the_cpu_mask_leaves_out_the_little_cluster(self):
        xq_at72 = {0: 1804800, 1: 1804800, 2: 1804800, 3: 1804800, 4: 2419200, 5: 2419200, 6: 2419200, 7: 2841600}
        self.assertEqual('f0', p72_gate.fast_cpu_mask(xq_at72))
        self.assertEqual('f0', p72_gate.fast_cpu_mask({0: 1900800, 1: 1900800, 2: 1900800, 3: 1900800, 4: 2457600, 5: 2457600,
                                                       6: 2457600, 7: 2457600}))
        self.assertIsNone(p72_gate.fast_cpu_mask({0: 2000000, 1: 2000000}))
        self.assertEqual('6', p72_gate.fast_cpu_mask({0: 1000, 1: 2000, 2: 3000, 3: 0}))
        self.assertIsNone(p72_gate.dbp_cpu_mask('unused', 'all'))
        self.assertEqual('70', p72_gate.dbp_cpu_mask('unused', '70'))

    def test_the_newest_sdk_versions_sort_last(self):
        names = ['android-36', 'android-37.0', 'android-36.1', 'android-35']
        self.assertEqual('android-37.0', max(names, key=p72_gate.version_key))
        self.assertEqual('37.0.0', max(['35.0.1', '36.1.0', '37.0.0', '36.0.0'], key=p72_gate.version_key))

    def test_the_markdown_section_has_the_ratios_the_processes_and_the_hits(self):
        lines = p72_gate.dbp_markdown(dbp_report(1.02))
        text = '\n'.join(lines)
        self.assertIn('## Data breakpoint hooks (dbp, 3-Probe P10.2g)', text)
        self.assertIn('| B/A m0 | 1.020 | 1.020 | 1.020 | 1.020 | 1.020 |', text)
        self.assertIn('| A/A m1 | 1.000 | 1.000 | 1.000 | 1.000 | 1.000 |', text)
        self.assertIn('| 3 | 101.0 / 200.0 / 300.0 | 103.0 / 204.0 / 306.0 | 101.0 / 200.0 / 300.0 |', text)
        self.assertIn('| register local | 0.202 |', text)
        self.assertEqual([], p72_gate.dbp_markdown(None))
        self.assertEqual([], p72_gate.dbp_markdown({'error': 'x'}))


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
