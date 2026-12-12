"""Build the APKs in a scratch copy. Prove a rebuild holds only current source, and that each target gets its
minimum Android version and runs there."""
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import unittest
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parent.parent
PROBE = "dev/luma/tv/StaleProbe"
DESCRIPTOR = ("L" + PROBE + ";").encode()
SDK = Path(os.environ.get("ANDROID_SDK_ROOT", "/opt/homebrew/share/android-commandlinetools"))
BT = SDK / "build-tools/36.0.0"


def scratch_copy(work):
    shutil.copy2(ROOT / "build.sh", work)
    shutil.copy2(ROOT / "AndroidManifest.xml", work)
    shutil.copytree(ROOT / "res", work / "res")
    shutil.copytree(ROOT / "src", work / "src")


def newer_api_calls(apk, max_api):
    """Framework classes, methods, and fields above max_api that the dex reaches outside a Build.VERSION.SDK_INT
    guard branch. Inherited members resolve through api-versions.xml and the app's own superclasses."""
    api = {}
    for cls in ET.parse(SDK / "platforms/android-34/data/api-versions.xml").getroot().iter("class"):
        added = int(cls.get("since", "1"))
        api[cls.get("name")] = (added, {m.get("name"): int(m.get("since", added)) for m in cls if m.tag in ("method", "field")},
                                [e.get("name") for e in cls if e.tag in ("extends", "implements")])
    dump = subprocess.run([BT / "dexdump", "-d", apk], capture_output=True, text=True, check=True).stdout
    supers, refs, owner, method = {}, [], None, None
    sdk_regs, consts, guards = set(), {}, []
    for line in dump.splitlines():
        if m := re.match(r"\s*Class descriptor\s*: 'L(.+);'", line):
            owner = m.group(1)
            supers[owner] = []
        elif m := re.match(r"\s*(?:Superclass|#\d+)\s*: 'L(.+);'", line):
            supers[owner].append(m.group(1))
        elif m := re.match(r"\s*name\s*: '(.+)'", line):
            method = owner + "." + m.group(1)
            sdk_regs, consts, guards = set(), {}, []
        pc_match = re.search(r"\|([0-9a-f]+):\s+(.+)", line)
        pc = int(pc_match.group(1), 16) if pc_match else None
        if pc is not None:
            guards = [(end, floor) for end, floor in guards if pc < end]
            ins = pc_match.group(2)
            if m := re.match(r"sget\s+(v\d+),\s+Landroid/os/Build\$VERSION;\.SDK_INT:I", ins):
                sdk_regs.add(m.group(1))
                consts.pop(m.group(1), None)
            elif m := re.match(r"const(?:/\d+)?\s+(v\d+),\s+#int\s+(\d+)", ins):
                consts[m.group(1)] = int(m.group(2))
                sdk_regs.discard(m.group(1))
            elif m := re.match(r"if-(lt|le)\s+(v\d+),\s+(v\d+),\s+([0-9a-f]+)", ins):
                op, lhs, rhs, target = m.group(1), m.group(2), m.group(3), int(m.group(4), 16)
                if lhs in sdk_regs and rhs in consts and target > pc:
                    guards.append((target, consts[rhs] + (1 if op == "le" else 0)))
            elif m := re.match(r"(?:move|const|iget|sget|aget|new-|array-length|add-|sub-|mul-|div-|rem-|and-|or-|xor-|shl-|shr-|ushr-|neg-|not-|int-to-)\S*\s+(v\d+)", ins):
                sdk_regs.discard(m.group(1))
                consts.pop(m.group(1), None)
        floor = max((g for _, g in guards), default=0)
        refs += [(method, floor, r[1], r[2] + (r[3] if r[3].startswith("(") else "")) for r in re.finditer(r"L([\w/$]+);\.([\w<>$]+):(\S+)", line)]
        refs += [(method, floor, r[1], None) for r in re.finditer(r"(?:new-instance|const-class|check-cast|instance-of)\s.*?, L([\w/$]+);", line)]

    def since(cls, member, seen):
        if cls in seen:
            return 0
        seen.add(cls)
        if cls in api and member in api[cls][1]:
            return api[cls][1][member]
        parents = api[cls][2] if cls in api else supers.get(cls, [])
        return next((level for parent in parents if (level := since(parent, member, seen))), 0)

    found = set()
    for method, floor, cls, member in refs:
        level = max(api[cls][0] if cls in api else 0, since(cls, member, set()) if member else 0)
        if level > max_api and floor < level:
            found.add(f"{method} uses {cls}.{member or ''} (API {level})")
    return sorted(found)


class RebuildTest(unittest.TestCase):
    def test_rebuild_drops_removed_class(self):
        with tempfile.TemporaryDirectory() as tmp:
            work = Path(tmp)
            scratch_copy(work)
            probe = work / "src" / (PROBE + ".java")
            probe.write_text("package dev.luma.tv;\nfinal class StaleProbe {}\n")

            def build():
                subprocess.run(["bash", "build.sh"], cwd=work, check=True,
                               env={**os.environ, "LUMA_KEYSTORE": ".signing/local.keystore"})
                with zipfile.ZipFile(work / "dist/luma-tv.apk") as apk:
                    return [apk.read(name) for name in apk.namelist()
                            if re.fullmatch(r"classes(?:[0-9]+)?\.dex", name)]

            self.assertTrue(any(DESCRIPTOR in dex for dex in build()), "first APK lacks the probe class")
            key = (work / ".signing/local.keystore").read_bytes()

            probe.unlink()
            dex_files = build()
            self.assertTrue(any(b"Ldev/luma/tv/MainActivity;" in dex for dex in dex_files),
                            "rebuilt APK lacks the launcher activity")
            self.assertFalse(any(DESCRIPTOR in dex for dex in dex_files),
                             "rebuilt APK still holds the removed class")
            self.assertFalse((work / "build/classes" / (PROBE + ".class")).exists())
            self.assertNotIn(PROBE, (work / "build/classes.txt").read_text())
            self.assertEqual(key, (work / ".signing/local.keystore").read_bytes())


class TargetTest(unittest.TestCase):
    def test_each_target_sets_its_minimum_android(self):
        with tempfile.TemporaryDirectory() as tmp:
            work = Path(tmp)
            scratch_copy(work)
            for target, apk, min_sdk in (("default", "dist/luma-tv.apk", "26"), ("fireos6", "dist/luma-tv-fireos6.apk", "25")):
                with self.subTest(target=target):
                    subprocess.run(["bash", "build.sh"], cwd=work, check=True,
                                   env={**os.environ, "LUMA_TARGET": target, "LUMA_KEYSTORE": ".signing/local.keystore"})
                    badging = subprocess.run([BT / "aapt2", "dump", "badging", work / apk], capture_output=True, text=True, check=True).stdout
                    self.assertIn(f"minSdkVersion:'{min_sdk}'", badging)
                    subprocess.run([BT / "apksigner", "verify", work / apk], check=True)
            self.assertEqual([], newer_api_calls(work / "dist/luma-tv-fireos6.apk", 25),
                             "the Fire OS 6 APK calls Android 8 APIs outside a Build.VERSION.SDK_INT check")


if __name__ == "__main__":
    unittest.main()
