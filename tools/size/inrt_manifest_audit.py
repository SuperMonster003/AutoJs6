"""Manifest audit of the inrt template and of packaged apps (docs/inrt-slim/ROADMAP.md P0.3).

Input: a merged manifest (`app/build/intermediates/merged_manifests/inrtRelease/...`), a template APK or an APK built
by the template plugin (decoded with `apkanalyzer manifest print`). Every component (activity, activity-alias, service,
receiver, provider) is looked up in the allowlist tools/size/inrt-manifest-allowlist.txt:

- components outside the allowlist, and allowlisted components with an intent-filter action the list does not allow,
  are reported with their exported state, process and permission; the exit status is then 1;
- `[extra ...]` sections of the allowlist only label known surplus components (research-04 A / B); they are still
  reported (with the label) and still fail; a label whose component is gone is listed so that the line gets removed;
- `if=<tag>` marks a conditional declaration (a build option, D7): allowed present or absent; `--expect-absent TAG`
  / `--expect-present TAG` turn it into a check for an APK built with that option off / on.

`--compare BEFORE` compares the input with an earlier manifest instead (for example the app flavor merged manifest
before and after a declaration moved from main to the app flavor): components, their attributes, intent-filters and
meta-data, uses-permission, permission, queries and the application attributes; any difference exits with status 1.

Usage:
  py -3.12 -I tools/size/inrt_manifest_audit.py MANIFEST.xml|APK [--allowlist LIST] [--markdown OUT.md] [--json OUT.json]
      [--expect-absent TAG ...] [--expect-present TAG ...] [--suggest] [--apkanalyzer PATH]
  py -3.12 -I tools/size/inrt_manifest_audit.py AFTER.xml|APK --compare BEFORE.xml|APK [--markdown OUT.md]

zh-CN:

inrt 模板与打包应用的清单审计 (docs/inrt-slim/ROADMAP.md P0.3). 输入合并清单, 模板 APK 或模板插件打出的 APK
(用 `apkanalyzer manifest print` 解码). 每个组件对照允许名单 tools/size/inrt-manifest-allowlist.txt: 名单外的组件,
以及带名单未允许的 intent-filter action 的组件, 连同 exported 状态, 进程与权限一起列出, 此时退出码为 1; 名单里的
`[extra ...]` 段只给已知的多余组件 (research-04 A / B) 加标注, 仍然列出并判失败, 组件已不在时提示删除该行;
`if=<标记>` 表示条件声明 (打包选项, D7), 在与不在都允许, `--expect-absent` / `--expect-present` 用于检查关闭 / 打开该选项打出的 APK.
`--compare 改前清单` 改为比较两份清单 (组件及其属性, intent-filter, meta-data, uses-permission, permission, queries,
application 属性), 有差异时退出码为 1.
"""
from __future__ import annotations

import argparse
import collections
import datetime
import json
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import apk_size_report  # noqa: E402
import inrt_gate_hints as hints  # noqa: E402

A = "{http://schemas.android.com/apk/res/android}"
KINDS = ("activity", "activity-alias", "service", "receiver", "provider")
PREFIX = "org.autojs.autojs."


def short(name):
    return "~." + name[len(PREFIX):] if name and name.startswith(PREFIX) else name


def read_manifest(path, apkanalyzer=None):
    path = Path(path)
    if path.suffix.lower() == ".apk":
        tool = apk_size_report.find_apkanalyzer(apkanalyzer)
        if not tool:
            raise SystemExit("apkanalyzer not found; pass --apkanalyzer")
        out = subprocess.run([tool, "manifest", "print", str(path)], capture_output=True, text=True, encoding="utf-8",
                             errors="replace")
        if out.returncode != 0:
            raise SystemExit("apkanalyzer manifest print failed: " + out.stderr.strip()[-300:])
        text = out.stdout
    else:
        text = path.read_text(encoding="utf-8")
    return ET.fromstring(text)


def attr(element, name):
    return element.get(A + name)


def components(root):
    """{(kind, name): element}; names are resolved against the manifest package when relative."""
    package = root.get("package") or ""
    result = {}
    application = root.find("application")
    if application is None:
        return result
    for element in application:
        if element.tag not in KINDS:
            continue
        name = attr(element, "name") or ""
        if name.startswith("."):
            name = package + name
        elif "." not in name:
            name = package + "." + name
        result[(element.tag, name)] = element
    return result


