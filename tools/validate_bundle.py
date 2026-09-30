"""Validate deliverable structure; does not compile or test Android code."""
from pathlib import Path
import json
import xml.etree.ElementTree as ET
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]

def main() -> None:
    checks: list[str] = []
    for path in ROOT.rglob('*.json'):
        json.loads(path.read_text(encoding='utf-8'))
    checks.append('All JSON files parse')
    for path in ROOT.rglob('*.xml'):
        ET.parse(path)
    checks.append('All XML files parse')
    sources = json.loads((ROOT / 'data/sources.json').read_text())['sources']
    assert len(sources) == 20
    assert len({item['id'] for item in sources}) == 20
    assert all(item['enabled'] is False for item in sources)
    assert all(item['searchContractVerified'] is False for item in sources)
    checks.append('20 distinct research sources; all disabled, search contracts unverified')
    assert (ROOT/'data/sources.json').read_bytes() == (ROOT/'android/app/src/main/assets/sources.json').read_bytes()
    checks.append('Source registry copies agree')
    pages = json.loads((ROOT / 'ui/screen_manifest.json').read_text())
    assert len(pages) == 27
    for page in pages:
        with Image.open(ROOT / 'ui/screens' / page['file']) as image:
            assert image.size == (1170, 2532), page['file']
            image.verify()
    checks.append('27 readable PNG screens, all 1170 x 2532')
    assert not any(p.suffix.lower() in {'.ttf', '.otf', '.woff', '.woff2'} for p in ROOT.rglob('*') if p.is_file())
    checks.append('No font binaries distributed')
    assert not list(ROOT.rglob('*.apk'))
    checks.append('No APK claimed or packaged')
    for file in ['FINAL_PLAN.md', 'START_HERE_FA.md', 'AI_IMPLEMENTATION_PROMPT.md',
                 'docs/IMPLEMENTATION_STATUS.md','android/BUILD.md','validation/core_tests.txt']:
        assert (ROOT/file).stat().st_size > 0, file
    assert '49 assertions passed' in (ROOT/'validation/core_tests.txt').read_text()
    checks.append('Key documents and real 49-assertion core test log present')
    ui = json.loads((ROOT/'validation/ui_browser_checks.json').read_text())
    assert len(ui) == 28
    assert all(not row.get('horizontalOverflow', False) for row in ui)
    assert all(row.get('imagesLoaded', True) for row in ui)
    assert ui[-1]['passed'] is True
    checks.append('Stored Chromium checks: 27 layouts and ordinary JS button fixture passed')
    for value in checks:
        print('PASS:', value)
    print('Scope: package integrity only. Android build/device/store tests remain unperformed.')

if __name__ == '__main__':
    main()
