import { readFileSync } from 'node:fs';
import { before, after, beforeEach, test } from 'node:test';
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { doc, setDoc, updateDoc, getDoc, getDocs, collection, query, where, serverTimestamp, writeBatch, deleteDoc, arrayUnion, limit, runTransaction } from 'firebase/firestore';
import { ref, uploadBytes, getBytes } from 'firebase/storage';
let env;
const id = '12345678-1234-1234-1234-123456789abc';
const roles = { engineer: 'SITE_ENGINEER', repairer: 'SITE_ENGINEER', manager: 'HEAD_OFFICE_MANAGER', supervisor: 'SITE_SUPERVISOR', outsider: 'HEAD_OFFICE_MANAGER' };
const context = (uid, role = roles[uid]) => env.authenticatedContext(uid, { role, email: `${uid}@example.com` });
const db = (uid, role) => context(uid, role).firestore();
const path = (type, uid = 'engineer') => `projects/site-a/defects/${id}/${uid}/${type}_op1.jpg`;
const defect = () => ({ defectId:id, ownerUserId:'engineer', ownerName:'Engineer', projectId:'site-a', projectName:'Real Test Site', title:'Crack in concrete column', description:'Visible crack near the beam joint requiring inspection.', category:'CONCRETE_CRACK', priority:'HIGH', building:'A',floor:'2',room:'204',latitude:6.9,longitude:79.8,imagePath:path('before'),repairImagePath:'',status:'PENDING',assignedTo:'',assignedToName:'',deadline:0,managerNote:'',createdAt:serverTimestamp(),updatedAt:serverTimestamp(),isDeleted:false,lastMutation:'create1' });
async function create(uid='engineer', changes={}) { const d=db(uid); const batch=writeBatch(d); batch.set(doc(d,'defects',id),{...defect(),...changes}); batch.set(doc(d,'defects',id,'history','create1'),{ previousStatus:'',newStatus:'PENDING',updatedBy:uid,updatedByName:uid,updatedAt:serverTimestamp(),comment:'Defect submitted.' }); return batch.commit(); }
async function move(uid, from, to, extra={}, role) {
 const d=db(uid,role); const batch=writeBatch(d); const event=`${to}-${Math.random().toString(36).slice(2)}`;
 const metadata = to==='ASSIGNED' ? {assignedAt:serverTimestamp(),repairImagePath:'',repairDescription:'',repairSubmittedBy:'',repairSubmittedAt:0} :
  to==='READY_FOR_INSPECTION' ? {repairDescription:'Repair completed with evidence.',repairSubmittedBy:uid,repairSubmittedAt:serverTimestamp(),repairEvidencePaths:arrayUnion(extra.repairImagePath)} :
  from==='READY_FOR_INSPECTION' && ['RESOLVED','IN_PROGRESS'].includes(to) ? {lastInspectionNote:'Independent on-site inspection recorded.',verifiedBy:to==='RESOLVED'?uid:'',verifiedAt:to==='RESOLVED'?serverTimestamp():0} : {};
 batch.update(doc(d,'defects',id),{status:to,...metadata,...extra,updatedAt:serverTimestamp(),lastMutation:event});
 batch.set(doc(d,'defects',id,'history',event),{previousStatus:from,newStatus:to,updatedBy:uid,updatedByName:uid,updatedAt:serverTimestamp(),comment:'Documented inspection or repair action.'});return batch.commit();
}
const assign = () => move('manager','PENDING','ASSIGNED',{assignedTo:'repairer',assignedToName:'repairer',deadline:Date.now()+86400000,managerNote:'Repair and submit evidence.'});
before(async()=>{ env=await initializeTestEnvironment({projectId:'demo-buildtrack',firestore:{host:'127.0.0.1',port:8080,rules:readFileSync('../firestore.rules','utf8')},storage:{host:'127.0.0.1',port:9199,rules:readFileSync('../storage.rules','utf8')}}); });
beforeEach(async()=>{ await env.clearFirestore(); await env.withSecurityRulesDisabled(async c=>{ const d=c.firestore(); await setDoc(doc(d,'projects','site-a'),{projectName:'Real Test Site',status:'ACTIVE',memberUids:['engineer','repairer','manager','supervisor']}); for(const uid of ['engineer','repairer','manager','supervisor']) await setDoc(doc(d,'projects','site-a','members',uid),{fullName:uid,active:true,role:roles[uid]}); }); });
after(async()=>env?.cleanup());
test('member creates actual defect with atomic history', async()=>{ await assertSucceeds(create()); await assertSucceeds(getDoc(doc(db('repairer'),'defects',id))); });
test('anonymous and outsider cannot create or read project', async()=>{ await assertFails(create('outsider')); await assertFails(getDoc(doc(env.unauthenticatedContext().firestore(),'projects','site-a'))); await assertFails(getDoc(doc(db('outsider'),'projects','site-a'))); });
test('membership-scoped queries succeed; unrestricted list fails',async()=>{await create(); await assertSucceeds(getDocs(query(collection(db('engineer'),'defects'),where('projectId','==','site-a'),where('isDeleted','==',false)))); await assertFails(getDocs(collection(db('engineer'),'defects')));});
test('owner edits pending content; other member cannot',async()=>{await create(); await assertSucceeds(updateDoc(doc(db('engineer'),'defects',id),{title:'Updated concrete defect',updatedAt:serverTimestamp(),lastMutation:'edit1'}));await assertFails(updateDoc(doc(db('repairer'),'defects',id),{title:'Unauthorized modification',updatedAt:serverTimestamp()}));});
test('cannot forge role, project membership or owner',async()=>{await assertFails(setDoc(doc(db('engineer'),'users','engineer'),{uid:'engineer',fullName:'Engineer',email:'engineer@example.com',role:'HEAD_OFFICE_MANAGER'}));await assertFails(updateDoc(doc(db('engineer'),'projects','site-a'),{memberUids:['engineer','outsider']}));await assertFails(create('engineer',{ownerUserId:'manager'}));});
test('engineer cannot assign; matching manager claim and membership required',async()=>{await create();await assertFails(move('engineer','PENDING','ASSIGNED',{assignedTo:'repairer',assignedToName:'repairer',deadline:Date.now()+86400000,managerNote:'Repair instructions'},'HEAD_OFFICE_MANAGER'));await assertSucceeds(assign());});
test('manager can reassign an assigned defect with atomic history; engineer cannot',async()=>{
  await create(); await assign();
  const newDeadline=Date.now()+172800000;
  await assertSucceeds(move('manager','ASSIGNED','ASSIGNED',{
    assignedTo:'supervisor',assignedToName:'supervisor',deadline:newDeadline,managerNote:'Reassigned after site review.'
  }));
  await assertFails(move('engineer','ASSIGNED','ASSIGNED',{
    assignedTo:'engineer',assignedToName:'engineer',deadline:Date.now()+86400000,managerNote:'Unauthorized reassign.'
  }));
});

