"""Opt-in physical-device roundtrip; always restores the original airplane-mode state."""
import pathlib, subprocess, time
adb = r'C:/Users/shahe/AppData/Local/Android/Sdk/platform-tools/adb.exe'
def run(*args, timeout=240):
    return subprocess.run([adb, '-s', 'R5CN20W1GZJ', *args], capture_output=True, text=True, timeout=timeout)
def instrument(phase):
    result = run('shell', 'am', 'instrument', '-w', '-e', 'class', 'com.shaheem.buildtrack.OfflineDeviceTest',
        '-e', 'allowLiveEvidence', 'true', '-e', 'phase', phase,
        'com.shaheem.buildtrack.test/androidx.test.runner.AndroidJUnitRunner')
    pathlib.Path(f'offline-device-{phase}.log').write_text(result.stdout + result.stderr)
    print(f'{phase}: ' + ('PASS' if 'OK (1 test)' in result.stdout else result.stdout[-2200:]), flush=True)
    if 'OK (1 test)' not in result.stdout: raise RuntimeError(f'{phase} failed; see its log')
original = run('shell', 'settings', 'get', 'global', 'airplane_mode_on').stdout.strip()
assert original == '0', 'Start online; script will not override an existing airplane-mode preference'
try:
    run('shell', 'cmd', 'connectivity', 'airplane-mode', 'enable').check_returncode()
    time.sleep(4)
    instrument('create')
    run('shell', 'am', 'force-stop', 'com.shaheem.buildtrack').check_returncode()
    instrument('verifyOffline')
finally:
    run('shell', 'cmd', 'connectivity', 'airplane-mode', 'disable').check_returncode()
    print('Original airplane-mode setting restored', flush=True)
instrument('online')
run('shell', 'am', 'start', '-n', 'com.shaheem.buildtrack/.MainActivity')
