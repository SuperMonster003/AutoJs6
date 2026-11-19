"""Checks that new or changed text uses ASCII punctuation only (COMMON_AGENTS.md "全角与半角标点").

The inventory of COMMON_AGENTS.md: non-ASCII Unicode punctuation (categories P*, except U+00B7), arrows U+2190-U+21FF,
the ideographic space U+3000 and the full-width forms U+FF01-U+FF65. Language characters themselves (kana, the long
vowel mark, Arabic letters) are not checked.

By default the lines added since a revision are checked (git diff of the working tree against --since, default HEAD, plus
untracked files), so a backlog in the same files does not hide new problems; --all checks whole files.

Default paths (plugin-center, 2026-11-15): the string resources of all values* directories, the changelog sources, the
plugin-center docs and evidence, the Plugin Center sources and tests, and tools/plugin-center. Paths given on the command
line replace them (git pathspecs, relative to the repository root).

Usage:
  py -3.12 -I tools/plugin-center/ascii_punctuation_check.py [--since REV] [--all] [PATHSPEC ...]

Prints one line per finding (file:line, the characters with their code points, an excerpt) and a summary line; exits with
1 when anything is found.

zh-CN: 检查新增或改动的文案只用 ASCII 标点 (COMMON_AGENTS.md "全角与半角标点"). 盘点范围同 COMMON_AGENTS.md: 非 ASCII 的 Unicode 标点
(类别 P*, 排除 U+00B7), 箭头 U+2190-U+21FF, 全角空格 U+3000 与全角形式 U+FF01-U+FF65; 假名, 长音符, 阿拉伯字母等文字本身不查. 默认只查自
--since (默认 HEAD) 以来新增的行 (工作区对该修订的 git diff, 加上未跟踪文件), 同一文件里的积压不会掩盖新问题; --all 检查整个文件. 默认路径为
各 values* 目录的字符串资源, changelog 源文件, plugin-center 文档与证据, 插件中心源码与测试, 以及 tools/plugin-center; 命令行给出的路径
(git pathspec, 相对仓库根目录) 取代默认路径. 每个问题输出一行 (文件:行, 字符与码位, 摘录) 并输出汇总行; 有问题时退出码为 1.
"""
import argparse
import pathlib
import subprocess
import sys
import unicodedata

ROOT = pathlib.Path(__file__).resolve().parents[2]

DEFAULT_PATHS = [
    ':(glob)app/src/main/res/values*/*.xml',
    ':(glob).changelog/lang_*.json',
    ':(glob)docs/plugin-center/**',
    ':(glob)app/src/main/java/org/autojs/autojs/core/plugin/center/**',
    ':(glob)app/src/test/java/org/autojs/autojs/core/plugin/center/**',
    ':(glob)app/src/androidTest/java/org/autojs/autojs/core/plugin/center/**',
    # The plugin center pages belong to the host UI cluster in the app flavor source sets (docs/inrt-slim/ROADMAP.md P4.3).
    ':(glob)app/src/app/java/org/autojs/autojs/core/plugin/center/**',
    ':(glob)app/src/testApp/java/org/autojs/autojs/core/plugin/center/**',
    ':(glob)app/src/androidTestApp/java/org/autojs/autojs/core/plugin/center/**',
    ':(glob)tools/plugin-center/**',
]

TEXT_SUFFIXES = {'.xml', '.json', '.md', '.kt', '.java', '.py', '.txt', '.js', '.ts', '.gradle', '.kts', '.properties'}


def is_bad(c):
    code = ord(c)
    if code < 0x80 or code == 0x00B7:
        return False
    if 0x2190 <= code <= 0x21FF or code == 0x3000 or 0xFF01 <= code <= 0xFF65:
        return True
    return unicodedata.category(c).startswith('P')


def git(*args):
    result = subprocess.run(['git', '-C', str(ROOT), *args], capture_output=True)
    if result.returncode != 0:
        sys.exit('git %s failed: %s' % (' '.join(args), result.stderr.decode('utf-8', 'replace').strip()))
    return result.stdout.decode('utf-8', 'replace')


def is_text(path):
    return pathlib.PurePosixPath(path).suffix.lower() in TEXT_SUFFIXES


def whole_file_lines(path):
    file = ROOT / path
    if not file.is_file() or not is_text(path):
        return []
    text = file.read_bytes().decode('utf-8', 'replace')
    return [(i, line.rstrip('\r')) for i, line in enumerate(text.split('\n'), 1)]


def added_lines(since, paths):
    """Yields (path, line number, text) for the lines added since [since], untracked files included."""
    diff = git('diff', '--unified=0', '--no-color', '--no-ext-diff', '--diff-filter=AMR', since, '--', *paths)
    path = None
    number = 0
    for raw in diff.split('\n'):
        if raw.startswith('+++ '):
            target = raw[4:]
            path = target[2:] if target.startswith('b/') else None
        elif raw.startswith('@@'):
            # @@ -a,b +c,d @@
            plus = raw.split('+', 1)[1].split(' ', 1)[0]
            number = int(plus.split(',')[0])
        elif raw.startswith('+') and path and is_text(path):
            yield path, number, raw[1:].rstrip('\r')
            number += 1
    for untracked in git('ls-files', '--others', '--exclude-standard', '--', *paths).split('\n'):
        if untracked:
            for number, line in whole_file_lines(untracked):
                yield untracked, number, line


def all_lines(paths):
    for path in git('ls-files', '--cached', '--others', '--exclude-standard', '--', *paths).split('\n'):
        if path:
            for number, line in whole_file_lines(path):
                yield path, number, line


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('--since', default='HEAD', help='the revision the added lines are counted from (default HEAD)')
    parser.add_argument('--all', action='store_true', help='check whole files instead of the added lines')
    parser.add_argument('paths', nargs='*', help='git pathspecs relative to the repository root (default: plugin-center paths)')
    args = parser.parse_args()
    paths = args.paths or DEFAULT_PATHS
    lines = all_lines(paths) if args.all else added_lines(args.since, paths)
    checked = 0
    files = set()
    findings = 0
    for path, number, text in lines:
        checked += 1
        files.add(path)
        bad = sorted({c for c in text if is_bad(c)})
        if bad:
            findings += 1
            first = min(text.index(c) for c in bad)
            excerpt = text[max(0, first - 30):first + 30].strip()
            print('%s:%d: %s | %s' % (path, number, ', '.join('%s U+%04X' % (c, ord(c)) for c in bad), excerpt))
    scope = 'whole files' if args.all else 'lines added since %s' % args.since
    status = 'PASS' if findings == 0 else 'FAIL'
    print('%s ascii punctuation: %d lines in %d files checked (%s), %d with non-ASCII punctuation' % (
        status, checked, len(files), scope, findings))
    return 0 if findings == 0 else 1


if __name__ == '__main__':
    if hasattr(sys.stdout, 'reconfigure'):
        sys.stdout.reconfigure(encoding='utf-8', errors='replace')
    sys.exit(main())
