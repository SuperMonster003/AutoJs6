"""Checks the ui-theme token source draft (P0.3).

zh-CN: 校验 ui-theme 的 token 源表草稿 (P0.3): 每个风格覆盖 roles.json 的全部角色, 引用可解析,
经典的取值与宿主现有资源逐项相等. 在宿主仓库根目录运行: py -3.12 -I docs/ui-theme/tokens-draft/verify.py
"""
from __future__ import annotations

import glob
import json
import os
import re
import sys
import xml.etree.ElementTree as ET

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.abspath(os.path.join(HERE, "..", "..", ".."))
STYLES = ["classic", "material3", "glass", "terminal", "pop"]
RES_ROOTS = ["app/src/main/res", "app/src/app/res", "modules/material-dialogs/src/main/res"]
GRADLE_HOME = os.environ.get("GRADLE_USER_HOME") or os.path.join(os.path.expanduser("~"), ".gradle")
LIB_AARS = {"appcompat": "appcompat-1.7.1", "material": "material-1.13.0", "cardview": "cardview-1.0.0"}
ANDROID_COLORS = {"white": "#FFFFFFFF", "black": "#FF000000", "transparent": "#00000000"}
HEX = re.compile(r"^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")


def load_values(dirs: list[str]) -> dict[str, str]:
    table: dict[str, str] = {}
    for d in dirs:
        for path in sorted(glob.glob(os.path.join(d, "*.xml"))):
            try:
                root = ET.parse(path).getroot()
            except ET.ParseError:
                continue
            for el in root:
                name = el.get("name")
                if not name or el.tag not in ("color", "dimen", "item"):
                    continue
                kind = el.get("type", el.tag) if el.tag == "item" else el.tag
                if kind not in ("color", "dimen"):
                    continue
                table[f"{kind}/{name}"] = (el.text or "").strip()
    return table


def resource_tables() -> tuple[dict[str, str], dict[str, str]]:
    day_dirs = [os.path.join(REPO, r, "values") for r in RES_ROOTS]
    night_dirs = [os.path.join(REPO, r, "values-night") for r in RES_ROOTS]
    day = load_values(day_dirs)
    night = dict(day)
    night.update(load_values(night_dirs))
    return day, night


def resolve(ref: str, table: dict[str, str], depth: int = 0) -> str | None:
    if depth > 12:
        return None
    ref = ref.strip()
    if ref.startswith("@android:color/"):
        return ANDROID_COLORS.get(ref.split("/", 1)[1])
    if ref.startswith("@"):
        key = ref[1:]
        raw = table.get(key)
        return None if raw is None else resolve(raw, table, depth + 1)
    return ref


def norm_color(v: str) -> str:
    v = v.strip().upper()
    if len(v) == 7:
        return "#FF" + v[1:]
    return v


def norm_dimen(v: str) -> str:
    m = re.match(r"^(-?[0-9.]+)\s*([a-z]+)$", v.strip())
    if not m:
        return v.strip()
    num = float(m.group(1))
    return f"{num:g}{m.group(2)}"


def same(expected, actual: str | None) -> bool:
    if actual is None or expected is None:
        return False
    exp = str(expected)
    if re.match(r"^[0-9.]+sp/[0-9]+$", exp):
        exp = exp.split("/", 1)[0]
    if HEX.match(exp) and HEX.match(actual or ""):
        return norm_color(exp) == norm_color(actual)
    return norm_dimen(exp) == norm_dimen(actual)


_lib_cache: dict[str, dict[str, str] | None] = {}


def lib_table(lib: str) -> dict[str, str] | None:
    if lib in _lib_cache:
        return _lib_cache[lib]
    aar = LIB_AARS.get(lib)
    table = None
    if aar:
        pattern = os.path.join(GRADLE_HOME, "caches", "*", "transforms", "*", "transformed", aar, "res", "values", "values.xml")
        hits = sorted(glob.glob(pattern))
        if hits:
            table = load_values([os.path.dirname(hits[-1])])
    _lib_cache[lib] = table
    return table


def check_lib(spec: str, expected) -> str:
    lib, _, name = spec.partition(":")
    if "(" in name:
        return "unverified"
    table = lib_table(lib)
    if table is None:
        return "unverified"
    for kind in ("color", "dimen"):
        if f"{kind}/{name}" in table:
            return "ok" if same(expected, resolve(f"@{kind}/{name}", table)) else "mismatch"
    return "unverified"