def actions_of(element):
    return sorted({attr(a, "name") for f in element.findall("intent-filter") for a in f.findall("action")})


def exported_state(element):
    value = attr(element, "exported")
    if value is not None:
        return value
    return "implicit-%s" % ("true" if element.find("intent-filter") is not None else "false")


def load_allowlist(path):
    """{(kind, name): {"status": allow|conditional|extra, "actions": set, "tag": str, "ref": str, "section": str}}."""
    entries = {}
    section = "keep"
    for number, raw in enumerate(Path(path).read_text(encoding="utf-8").splitlines(), 1):
        line = raw.split("#", 1)[0].strip()
        if not line:
            continue
        if line.startswith("["):
            section = line[1:line.index("]")].strip()
            continue
        fields = line.split()
        if len(fields) < 2 or fields[0] not in KINDS:
            raise SystemExit("%s:%d: expected `<kind> <name> [key=value ...]`" % (path, number))
        options = dict(field.split("=", 1) for field in fields[2:] if "=" in field)
        kind = section.split(None, 1)[0].split(":", 1)[0].lower()
        status = "extra" if kind == "extra" else "conditional" if "if" in options else "allow"
        entries[(fields[0], fields[1])] = {
            "status": status,
            "actions": set(filter(None, options.get("actions", "").split(","))),
            "tag": options.get("if", ""),
            "ref": options.get("ref", ""),
            "section": section,
        }
    return entries


def audit(root, allowlist, expect_absent=(), expect_present=()):
    found = components(root)
    extras, unexpected_actions, conditional, failures = [], [], [], []
    for key, element in sorted(found.items(), key=lambda kv: kv[0][1]):
        kind, name = key
        entry = allowlist.get(key)
        row = {"kind": kind, "name": name, "exported": exported_state(element), "process": attr(element, "process") or "",
               "permission": attr(element, "permission") or "", "actions": actions_of(element),
               "enabled": attr(element, "enabled") or "", "ref": entry["ref"] if entry else "",
               "section": entry["section"] if entry else ""}
        if entry is None or entry["status"] == "extra":
            extras.append(row)
            continue
        extra_actions = sorted(set(row["actions"]) - entry["actions"])
        if extra_actions:
            unexpected_actions.append(dict(row, unexpectedActions=extra_actions))
        if entry["status"] == "conditional":
            conditional.append({"tag": entry["tag"], "kind": kind, "name": name, "present": True})
    for key, entry in allowlist.items():
        if entry["status"] == "conditional" and key not in found:
            conditional.append({"tag": entry["tag"], "kind": key[0], "name": key[1], "present": False})
    for item in conditional:
        if item["present"] and item["tag"] in expect_absent:
            failures.append("conditional %s (%s) is declared, expected absent" % (short(item["name"]), item["tag"]))
        if not item["present"] and item["tag"] in expect_present:
            failures.append("conditional %s (%s) is missing, expected present" % (short(item["name"]), item["tag"]))
    gone_labels = sorted(short(k[1]) for k, e in allowlist.items() if e["status"] == "extra" and k not in found)
    missing = sorted(short(k[1]) for k, e in allowlist.items() if e["status"] == "allow" and k not in found)
    if extras:
        failures.append("%d components outside the allowlist" % len(extras))
    if unexpected_actions:
        failures.append("%d allowlisted components with actions the allowlist does not allow" % len(unexpected_actions))
    by_ref = collections.Counter(row["ref"] or "(unlabelled)" for row in extras)
    return {
        "package": root.get("package"),
        "components": len(found),
        "extras": extras,
        "extrasByRef": dict(sorted(by_ref.items())),
        "unexpectedActions": unexpected_actions,
        "conditional": sorted(conditional, key=lambda item: (item["tag"], item["name"])),
        "goneLabels": gone_labels,
        "missingAllowed": missing,
        "failures": failures,
    }


def suggest(report):
    lines = []
    for row in report["extras"] + report["unexpectedActions"]:
        actions = row["actions"]
        lines.append("%s %s%s" % (row["kind"], row["name"], " actions=" + ",".join(actions) if actions else ""))
    return lines


