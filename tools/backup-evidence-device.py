"""Back up application databases/photos only; never copies Firebase auth preferences."""
import datetime, hashlib, io, json, pathlib, sqlite3, subprocess, tarfile

adb = r'C:/Users/shahe/AppData/Local/Android/Sdk/platform-tools/adb.exe'
root = pathlib.Path('build/device-evidence-backups') / datetime.datetime.now().strftime('%Y%m%dT%H%M%S')
root.mkdir(parents=True, exist_ok=True)
subprocess.run([adb, 'shell', 'am', 'force-stop', 'com.shaheem.buildtrack'], check=True)
raw = subprocess.check_output([adb, 'exec-out', 'run-as', 'com.shaheem.buildtrack', 'tar', '-cf', '-', 'databases', 'files/photos'])
(root/'room-and-photos.tar').write_bytes(raw)
with tarfile.open(fileobj=io.BytesIO(raw)) as archive:
    # Only known relative data paths, with no links or traversal.
    for member in archive.getmembers():
        p = pathlib.PurePosixPath(member.name)
        if member.isfile() and '..' not in p.parts and not p.is_absolute():
            target = root.joinpath(*p.parts)
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(archive.extractfile(member).read())
rows = []
for db in (root/'databases').glob('buildtrack-*.db'):
    connection = sqlite3.connect(db)
    connection.row_factory = sqlite3.Row
    try:
        for row in connection.execute("SELECT * FROM defects WHERE lower(title) LIKE '%crack%'"):
            data = dict(row)
            photo = root / data['imageLocalPath'].split('/files/', 1)[-1]
            photo = root/'files'/data['imageLocalPath'].split('/files/', 1)[-1]
            data['photoBytes'] = photo.stat().st_size if photo.exists() else None
            data['photoHash'] = hashlib.sha256(photo.read_bytes()).hexdigest() if photo.exists() else None
            rows.append(data)
    except sqlite3.OperationalError:
        pass
    finally:
        connection.close()
(root/'crack-manifest.json').write_text(json.dumps(rows, indent=2))
pathlib.Path('build/device-evidence-backups/latest-offline.txt').write_text(str(root.resolve()))
print(json.dumps({'backup': str(root), 'reports': [{k:r[k] for k in ['title','projectName','isDeleted','syncStatus','metadataSyncStatus','evidenceStatus','syncError','photoBytes']} for r in rows]}))