test('a forged standalone history entry is rejected',async()=>{
  await create(); const d=db('engineer');
  await assertFails(setDoc(doc(d,'defects',id,'history','forged1'),{
    previousStatus:'PENDING',newStatus:'RESOLVED',updatedBy:'engineer',
    updatedByName:'engineer',updatedAt:serverTimestamp(),comment:'Forged resolution event.'
  }));
});

test('invented employee and past deadline rejected',async()=>{await create();await assertFails(move('manager','PENDING','ASSIGNED',{assignedTo:'invented',assignedToName:'Nobody',deadline:Date.now()+86400000,managerNote:'Repair instructions'}));await assertFails(move('manager','PENDING','ASSIGNED',{assignedTo:'repairer',assignedToName:'repairer',deadline:1,managerNote:'Repair instructions'}));});
test('full assignment repair inspection verification workflow',async()=>{await create();await assign();await assertFails(move('engineer','ASSIGNED','IN_PROGRESS'));await assertSucceeds(move('repairer','ASSIGNED','IN_PROGRESS'));await assertSucceeds(move('repairer','IN_PROGRESS','READY_FOR_INSPECTION',{repairImagePath:path('after','repairer')}));await assertFails(move('manager','READY_FOR_INSPECTION','RESOLVED'));await assertSucceeds(move('supervisor','READY_FOR_INSPECTION','RESOLVED'));});
test('supervisor requests rework with history',async()=>{await create();await assign();await move('repairer','ASSIGNED','IN_PROGRESS');await move('repairer','IN_PROGRESS','READY_FOR_INSPECTION',{repairImagePath:path('after','repairer')});await assertSucceeds(move('supervisor','READY_FOR_INSPECTION','IN_PROGRESS'));});
test('cannot skip workflow or alter protected fields',async()=>{await create();await assertFails(move('supervisor','PENDING','RESOLVED'));await assertFails(updateDoc(doc(db('engineer'),'defects',id),{status:'RESOLVED',updatedAt:serverTimestamp()}));await assertFails(updateDoc(doc(db('manager'),'defects',id),{ownerUserId:'manager',updatedAt:serverTimestamp()}));});
test('status changes require atomic immutable history',async()=>{await create();await assertFails(updateDoc(doc(db('manager'),'defects',id),{status:'REJECTED',updatedAt:serverTimestamp(),lastMutation:'missing'}));await assertFails(updateDoc(doc(db('engineer'),'defects',id,'history','create1'),{comment:'Tampered'}));});
test('deleted defect cannot be resurrected; physical deletion denied',async()=>{await create();const r=doc(db('engineer'),'defects',id);await assertSucceeds(updateDoc(r,{isDeleted:true,updatedAt:serverTimestamp(),lastMutation:'delete1'}));await assertFails(updateDoc(r,{isDeleted:false,updatedAt:serverTimestamp()}));await assertFails(deleteDoc(r));await assertFails(getDoc(doc(db('repairer'),'defects',id)));});
test('malformed schema is rejected',async()=>{await assertFails(create('engineer',{latitude:999}));await assertFails(create('engineer',{category:'ROAD'}));await assertFails(create('engineer',{extraSecret:'bad'}));});
test('storage protects evidence by project membership and phase',async()=>{ const bytes=new Uint8Array([255,216,255,217]); const owner=context('engineer').storage(); await assertSucceeds(uploadBytes(ref(owner,path('before')),bytes,{contentType:'image/jpeg'}));await assertFails(uploadBytes(ref(context('outsider').storage(),path('before','outsider')),bytes,{contentType:'image/jpeg'}));await assertFails(uploadBytes(ref(owner,path('before').replace('op1','wrongtype')),bytes,{contentType:'text/plain'}));await create();await assertSucceeds(getBytes(ref(context('repairer').storage(),path('before'))));await assertFails(getBytes(ref(context('outsider').storage(),path('before'))));await assign();await move('repairer','ASSIGNED','IN_PROGRESS');await assertSucceeds(uploadBytes(ref(context('repairer').storage(),path('after','repairer')),bytes,{contentType:'image/jpeg'}));await assertFails(uploadBytes(ref(owner,path('after')),bytes,{contentType:'image/jpeg'}));
// A fabricated supervisor claim alone must not authorize a project Engineer.
await assertFails(uploadBytes(ref(context('engineer','SITE_SUPERVISOR').storage(),path('after','engineer')),bytes,{contentType:'image/jpeg'}));
});

