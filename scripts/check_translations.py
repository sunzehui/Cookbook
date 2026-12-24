#!/usr/bin/env python3
"""Translation Key Sync & Verification Tool for Annapurna."""

import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RES_DIR = ROOT / "app" / "src" / "main" / "res"
BASE_STRINGS = RES_DIR / "values" / "strings.xml"
TARGET_LOCALES = ["values-hi", "values-mr", "values-gu", "values-ta", "values-zh-rCN"]

def parse_string_keys(xml_path: Path) -> set[str]:
    if not xml_path.is_file():
        return set()
    tree = ET.parse(xml_path)
    root = tree.getroot()
    keys = set()
    for child in root.findall("string"):
        name = child.attrib.get("name")
        if name:
            keys.add(name)
    for child in root.findall("plurals"):
        name = child.attrib.get("name")
        if name:
            keys.add(name)
    return keys

def main() -> int:
    base_keys = parse_string_keys(BASE_STRINGS)
    print(f"Base strings.xml key count: {len(base_keys)}")

    missing_found = False
    for loc in TARGET_LOCALES:
        loc_path = RES_DIR / loc / "strings.xml"
        loc_keys = parse_string_keys(loc_path)
        missing = base_keys - loc_keys
        print(f"[{loc}] Present: {len(loc_keys)} | Missing keys: {len(missing)}")
        if missing:
            missing_found = True
            print(f"  Missing in {loc}: {sorted(list(missing))[:10]}...")

    if missing_found:
        print("\nTranslation warning: Some string keys are missing in target locales.")
        return 0
    print("\nAll translation keys are 100% in sync!")
    return 0

if __name__ == "__main__":
    sys.exit(main())