def render_audit(report, source):
    lines = ["# inrt 清单审计", "", "生成时间: %s; 输入: %s; 包名 %s, 组件 %d 个" % (
        datetime.datetime.now().strftime("%Y-%m-%d %H:%M"), source, report["package"], report["components"]), "",
        "结果: " + ("通过" if not report["failures"] else "不通过 (" + "; ".join(report["failures"]) + ")"), ""]
    lines += ["## 名单外的组件 (%d)" % len(report["extras"]), "",
              "按标注: " + (", ".join("%s %d" % kv for kv in report["extrasByRef"].items()) or "-"), "",
              "| 标注 | 类型 | 组件 | exported | 进程 | 权限 | action |", "| --- | --- | --- | --- | --- | --- | --- |"]
    for row in sorted(report["extras"], key=lambda r: (r["ref"] or "~", r["name"])):
        lines.append("| %s | %s | `%s` | %s | %s | %s | %s |" % (
            row["ref"] or "(无)", row["kind"], short(row["name"]), row["exported"], row["process"] or "-",
            short(row["permission"]) or "-", ", ".join(a.replace("android.intent.action.", "A.") for a in row["actions"]) or "-"))
    if report["unexpectedActions"]:
        lines += ["", "## 名单未允许的 action", ""]
        lines += ["- `%s`: %s" % (short(r["name"]), ", ".join(r["unexpectedActions"])) for r in report["unexpectedActions"]]
    lines += ["", "## 条件声明", ""]
    lines += ["- %s: `%s` %s" % (c["tag"], short(c["name"]), "声明" if c["present"] else "未声明") for c in report["conditional"]] or ["- (无)"]
    if report["goneLabels"]:
        lines += ["", "## 已不在清单里的 extra 标注 (删除名单中的对应行)", ""] + ["- `%s`" % n for n in report["goneLabels"]]
    if report["missingAllowed"]:
        lines += ["", "## 名单允许但未声明的组件 (%d, 仅提示)" % len(report["missingAllowed"]), ""]
        lines += ["- `%s`" % n for n in report["missingAllowed"]]
    return "\n".join(lines).rstrip() + "\n"


def normalize(root):
    def element_key(element):
        return ET.tostring(canonical(element), encoding="unicode")

    def canonical(element):
        clone = ET.Element(element.tag, dict(sorted(element.attrib.items())))
        for child in sorted(element, key=lambda c: (c.tag, ET.tostring(canonical(c), encoding="unicode"))):
            clone.append(canonical(child))
        return clone

    result = {"components": {}, "uses-permission": set(), "permission": set(), "queries": set(), "application": {}}
    for (kind, name), element in components(root).items():
        result["components"]["%s %s" % (kind, name)] = {
            "attributes": dict(sorted((k.replace(A, "android:"), v) for k, v in element.attrib.items())),
            "children": sorted(element_key(child) for child in element),
        }
    for tag in ("uses-permission", "uses-permission-sdk-23", "permission"):
        for element in root.findall(tag):
            result["permission" if tag == "permission" else "uses-permission"].add(element_key(element))
    for queries in root.findall("queries"):
        for child in queries:
            result["queries"].add(element_key(child))
    application = root.find("application")
    if application is not None:
        result["application"] = dict(sorted((k.replace(A, "android:"), v) for k, v in application.attrib.items()))
    return result


def compare(after, before):
    a, b = normalize(after), normalize(before)
    diff = {"addedComponents": sorted(set(a["components"]) - set(b["components"])),
            "removedComponents": sorted(set(b["components"]) - set(a["components"])), "changedComponents": {}}
    for key in sorted(set(a["components"]) & set(b["components"])):
        x, y = a["components"][key], b["components"][key]
        changes = []
        for name in sorted(set(x["attributes"]) | set(y["attributes"])):
            if x["attributes"].get(name) != y["attributes"].get(name):
                changes.append("%s: %s -> %s" % (name, y["attributes"].get(name), x["attributes"].get(name)))
        if x["children"] != y["children"]:
            changes.append("intent-filter / meta-data differ (%d -> %d children)" % (len(y["children"]), len(x["children"])))
        if changes:
            diff["changedComponents"][key] = changes
    for tag in ("uses-permission", "permission", "queries"):
        diff[tag] = {"added": sorted(a[tag] - b[tag]), "removed": sorted(b[tag] - a[tag])}
    diff["application"] = ["%s: %s -> %s" % (k, b["application"].get(k), a["application"].get(k))
                           for k in sorted(set(a["application"]) | set(b["application"]))
                           if a["application"].get(k) != b["application"].get(k)]
    diff["equal"] = not (diff["addedComponents"] or diff["removedComponents"] or diff["changedComponents"] or diff["application"]
                         or any(diff[t]["added"] or diff[t]["removed"] for t in ("uses-permission", "permission", "queries")))
    diff["components"] = {"after": len(a["components"]), "before": len(b["components"])}
    return diff