// Additional project-management regressions; the original sixteen test cases above remain.
const projectData = (uid='manager') => ({projectName:'Kandy Construction Project',projectDescription:'Registered construction quality project.',siteAddress:'Kandy, Sri Lanka',buildings:'Block A',latitude:7.29,longitude:80.63,startDate:1700000000000,expectedCompletionDate:1900000000000,status:'ACTIVE',memberUids:[uid],createdBy:uid,createdAt:serverTimestamp(),updatedAt:serverTimestamp(),lastMutation:'33333333-3333-4333-8333-333333333333',membershipTarget:'',membershipAction:'NONE'});
async function createProject(uid='manager', options={}) {const d=db(uid);const batch=writeBatch(d);batch.set(doc(d,'projects','22222222-2222-4222-8222-222222222222'),{...projectData(uid),...options});batch.set(doc(d,'projects','22222222-2222-4222-8222-222222222222','members',uid),{fullName:uid,role:'HEAD_OFFICE_MANAGER',active:true,assignedAt:serverTimestamp(),updatedAt:serverTimestamp()});batch.set(doc(d,'projects','22222222-2222-4222-8222-222222222222','activity','33333333-3333-4333-8333-333333333333'),{type:'CREATE',actorUid:uid,subjectUid:'',note:'New construction project created.',updatedAt:serverTimestamp()});return batch.commit();}
async function staffFixture(uid='repairer',role='SITE_ENGINEER',active=true){await env.withSecurityRulesDisabled(async c=>setDoc(doc(c.firestore(),'staffDirectory',uid),{uid,fullName:uid,email:`${uid}@example.com`,emailKey:`${uid}@example.com`,role,active}));}
async function team(uid='manager',target='repairer',role='SITE_ENGINEER',active=true) {const d=db(uid),b=writeBatch(d),event=`team-${Math.random().toString(36).slice(2)}`;b.update(doc(d,'projects','22222222-2222-4222-8222-222222222222'),{memberUids:active?['manager',target]:['manager'],membershipTarget:target,membershipAction:active?'ADD':'REMOVE',lastMutation:event,updatedAt:serverTimestamp()});b.set(doc(d,'projects','22222222-2222-4222-8222-222222222222','members',target),{fullName:target,role,active,assignedAt:serverTimestamp(),updatedAt:serverTimestamp()});b.set(doc(d,'projects','22222222-2222-4222-8222-222222222222','activity',event),{type:active?'ADD_MEMBER':'REMOVE_MEMBER',actorUid:uid,subjectUid:target,note:'Project team change recorded.',updatedAt:serverTimestamp()});return b.commit();}
test('authorized manager creates project with initial membership and activity',async()=>{await assertSucceeds(createProject());await assertSucceeds(getDoc(doc(db('manager'),'projects','22222222-2222-4222-8222-222222222222')));});
test('engineer cannot create a project even with a forged member role',async()=>{await assertFails(createProject('engineer'));});
test('project creation without initial manager membership or activity is denied',async()=>{await assertFails(setDoc(doc(db('manager'),'projects','22222222-2222-4222-8222-222222222222'),projectData()));});
test('manager assigns registered engineer; directory is trusted and immutable',async()=>{await createProject();await staffFixture();await assertSucceeds(team());await assertSucceeds(getDoc(doc(db('repairer'),'projects','22222222-2222-4222-8222-222222222222')));await assertFails(updateDoc(doc(db('manager'),'staffDirectory','repairer'),{role:'HEAD_OFFICE_MANAGER'}));});
test('manager assigns registered supervisor without granting global claims',async()=>{await createProject();await staffFixture('supervisor','SITE_SUPERVISOR');await assertSucceeds(team('manager','supervisor','SITE_SUPERVISOR'));});
test('staff not enrolled or inactive cannot receive project access',async()=>{await createProject();await assertFails(team());await staffFixture('repairer','SITE_ENGINEER',false);await assertFails(team());});
test('staff role cannot be promoted in project membership',async()=>{await createProject();await staffFixture();await assertFails(team('manager','repairer','SITE_SUPERVISOR'));await assertFails(team('manager','repairer','HEAD_OFFICE_MANAGER'));});
test('unrelated manager and ordinary engineer cannot add project staff',async()=>{await createProject();await staffFixture();await assertFails(team('outsider'));await assertFails(team('engineer'));});
test('membership array and member record must change together',async()=>{await createProject();await staffFixture();await assertFails(updateDoc(doc(db('manager'),'projects','22222222-2222-4222-8222-222222222222'),{memberUids:['manager','repairer'],updatedAt:serverTimestamp(),lastMutation:'fake'}));});
test('manager removes staff atomically and access is revoked',async()=>{await createProject();await staffFixture();await team();await assertSucceeds(team('manager','repairer','SITE_ENGINEER',false));await assertFails(getDoc(doc(db('repairer'),'projects','22222222-2222-4222-8222-222222222222')));});
test('project creator cannot remove manager membership or grant another manager',async()=>{await createProject();await assertFails(team('manager','manager','HEAD_OFFICE_MANAGER',false));});
test('project validation rejects reversed dates and invalid coordinates',async()=>{await assertFails(createProject('manager',{expectedCompletionDate:1}));await assertFails(createProject('manager',{latitude:999}));});
test('independent supervisor is mandatory when assigned supervisor performs repair',async()=>{await create();await move('manager','PENDING','ASSIGNED',{assignedTo:'supervisor',assignedToName:'supervisor',deadline:Date.now()+86400000,managerNote:'Supervisor assigned corrective work.'});await move('supervisor','ASSIGNED','IN_PROGRESS');await move('supervisor','IN_PROGRESS','READY_FOR_INSPECTION',{repairImagePath:path('after','supervisor')});await assertFails(move('supervisor','READY_FOR_INSPECTION','RESOLVED'));await assertFails(move('supervisor','READY_FOR_INSPECTION','IN_PROGRESS'));});
test('unassigned supervisor cannot start or submit another staff member repair',async()=>{await create();await assign();await assertFails(move('supervisor','ASSIGNED','IN_PROGRESS'));await move('repairer','ASSIGNED','IN_PROGRESS');await assertFails(move('supervisor','IN_PROGRESS','READY_FOR_INSPECTION',{repairImagePath:path('after','supervisor')}));});
test('manager adjusts in-progress deadline with immutable audit history',async()=>{await create();await assign();await move('repairer','ASSIGNED','IN_PROGRESS');await assertSucceeds(move('manager','IN_PROGRESS','IN_PROGRESS',{deadline:Date.now()+172800000,managerNote:'Deadline extended after material delay.'}));});
test('repair submission stores actor, description and trusted submission time',async()=>{await create();await assign();await move('repairer','ASSIGNED','IN_PROGRESS');await move('repairer','IN_PROGRESS','READY_FOR_INSPECTION',{repairImagePath:path('after','repairer')});const snap=await getDoc(doc(db('repairer'),'defects',id));if(snap.data().repairSubmittedBy!=='repairer'||!snap.data().repairSubmittedAt?.toMillis())throw new Error('Submission metadata missing');});


