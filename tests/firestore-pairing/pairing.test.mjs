import { liveRecords } from "./live-records.mjs";
import { readFileSync } from 'node:fs';
import { initializeTestEnvironment, assertSucceeds, assertFails } from '@firebase/rules-unit-testing';
import { doc, setDoc, getDoc, updateDoc, serverTimestamp, Timestamp, writeBatch, collection, getDocs, query, limit, where, deleteDoc } from 'firebase/firestore';

const projectId = 'demo-digital-study-pairing';
const rules = readFileSync(new URL('../../firestore.digital-study-pairing.candidate.rules', import.meta.url), 'utf8');
const env = await initializeTestEnvironment({ projectId, firestore: { rules } });
try {
  await env.clearFirestore();
  const authenticated = (uid, emailVerified = true) => env.authenticatedContext(uid, {
    email: uid + '@example.test', email_verified: emailVerified
  }).firestore();
  const owner = authenticated('owner'), recipient = authenticated('recipient');
  const stranger = authenticated('stranger'), unverified = authenticated('unverified', false);
  const anonymous = env.unauthenticatedContext().firestore();
  const code = '1'.repeat(32), student = '2'.repeat(32);
  const ref = (db, id = code) => doc(db, 'digital_study_links_v1', id);
  const request = (db, uid, id = code) => doc(db, 'digital_study_links_v1', id, 'requests', uid);
  const invite = () => ({
    owner_uid: 'owner', student_id: student, scopes: ['profile', 'digital_content'],
    status: 'pending', recipient_uid: '', created_at: serverTimestamp(),
    updated_at: serverTimestamp(), expires_at: Timestamp.fromMillis(Date.now() + 600000)
  });
  const payload = uid => ({ uid, email: uid + '@example.test', requested_at: serverTimestamp() });
  const activate = uid => ({ status: 'active', recipient_uid: uid, updated_at: serverTimestamp() });
  await assertFails(setDoc(ref(owner, '3'.repeat(32)), { ...invite(), scopes: ['private_notes'] }));
  await assertFails(setDoc(ref(owner, '4'.repeat(32)), { ...invite(), expires_at: Timestamp.fromMillis(Date.now() - 1000) }));
  await assertFails(setDoc(ref(stranger, '5'.repeat(32)), invite()));
  await assertSucceeds(setDoc(ref(owner), invite()));
  await assertFails(getDoc(ref(anonymous)));
  await assertFails(getDoc(ref(recipient)));
  await assertFails(setDoc(request(unverified, 'unverified'), payload('unverified')));
  await assertFails(setDoc(request(stranger, 'recipient'), payload('recipient')));
  await assertFails(setDoc(request(recipient, 'recipient'), { ...payload('recipient'), email: 'owner@example.test' }));
  await assertFails(setDoc(request(owner, 'owner'), payload('owner')));
  await assertSucceeds(setDoc(request(recipient, 'recipient'), payload('recipient')));
  await assertFails(updateDoc(ref(recipient), activate('recipient')));
  await assertFails(updateDoc(ref(owner), activate('stranger')));
  await assertSucceeds(getDoc(request(owner, 'recipient')));
  await assertFails(getDoc(request(stranger, 'recipient')));
  await assertFails(updateDoc(ref(owner), activate('owner')));
  await assertFails(updateDoc(ref(owner), activate('recipient')));
  const approveBatch = writeBatch(owner);
  approveBatch.update(ref(owner), activate('recipient'));
  approveBatch.set(doc(owner,'digital_study_owners_v1','owner','students',student,'access','recipient'),
      {link_code:code,updated_at:serverTimestamp()});
  await assertSucceeds(approveBatch.commit());
  await assertSucceeds(getDoc(ref(recipient)));
  await assertFails(getDoc(ref(stranger)));
  await assertFails(updateDoc(ref(owner), { scopes: ['quiz_results'] }));
  await assertFails(setDoc(doc(owner, 'digital_study_links_v1', code, 'records', 'example'), { data: 'test' }));
  await assertFails(setDoc(request(stranger, 'stranger'), payload('stranger')));

  // Owner-only Google pilot: a separate active link, never a self invite.
  const ownUid='sameowner', ownStudent='a'.repeat(32), ownCode='b'.repeat(32);
  const ownGoogle=env.authenticatedContext(ownUid, {
    email: ownUid+'@example.test', email_verified: true,
    firebase:{sign_in_provider:'google.com',identities:{'google.com':['synthetic-google-subject']}}
  }).firestore();
  const ownPassword=authenticated(ownUid);
  const ownData=(overrides={})=>({
    owner_uid:ownUid,recipient_uid:ownUid,student_id:ownStudent,scopes:['profile','progress'],
    status:'active',connection_mode:'same_account',created_at:serverTimestamp(),
    updated_at:serverTimestamp(),expires_at:serverTimestamp(),...overrides
  });
  const ownPointer=(db)=>doc(db,'digital_study_owners_v1',ownUid,'students',ownStudent,'access',ownUid);
  const ownBatch=(db,id,data=ownData())=>{
    const batch=writeBatch(db);
    batch.set(ref(db,id),data);
    batch.set(ownPointer(db),{link_code:id,updated_at:serverTimestamp()});
    return batch.commit();
  };
  await assertFails(setDoc(ref(ownGoogle,ownCode),ownData())); // pointer is mandatory
  await assertFails(ownBatch(ownPassword,ownCode));
  await assertFails(ownBatch(stranger,ownCode));
  await assertFails(ownBatch(ownGoogle,ownCode,ownData({recipient_uid:'recipient'})));
  await assertFails(ownBatch(ownGoogle,ownCode,ownData({scopes:['digital_content']})));
  await assertSucceeds(ownBatch(ownGoogle,ownCode));
  await assertSucceeds(getDoc(ref(ownGoogle,ownCode)));
  await assertFails(getDoc(ref(stranger,ownCode)));
  await assertFails(getDoc(ownPointer(stranger)));
  await assertFails(setDoc(request(ownGoogle,ownUid,ownCode),{uid:ownUid,email:ownUid+'@example.test',requested_at:serverTimestamp()}));
  await assertFails(updateDoc(ref(ownGoogle,ownCode),{scopes:['digital_content']}));
  await assertSucceeds(updateDoc(ref(ownGoogle,ownCode),{status:'revoked',updated_at:serverTimestamp()}));
  await assertFails(setDoc(ownPointer(ownGoogle),{link_code:ownCode,updated_at:serverTimestamp()}));
  await assertFails(updateDoc(ref(ownGoogle,ownCode),{status:'active',updated_at:serverTimestamp()}));

  // Phase 3 canonical storage: one record, multiple authorized readers, owner-only writes.
  const recordId = '6'.repeat(32), version1 = '7'.repeat(32), version2 = '8'.repeat(32);
  const base = (db, ownerId = 'owner') => ['digital_study_owners_v1', ownerId, 'students', student];
  const record = (db, id = recordId, ownerId = 'owner') => doc(db, ...base(db, ownerId), 'records', id);
  const access = (db, uid) => doc(db, ...base(db), 'access', uid);
  const chunk = (db, version, index = 0) => doc(db, ...base(db), 'records', recordId, 'chunks', version + '_' + String(index).padStart(2,'0'));
  const manifest = (version, revision, table = 'school_book_chapter_pages', scope = 'digital_content', deleted = false) => ({
    table, scope, parent_id: '', revision, version, chunk_count: deleted ? 0 : 1,
    byte_count: deleted ? 0 : 10, sha256: 'a'.repeat(64), deleted, updated_at: serverTimestamp()
  });
  const part = version => ({ version, index: 0, content: 'digital OCR lesson' });
  const pointer = () => ({ link_code: code, updated_at: serverTimestamp() });
  await assertFails(setDoc(access(recipient,'recipient'), pointer()));
  await assertFails(setDoc(access(owner,'stranger'), pointer()));
  await assertSucceeds(setDoc(access(owner,'recipient'), pointer()));
  await assertFails(setDoc(chunk(owner,version1),part(version1)));
  await assertFails(setDoc(record(stranger,recordId,'owner'),manifest(version1,1)));
  await assertFails(setDoc(record(owner,'9'.repeat(32)),{...manifest(version1,1), original_scan:'not allowed'}));
  await assertFails(setDoc(record(owner,'a'.repeat(32)),manifest(version1,1,'private_notes','digital_content')));
  const first = writeBatch(owner);
  first.set(record(owner),manifest(version1,1));
  first.set(chunk(owner,version1),part(version1));
  await assertSucceeds(first.commit());
  await assertSucceeds(getDoc(record(recipient)));
  await assertSucceeds(getDoc(chunk(recipient,version1)));
  await assertFails(getDocs(query(collection(recipient,...base(recipient),'records'),where('scope','==','digital_content'))));
  await assertFails(getDocs(query(collection(recipient,...base(recipient),'records'),where('scope','==','digital_content'),limit(27))));
  await assertSucceeds(getDocs(query(collection(recipient,...base(recipient),'records'),where('scope','==','digital_content'),limit(26))));
  await assertFails(getDocs(query(collection(recipient,...base(recipient),'records',recordId,'chunks'),where('version','==',version1))));
  await assertFails(getDocs(query(collection(recipient,...base(recipient),'records',recordId,'chunks'),where('version','==',version1),limit(18))));
  await assertSucceeds(getDocs(query(collection(recipient,...base(recipient),'records',recordId,'chunks'),where('version','==',version1),limit(17))));
  await assertFails(getDoc(record(stranger)));
  await assertFails(getDoc(chunk(stranger,version1)));
  await assertFails(updateDoc(record(recipient),manifest(version2,2)));
  await assertFails(updateDoc(record(owner),manifest(version2,3)));
  await assertFails(deleteDoc(chunk(owner,version1)));
  await assertFails(setDoc(chunk(owner,version1),part(version1)));
  const quizId = 'b'.repeat(32);
  await assertSucceeds(setDoc(record(owner,quizId),manifest(version1,1,'quiz_attempts','quiz_results')));
  await assertFails(getDoc(record(recipient,quizId)));
  const second = writeBatch(owner);
  second.set(record(owner),manifest(version2,2));
  second.delete(chunk(owner,version1));
  second.set(chunk(owner,version2),part(version2));
  await assertSucceeds(second.commit());
  await assertFails(getDoc(chunk(recipient,version1)));
  await assertSucceeds(getDoc(chunk(recipient,version2)));
  if ((await getDoc(chunk(owner,version1))).exists()) throw Error("Old chunk survived replacement");
  await assertSucceeds(updateDoc(record(owner),manifest('c'.repeat(32),3,'school_book_chapter_pages','digital_content',true)));
  await assertFails(getDoc(chunk(recipient,version2)));
  await assertSucceeds(deleteDoc(chunk(owner,version2)));

  await assertSucceeds(updateDoc(ref(recipient), { status: 'revoked', updated_at: serverTimestamp() }));
  await assertFails(getDoc(ref(recipient)));
  await assertFails(getDoc(record(recipient)));
  await assertFails(getDoc(access(recipient,'recipient')));
  await assertFails(updateDoc(ref(owner), activate('recipient')));
  await assertFails(setDoc(doc(owner, 'users', 'owner'), { demo: true }));
  await liveRecords({owner,recipient,stranger,invite,payload,activate,student});
  console.log('PASS: pairing allow/deny, verified identity, approval, revocation, scope immutability and payload isolation; canonical access, scoped queries, revision conflict, chunk isolation, tombstones');
} finally {
  await env.cleanup();
}
