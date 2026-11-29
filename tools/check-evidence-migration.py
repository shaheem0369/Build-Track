"""Exercise actual 3->4 SQL against exported schemas without touching Android data."""
import json
import re
import sqlite3
from pathlib import Path

root = Path(__file__).resolve().parents[1]
schemas = root / 'app/schemas/com.shaheem.buildtrack.data.local.BuildTrackDatabase'

def create(version):
    db = sqlite3.connect(':memory:')
    for entity in json.loads((schemas / f'{version}.json').read_text(encoding='utf-8'))['database']['entities']:
        db.execute(entity['createSql'].replace('${TABLE_NAME}', entity['tableName']))
    return db

db = create(3)
for identifier, status in [('wall-crack', 'PENDING_SYNC'), ('synced-legacy', 'SYNCED')]:
    values = {row[1]: ('' if row[2] == 'TEXT' else 0) for row in db.execute('pragma table_info(defects)')}
    values.update(localId=identifier, ownerUserId='owner', projectId='site', title='Wall Crack',
                  imageLocalPath='/private/photos/owner/wall-crack.jpg', syncStatus=status, revision=7)
    db.execute(f"insert into defects ({','.join(values)}) values ({','.join('?' for _ in values)})", list(values.values()))
db.execute("insert into defect_photos values ('wall-before','wall-crack','/private/photos/owner/wall-crack.jpg','','BEFORE',123)")
before = db.execute('select localId,title,imageLocalPath,revision from defects order by localId').fetchall()
photos = db.execute('select * from defect_photos').fetchall()
source = (root / 'app/src/main/java/com/shaheem/buildtrack/data/local/Database.kt').read_text(encoding='utf-8')
block = source.split('val MIGRATION_3_4 =', 1)[1].split('val MIGRATION_2_3 =', 1)[0]
sql = re.findall(r'db\.execSQL\("([^"\n]+)"\)', block)
assert len(sql) == 3
for statement in sql:
    db.execute(statement)
assert db.execute('select localId,title,imageLocalPath,revision from defects order by localId').fetchall() == before
assert db.execute('select * from defect_photos').fetchall() == photos
assert db.execute("select metadataSyncStatus,evidenceStatus from defects where localId='wall-crack'").fetchone() == ('PENDING_SYNC', 'PENDING')
assert db.execute("select metadataSyncStatus,evidenceStatus from defects where localId='synced-legacy'").fetchone() == ('SYNCED', 'LEGACY')
expected = create(4)
for (table,) in db.execute("select name from sqlite_master where type='table'"):
    assert db.execute(f'pragma table_info({table})').fetchall() == expected.execute(f'pragma table_info({table})').fetchall(), table
print('PASS: actual Room 3->4 SQL matches exported v4 columns, retaining Wall Crack draft, revision, photo record/path and legacy status.')
print('Desktop SQLite verification only; Android Room instrumentation still requires a device.')