async function editProject(uid='manager',fields={status:'ARCHIVED'}) {const d=db(uid),b=writeBatch(d),event=`edit-${Math.random().toString(36).slice(2)}`;b.update(doc(d,'projects','22222222-2222-4222-8222-222222222222'),{...fields,membershipAction:'NONE',membershipTarget:'',updatedAt:serverTimestamp(),lastMutation:event});b.set(doc(d,'projects','22222222-2222-4222-8222-222222222222','activity',event),{type:'UPDATE',actorUid:uid,subjectUid:'',note:'Project settings changed after review.',updatedAt:serverTimestamp()});return b.commit();}
test('manager edits project metadata and archives without deleting records',async()=>{await createProject();await assertSucceeds(editProject('manager',{projectName:'Updated Kandy project',status:'ON_HOLD'}));await assertSucceeds(editProject());await assertSucceeds(getDoc(doc(db('manager'),'projects','22222222-2222-4222-8222-222222222222')));});
test('engineer cannot edit project settings or read the staff directory',async()=>{await createProject();await staffFixture();await team();await assertFails(editProject('repairer',{status:'COMPLETED'}));await assertFails(getDoc(doc(db('repairer'),'staffDirectory','repairer')));});
test('manager uses bounded exact-email staff lookup',async()=>{await staffFixture();await assertSucceeds(getDocs(query(collection(db('manager'),'staffDirectory'),where('emailKey','==','repairer@example.com'),where('active','==',true),limit(10))));await assertFails(getDocs(collection(db('manager'),'staffDirectory')));});
async function evidence(uid,event) {
 const d=db(uid),b=writeBatch(d),imagePath=`projects/site-a/defects/${id}/${uid}/after_${event}.jpg`;
 b.update(doc(d,'defects',id),{status:'READY_FOR_INSPECTION',repairImagePath:imagePath,repairDescription:'Repairs completed and documented.',repairSubmittedBy:uid,repairSubmittedAt:serverTimestamp(),repairEvidencePaths:arrayUnion(imagePath),updatedAt:serverTimestamp(),lastMutation:event});
 b.set(doc(d,'defects',id,'history',event),{previousStatus:'IN_PROGRESS',newStatus:'READY_FOR_INSPECTION',updatedBy:uid,updatedByName:uid,updatedAt:serverTimestamp(),comment:'Completed repair evidence submitted.'});
 b.set(doc(d,'defects',id,'evidence',`after_${event}.jpg`),{uploaderUid:uid,imagePath,description:'Repairs completed and documented.',createdAt:serverTimestamp(),operationId:event});
 return b.commit();
}
test('multiple repair submissions retain protected earlier photos and immutable evidence records',async()=>{
 await create();await assign();await move('repairer','ASSIGNED','IN_PROGRESS');
 const bytes=new Uint8Array([255,216,255,217]),store=context('repairer').storage();
 const first=`projects/site-a/defects/${id}/repairer/after_repair1.jpg`,second=`projects/site-a/defects/${id}/repairer/after_repair2.jpg`;
 await uploadBytes(ref(store,first),bytes,{contentType:'image/jpeg'});await assertSucceeds(evidence('repairer','repair1'));
 await move('supervisor','READY_FOR_INSPECTION','IN_PROGRESS');
 await uploadBytes(ref(store,second),bytes,{contentType:'image/jpeg'});await assertSucceeds(evidence('repairer','repair2'));
 await assertSucceeds(getBytes(ref(context('supervisor').storage(),first)));await assertSucceeds(getBytes(ref(context('supervisor').storage(),second)));
 await assertFails(updateDoc(doc(db('repairer'),'defects',id,'evidence','after_repair1.jpg'),{description:'tampered'}));
});
test('assigned staff records progress without changing status; unassigned staff denied',async()=>{await create();await assign();await move('repairer','ASSIGNED','IN_PROGRESS');await assertSucceeds(move('repairer','IN_PROGRESS','IN_PROGRESS'));await assertFails(move('engineer','IN_PROGRESS','IN_PROGRESS'));});