def render_compare(diff, after, before):
    lines = ["# 清单比较", "", "改后: %s; 改前: %s; 组件 %d -> %d" % (after, before, diff["components"]["before"],
                                                              diff["components"]["after"]), "",
             "结果: " + ("等价" if diff["equal"] else "不等价"), ""]
    for title, key in (("新增组件", "addedComponents"), ("删除组件", "removedComponents")):
        lines += ["## %s (%d)" % (title, len(diff[key])), ""] + ["- `%s`" % k for k in diff[key]] + [""]
    lines += ["## 属性变化的组件 (%d)" % len(diff["changedComponents"]), ""]
    for key, changes in diff["changedComponents"].items():
        lines.append("- `%s`: %s" % (key, "; ".join(changes)))
    for tag in ("uses-permission", "permission", "queries"):
        lines += ["", "## %s: 新增 %d, 删除 %d" % (tag, len(diff[tag]["added"]), len(diff[tag]["removed"])), ""]
        lines += ["- + `%s`" % x for x in diff[tag]["added"]] + ["- - `%s`" % x for x in diff[tag]["removed"]]
    if diff["application"]:
        lines += ["", "## application 属性", ""] + ["- %s" % x for x in diff["application"]]
    return "\n".join(lines).rstrip() + "\n"


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("manifest", help="merged manifest XML or APK")
    parser.add_argument("--allowlist", default=str(Path(__file__).resolve().parent / "inrt-manifest-allowlist.txt"))
    parser.add_argument("--compare", metavar="BEFORE", help="compare with an earlier manifest XML or APK instead of auditing")
    parser.add_argument("--expect-absent", action="append", default=[], metavar="TAG")
    parser.add_argument("--expect-present", action="append", default=[], metavar="TAG")
    parser.add_argument("--suggest", action="store_true", help="print allowlist lines for the reported components")
    parser.add_argument("--markdown")
    parser.add_argument("--json")
    parser.add_argument("--apkanalyzer")
    args = parser.parse_args(argv)

    root = read_manifest(args.manifest, args.apkanalyzer)
    if args.compare:
        diff = compare(root, read_manifest(args.compare, args.apkanalyzer))
        document, text = diff, render_compare(diff, args.manifest, args.compare)
        print("%s: components %d -> %d, added %d, removed %d, changed %d" % (
            "EQUAL" if diff["equal"] else "DIFFERENT", diff["components"]["before"], diff["components"]["after"],
            len(diff["addedComponents"]), len(diff["removedComponents"]), len(diff["changedComponents"])))
        status = 0 if diff["equal"] else 1
    else:
        report = audit(root, load_allowlist(args.allowlist), args.expect_absent, args.expect_present)
        document, text = report, render_audit(report, Path(args.manifest).name)
        print("%s: %d components, %d outside the allowlist (%s), %d with unexpected actions" % (
            "PASS" if not report["failures"] else "FAIL", report["components"], len(report["extras"]),
            ", ".join("%s %d" % kv for kv in report["extrasByRef"].items()) or "-", len(report["unexpectedActions"])))
        for failure in report["failures"]:
            print("  " + failure)
        for row in report["extras"]:
            print("  outside the allowlist: %s %s (exported %s%s%s)" % (
                row["kind"], row["name"], row["exported"], ", process " + row["process"] if row["process"] else "",
                ", known surplus " + row["ref"] if row["ref"] else ""))
        for row in report["unexpectedActions"]:
            print("  actions the allowlist does not allow: %s %s: %s" % (row["kind"], row["name"], ", ".join(row["unexpectedActions"])))
        if args.suggest:
            print("\n".join(suggest(report)))
        if report["failures"]:
            hints.show("manifest")
        status = 1 if report["failures"] else 0
    if args.json:
        Path(args.json).write_text(json.dumps(document, ensure_ascii=False, indent=1, default=sorted) + "\n", encoding="utf-8", newline="\n")
    if args.markdown:
        Path(args.markdown).write_text(text, encoding="utf-8", newline="\n")
    return status


if __name__ == "__main__":
    sys.exit(main())
