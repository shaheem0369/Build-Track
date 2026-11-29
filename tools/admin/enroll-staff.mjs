// Trusted one-time enrollment of an existing Firebase Authentication user.
import { initializeApp, applicationDefault } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { getFirestore, FieldValue } from 'firebase-admin/firestore';
const [uid,role]=process.argv.slice(2);
if(!uid || !['SITE_ENGINEER','SITE_SUPERVISOR','HEAD_OFFICE_MANAGER'].includes(role)) throw new Error('Usage: node enroll-staff.mjs REAL_AUTH_UID SITE_ENGINEER|SITE_SUPERVISOR|HEAD_OFFICE_MANAGER');
initializeApp({credential:applicationDefault()});
const user=await getAuth().getUser(uid);
if(!user.email || !user.displayName) throw new Error('Registered staff must have an email and display name. Complete their profile first.');
await getAuth().setCustomUserClaims(uid,{...user.customClaims,role});
await getFirestore().collection('staffDirectory').doc(uid).set({uid,fullName:user.displayName,email:user.email,emailKey:user.email.trim().toLowerCase(),role,active:true,updatedAt:FieldValue.serverTimestamp()});
console.log('Existing account enrolled in trusted directory. Sign out/in to refresh claims. Review existing project memberships if changing roles.');