// Create Project permission regressions: same three writes/one preflight read as Android ProjectRepository.save.
const creationProjectId = '44444444-4444-4444-8444-444444444444';
const creationOperationId = '55555555-5555-4555-8555-555555555555';
async function creationAttempt({uid='manager',claims,projectId=creationProjectId,fields={},memberUid=uid || 'anonymous',memberFields={},includeMember=true,includeActivity=true,activityFields={}}={}) {
 const d = uid === null ? env.unauthenticatedContext().firestore() : (claims ? env.authenticatedContext(uid,claims).firestore() : db(uid));
 const b=writeBatch(d);
 b.set(doc(d,'projects',projectId),{...projectData(uid || 'anonymous'),lastMutation:creationOperationId,...fields});
 if(includeMember) b.set(doc(d,'projects',projectId,'members',memberUid),{fullName:uid||'anonymous',role:'HEAD_OFFICE_MANAGER',active:true,assignedAt:serverTimestamp(),updatedAt:serverTimestamp(),...memberFields});
 if(includeActivity) b.set(doc(d,'projects',projectId,'activity',creationOperationId),{type:'CREATE',actorUid:uid||'anonymous',subjectUid:'',note:'Construction project created by manager.',updatedAt:serverTimestamp(),...activityFields});
 return b.commit();
}
test('Android-shaped transaction can read absent UUID then create project manager member and audit atomically',async()=>{
 const d=db('manager'),p=doc(d,'projects',creationProjectId);
 await assertSucceeds(runTransaction(d,async tx=>{
  const existing=await tx.get(p);if(existing.exists())throw new Error('Project ID collision');
  tx.set(p,{...projectData(),lastMutation:creationOperationId});
  tx.set(doc(d,'projects',creationProjectId,'members','manager'),{fullName:'Manager Name',role:'HEAD_OFFICE_MANAGER',active:true,assignedAt:serverTimestamp(),updatedAt:serverTimestamp()});
  tx.set(doc(d,'projects',creationProjectId,'activity',creationOperationId),{type:'CREATE',actorUid:'manager',subjectUid:'',note:'Construction project created by manager.',updatedAt:serverTimestamp()});
 }));
 await assertSucceeds(getDoc(p));await assertSucceeds(getDoc(doc(d,'projects',creationProjectId,'members','manager')));
});
test('Supervisor and anonymous sessions cannot create projects',async()=>{await assertFails(creationAttempt({uid:'supervisor'}));await assertFails(creationAttempt({uid:null}));});
test('Manager dashboard label or boolean flag does not substitute for exact trusted role claim',async()=>{
 await assertFails(creationAttempt({claims:{displayName:'Head Office Manager',role:'SITE_ENGINEER'}}));
 await assertFails(creationAttempt({claims:{HEAD_OFFICE_MANAGER:true}}));
 await assertFails(creationAttempt({claims:{role:'head_office_manager'}}));
});
test('new project IDs and operation IDs must match Android UUID v4 generation',async()=>{
 await assertFails(creationAttempt({projectId:'arbitrary-project-name'}));
 await assertFails(creationAttempt({projectId:'44444444-4444-1444-8444-444444444444'}));
 await assertFails(creationAttempt({fields:{lastMutation:'not-a-generated-operation'}}));
});
test('project creator and initial manager member must be the authenticated Manager',async()=>{
 await assertFails(creationAttempt({fields:{createdBy:'another-manager'}}));
 await assertFails(creationAttempt({memberUid:'another-manager'}));
 await assertFails(creationAttempt({fields:{memberUids:['manager','another-manager']}}));
 await assertFails(creationAttempt({fields:{memberUids:[]}}));
});
test('initial manager member must be active with exact role and server assignment timestamp',async()=>{
 await assertFails(creationAttempt({memberFields:{role:'SITE_ENGINEER'}}));
 await assertFails(creationAttempt({memberFields:{active:false}}));
 await assertFails(creationAttempt({memberFields:{assignedAt:new Date(0)}}));
 await assertFails(creationAttempt({memberFields:{admin:true}}));
});
test('project initial membership and matching audit are both mandatory in the atomic write',async()=>{
 await assertFails(creationAttempt({includeMember:false}));await assertFails(creationAttempt({includeActivity:false}));
 await assertFails(creationAttempt({activityFields:{actorUid:'another-manager'}}));
 await assertFails(creationAttempt({activityFields:{type:'UPDATE'}}));
});
test('standalone manager membership cannot be created under missing or unrelated existing project',async()=>{
 const d=db('manager'),data={fullName:'Manager',role:'HEAD_OFFICE_MANAGER',active:true,assignedAt:serverTimestamp(),updatedAt:serverTimestamp()};
 await assertFails(setDoc(doc(d,'projects',creationProjectId,'members','manager'),data));
 await assertFails(setDoc(doc(db('outsider'),'projects','site-a','members','outsider'),data));
});
test('project schema rejects unknown fields client times invalid dates and invalid coordinates',async()=>{
 await assertFails(creationAttempt({fields:{isAdmin:true}}));
 await assertFails(creationAttempt({fields:{createdAt:new Date(0)}}));
 await assertFails(creationAttempt({fields:{updatedAt:new Date(0)}}));
 await assertFails(creationAttempt({fields:{startDate:0}}));
 await assertFails(creationAttempt({fields:{startDate:'tomorrow'}}));
 await assertFails(creationAttempt({fields:{expectedCompletionDate:1}}));
 await assertFails(creationAttempt({fields:{latitude:NaN}}));
 await assertFails(creationAttempt({fields:{longitude:181}}));
});
test('creating again at an existing project ID cannot overwrite its immutable creation record',async()=>{
 await creationAttempt();await assertFails(creationAttempt());
});