def check_file(check: dict) -> bool:
    path = os.path.join(REPO, check["file"])
    if not os.path.isfile(path):
        return False
    with open(path, encoding="utf-8") as f:
        text = f.read()
    if "has" in check:
        return check["has"] in text
    pattern = re.escape(check["attr"]) + r'\s*=\s*"' + re.escape(check["is"]) + '"'
    return re.search(pattern, text) is not None


def modes(entry: dict) -> dict:
    if "value" in entry:
        return {"light": entry["value"], "dark": entry["value"]}
    return {"light": entry.get("light"), "dark": entry.get("dark")}


def refs_of(v) -> list[str]:
    out: list[str] = []
    if isinstance(v, str):
        out += re.findall(r"\{([a-zA-Z0-9_.]+)\}", v)
        out += ["$" + p for p in re.findall(r"\$([a-zA-Z0-9_]+)", v)]
    elif isinstance(v, dict):
        for x in v.values():
            out += refs_of(x)
    return out


def verify_classic(style: dict, report: list[str]) -> tuple[int, int, int]:
    day, night = resource_tables()
    ok = bad = unverified = 0
    sections = [("tokens", style["tokens"]), ("aliases", style.get("aliases", {}))]
    for section, entries in sections:
        for key, entry in entries.items():
            vals = modes(entry)
            results = []
            if "res" in entry:
                for mode, table in (("light", day), ("dark", night)):
                    actual = resolve(entry["res"], table)
                    results.append(("res " + mode, same(vals[mode], actual), actual))
            if "lib" in entry:
                lib = entry["lib"]
                for mode in ("light", "dark"):
                    spec = lib.get(mode) or lib.get("value")
                    if spec:
                        r = check_lib(spec, vals[mode])
                        if r == "unverified":
                            results.append(("lib " + mode, None, spec))
                        else:
                            results.append(("lib " + mode, r == "ok", spec))
            for check in entry.get("checks", []):
                results.append(("file", check_file(check), check["file"]))
            if not results:
                unverified += 1
                continue
            failed = [r for r in results if r[1] is False]
            if failed:
                bad += 1
                for what, _, actual in failed:
                    report.append(f"  MISMATCH {section}.{key} [{what}] expected={vals} actual={actual}")
            elif any(r[1] is None for r in results):
                unverified += 1
            else:
                ok += 1
    return ok, bad, unverified


def main() -> int:
    roles_doc = json.load(open(os.path.join(HERE, "roles.json"), encoding="utf-8"))
    roles = [r for g in roles_doc["groups"].values() for r in g["roles"]]
    failures = 0
    report: list[str] = []
    for name in STYLES:
        path = os.path.join(HERE, name + ".json")
        if not os.path.isfile(path):
            print(f"{name}: missing file")
            failures += 1
            continue
        style = json.load(open(path, encoding="utf-8"))
        tokens = style["tokens"]
        missing = [r for r in roles if r not in tokens]
        extra = [k for k in tokens if k not in roles]
        palette = set(style.get("palette", {}))
        bad_refs = []
        for key, entry in tokens.items():
            for mode, v in modes(entry).items():
                if v is None and "note" not in entry:
                    bad_refs.append(f"{key}.{mode}=null without note")
                for ref in refs_of(v):
                    if ref.startswith("$"):
                        if ref[1:] not in palette:
                            bad_refs.append(f"{key}: unknown palette {ref}")
                    elif ref not in tokens:
                        bad_refs.append(f"{key}: unknown token {{{ref}}}")
        line = f"{name}: {len(tokens) - len(extra)}/{len(roles)} roles"
        if missing:
            line += f", missing {missing}"
        if extra:
            line += f", unknown {extra}"
        if bad_refs:
            line += f", bad refs {bad_refs}"
        print(line)
        failures += bool(missing or extra or bad_refs)
        if name == "classic":
            ok, bad, unverified = verify_classic(style, report)
            total = len(tokens) + len(style.get("aliases", {}))
            print(f"classic values: {ok} ok, {bad} mismatch, {unverified} unverified (of {total})")
            failures += bad
    for r in report:
        print(r)
    print("RESULT:", "PASS" if failures == 0 else f"FAIL ({failures})")
    return 0 if failures == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
