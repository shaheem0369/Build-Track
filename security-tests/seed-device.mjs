// Only seeds a local emulator; refuses non-demo project IDs.
import { initializeApp } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { getFirestore } from 'firebase-admin/firestore';
process.env.FIREBASE_AUTH_EMULATOR_HOST='127.0.0.1:9099';
process.env.FIRESTORE_EMULATOR_HOST='127.0.0.1:8080';
initializeApp({projectId:'demo-buildtrack'});
const auth=getAuth(), db=getFirestore();
const roles={engineer:'SITE_ENGINEER',repairer:'SITE_ENGINEER',manager:'HEAD_OFFICE_MANAGER',supervisor:'SITE_SUPERVISOR'};
for(const [uid,role] of Object.entries(roles)) {
 try { await auth.createUser({uid,email:`${uid}@example.test`,password:'EmulatorOnly123!',displayName:uid}); } catch(e) { if(e.code!=='auth/uid-already-exists' && e.code!=='auth/email-already-exists') throw e; }
 await auth.setCustomUserClaims(uid,{role});
 await db.doc(`projects/device-site/members/${uid}`).set({fullName:uid,role,active:true});
}
await db.doc('projects/device-site').set({projectName:'Emulator Test Site',projectDescription:'Isolated instrumented tests',siteAddress:'Test fixture',latitude:6.9,longitude:79.8,buildings:'Test block',status:'ACTIVE',memberUids:Object.keys(roles)});
console.log('Local emulator accounts and project seeded.');