// Expression-budget regressions: exercise failed branches with otherwise fresh mutation metadata.
test('defect immutable identity and unrelated fields are denied before workflow lookups',async()=>{
 await create();
 for(const fields of [{projectId:'invented-project'},{ownerUserId:'manager'},{defectId:'forged-id'},{createdAt:new Date(0)},{admin:true}]) {
  await assertFails(move('manager','PENDING','REJECTED',fields));
 }
});

test('valid-shaped outsider creation and inactive manager assignment are denied',async()=>{
 await assertFails(create('outsider',{ownerUserId:'outsider',imagePath:path('before','outsider')}));
 await create();
 await env.withSecurityRulesDisabled(async c=>updateDoc(doc(c.firestore(),'projects','site-a','members','manager'),{active:false}));
 await assertFails(assign());
});

test('repair submission cannot replace retained evidence or forge submitter or server time',async()=>{
 await create();await assign();await move('repairer','ASSIGNED','IN_PROGRESS');
 for(const fields of [{repairSubmittedBy:'engineer'},{repairSubmittedAt:new Date(0)},{repairEvidencePaths:[]},{ownerUserId:'repairer'}]) {
  await assertFails(move('repairer','IN_PROGRESS','READY_FOR_INSPECTION',{repairImagePath:path('after','repairer'),...fields}));
 }
 await assertSucceeds(move('repairer','IN_PROGRESS','READY_FOR_INSPECTION',{repairImagePath:path('after','repairer')}));
});

