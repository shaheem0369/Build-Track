"""Read only the test fixture journal; never reads authentication preferences."""
import pathlib, subprocess, xml.etree.ElementTree as ET
adb = r'C:/Users/shahe/AppData/Local/Android/Sdk/platform-tools/adb.exe'
raw = subprocess.check_output([adb, 'exec-out', 'run-as', 'com.shaheem.buildtrack', 'cat', 'shared_prefs/offline-evidence-fixture.xml'])
values = {item.attrib['name']: item.text for item in ET.fromstring(raw)}
fixture = values['id-FZU4Ya6ffeXdbZh8qWEA6pZYSHc2']
pathlib.Path('build/offline-evidence-fixture-id.txt').write_text(fixture)
result = subprocess.run([adb, 'shell', 'am', 'instrument', '-w', '-e', 'class',
    'com.shaheem.buildtrack.LiveEvidenceTest#authorizedManagerOrSupervisorCanViewEvidence',
    '-e', 'allowLiveEvidence', 'true', '-e', 'defectId', fixture, '-e', 'expectedHash', values[f'hash-{fixture}'],
    'com.shaheem.buildtrack.test/androidx.test.runner.AndroidJUnitRunner'], capture_output=True, text=True, timeout=120)
pathlib.Path('offline-manager-view.log').write_text(result.stdout + result.stderr)
print(result.stdout[-2000:])
