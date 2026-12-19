import { readFileSync } from 'node:fs';
import { initializeTestEnvironment, assertSucceeds, assertFails } from '@firebase/rules-unit-testing';
import { doc, setDoc, getDoc, updateDoc, serverTimestamp, Timestamp } from 'firebase/firestore';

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
  await assertSucceeds(setDoc(request(recipient, 'recipient'), payload('recipient')));
  await assertFails(updateDoc(ref(recipient), activate('recipient')));
  await assertFails(updateDoc(ref(owner), activate('stranger')));
  await assertSucceeds(getDoc(request(owner, 'recipient')));
  await assertFails(getDoc(request(stranger, 'recipient')));
  await assertSucceeds(updateDoc(ref(owner), activate('recipient')));
  await assertSucceeds(getDoc(ref(recipient)));
  await assertFails(getDoc(ref(stranger)));
  await assertFails(updateDoc(ref(owner), { scopes: ['quiz_results'] }));
  await assertFails(setDoc(doc(owner, 'digital_study_links_v1', code, 'records', 'example'), { data: 'test' }));
  await assertFails(setDoc(request(stranger, 'stranger'), payload('stranger')));
  await assertSucceeds(updateDoc(ref(recipient), { status: 'revoked', updated_at: serverTimestamp() }));
  await assertFails(getDoc(ref(recipient)));
  await assertFails(updateDoc(ref(owner), activate('recipient')));
  await assertFails(setDoc(doc(owner, 'users', 'owner'), { demo: true }));
  console.log('PASS: pairing allow/deny, verified identity, approval, revocation, scope immutability and payload isolation');
} finally {
  await env.cleanup();
}