test('deadline-only changes in ASSIGNED and READY_FOR_INSPECTION retain manager authorization',async()=>{
 async function deadlineChange(uid,status) {
  const d=db(uid),b=writeBatch(d),event=`deadline-${Math.random().toString(36).slice(2)}`;
  b.update(doc(d,'defects',id),{deadline:Date.now()+259200000,managerNote:'Documented schedule extension.',updatedAt:serverTimestamp(),lastMutation:event});
  b.set(doc(d,'defects',id,'history',event),{previousStatus:status,newStatus:status,updatedBy:uid,updatedByName:uid,updatedAt:serverTimestamp(),comment:'Documented schedule extension.'});
  return b.commit();
 }
 await create();await assign();
 await assertSucceeds(deadlineChange('manager','ASSIGNED'));
 await move('repairer','ASSIGNED','IN_PROGRESS');await move('repairer','IN_PROGRESS','READY_FOR_INSPECTION',{repairImagePath:path('after','repairer')});
 await assertFails(deadlineChange('engineer','READY_FOR_INSPECTION'));
 await assertSucceeds(deadlineChange('manager','READY_FOR_INSPECTION'));
});

test('history previous state actor and standalone event remain protected',async()=>{
 await create();
 for(const fields of [{previousStatus:'ASSIGNED'},{updatedBy:'engineer'},{newStatus:'RESOLVED'}]) {
  const d=db('manager'),b=writeBatch(d),event=`bad-history-${Math.random().toString(36).slice(2)}`;
  b.update(doc(d,'defects',id),{status:'REJECTED',updatedAt:serverTimestamp(),lastMutation:event});
  b.set(doc(d,'defects',id,'history',event),{previousStatus:'PENDING',newStatus:'REJECTED',updatedBy:'manager',updatedByName:'Manager',updatedAt:serverTimestamp(),comment:'Documented rejection reason.',...fields});
  await assertFails(b.commit());
 }
 await assertFails(setDoc(doc(db('manager'),'defects',id,'history','standalone'),{previousStatus:'PENDING',newStatus:'REJECTED',updatedBy:'manager',updatedByName:'Manager',updatedAt:serverTimestamp(),comment:'Forged standalone rejection.'}));
});
