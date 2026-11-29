// Development administration only. Never include Admin SDK credentials in the Android app.
import { readFileSync } from 'node:fs';
import { initializeApp, applicationDefault } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { getFirestore, FieldValue } from 'firebase-admin/firestore';
const [projectFile, memberFile] = process.argv.slice(2);
if (!projectFile || !memberFile) throw new Error('Usage: node provision.mjs project.json members.json');
const project = JSON.parse(readFileSync(projectFile,'utf8'));
const members = JSON.parse(readFileSync(memberFile,'utf8'));
if (!/^[A-Za-z0-9_-]{1,100}$/.test(project.projectId) || !project.projectName || !Number.isFinite(project.latitude) || !Number.isFinite(project.longitude)) throw new Error('Invalid project data');
if (Math.abs(project.latitude)>90 || Math.abs(project.longitude)>180) throw new Error('Invalid coordinates');
const roles=['SITE_ENGINEER','HEAD_OFFICE_MANAGER','SITE_SUPERVISOR'];
if (!Array.isArray(members) || !members.length || members.length>100) throw new Error('Supply 1–100 members');
for(const m of members) if(!m.uid || !m.fullName || !roles.includes(m.role)) throw new Error('Every member needs uid, fullName and a supported role');
initializeApp({credential:applicationDefault()});
const auth=getAuth(); const db=getFirestore();
// Verify real Auth accounts before writing membership. Claims are global; keep the same role across projects.
for(const m of members) { const user=await auth.getUser(m.uid); await auth.setCustomUserClaims(m.uid,{...user.customClaims,role:m.role}); await db.collection('staffDirectory').doc(m.uid).set({uid:m.uid,fullName:m.fullName,email:user.email||'',emailKey:(user.email||'').toLowerCase(),role:m.role,active:true}); }
const ref=db.collection('projects').doc(project.projectId);
const batch=db.batch();
const old=await ref.collection('members').get();
for(const doc of old.docs) if(!members.some(m=>m.uid===doc.id)) batch.update(doc.ref,{active:false});
batch.set(ref,{projectName:project.projectName,projectDescription:project.projectDescription||'',siteAddress:project.siteAddress||'',latitude:project.latitude,longitude:project.longitude,buildings:project.buildings||'',status:project.status||'ACTIVE',memberUids:members.map(m=>m.uid),updatedAt:FieldValue.serverTimestamp()});
for(const m of members) batch.set(ref.collection('members').doc(m.uid),{fullName:m.fullName,role:m.role,active:true});
await batch.commit();
console.log('Project membership saved. Affected users must sign out/in to refresh claims.');

