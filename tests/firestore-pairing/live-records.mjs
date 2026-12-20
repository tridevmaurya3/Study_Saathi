import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { assertFails } from '@firebase/rules-unit-testing';
import {
  collection, doc, documentId, getDocFromServer, getDocsFromServer, limit, onSnapshot,
  orderBy, query, serverTimestamp, setDoc, startAfter, updateDoc, where, writeBatch
} from 'firebase/firestore';

const id = n => n.toString(16).padStart(32, '0');
const digest = text => createHash('sha256').update(text).digest('hex');
const rows = [
  ['student_profiles', 'profile', 0, {student_name:'विद्या'}],
  ['school_curriculum_profiles', 'curriculum', 0, {education_board:'CBSE'}],
  ['school_subjects', 'curriculum', 2, {subject_name_english:'Math'}],
  ['school_books', 'curriculum', 3, {book_title:'Mathematics'}],
  ['school_book_chapters', 'digital_content', 4, {chapter_title_english:'Fractions'}],
  ['school_book_chapter_pages', 'digital_content', 5, {page_order:1,raw_ocr_text:'भिन्न — ½'}],
  ['school_book_chapter_contents', 'digital_content', 5, {chapter_summary_hindi:'आधा'}],
  ['lesson_progress', 'progress', 0, {progress_percent:75}],
  ['quiz_attempts', 'quiz_results', 0, {correct_answers:3,total_questions:4,percentage:75}],
  ['smart_exam_results', 'quiz_results', 0, {
    attempt_id:'11111111-1111-4111-8111-111111111111',subject_name:'Math',chapter_title:'Fractions',
    total_questions:4,correct_answers:3,wrong_answers:1,skipped_answers:0,pending_review:0,
    earned_marks:3,total_marks:4,score_percent:75,duration_seconds:600,elapsed_seconds:60,submitted_at:1000
  }]
];

// Exercise transport with a second student and synthetic data. Approval is
// checked by the Android publisher, not established by this Firestore fixture.
export async function liveRecords({owner, recipient, stranger, invite, payload, activate, student}) {
  const code=id(101), second=id(102);
  const link=db=>doc(db,'digital_study_links_v1',code);
  const root=(db,s=second)=>doc(db,'digital_study_owners_v1','owner','students',s);
  const records=db=>collection(root(db),'records');
  const scopes=[...new Set(rows.map(row=>row[1]))];
  await setDoc(link(owner),{...invite(),student_id:second,scopes});
  await setDoc(doc(link(recipient),'requests','recipient'),payload('recipient'));
  const approval=writeBatch(owner);
  approval.update(link(owner),activate('recipient'));
  const pointer={link_code:code,updated_at:serverTimestamp()};
  approval.set(doc(root(owner),'access','recipient'),pointer);
  await approval.commit();
  await assertFails(setDoc(doc(root(owner,student),'access','recipient'),pointer));

  async function publish(n, revision, data) {
    const [table,scope,parent]=rows[n-1];
    const ref=doc(records(owner),id(n));
    const version=id(1000*n+revision), text=JSON.stringify(data);
    const batch=writeBatch(owner);
    batch.set(ref,{table,scope,parent_id:parent?id(parent):'',revision,version,
      chunk_count:1,byte_count:Buffer.byteLength(text),sha256:digest(text),deleted:false,updated_at:serverTimestamp()});
    batch.set(doc(ref,'chunks',version+'_00'),{version,index:0,content:text});
    if(revision>1) batch.delete(doc(ref,'chunks',id(1000*n+revision-1)+'_00'));
    await batch.commit();
  }
  for(const [i,row] of rows.entries()) await publish(i+1,1,row[3]);
  for(const scope of scopes) {
    const visible=[];
    let after='';
    for(let page=0; page<rows.length; page++) {
      const q=query(records(recipient),where('scope','==',scope),orderBy(documentId()),
        ...(after?[startAfter(after)]:[]),limit(3));
      const snap=await getDocsFromServer(q);
      for(const manifest of snap.docs.slice(0,2)){
        const meta=manifest.data();
        const chunks=await getDocsFromServer(query(collection(manifest.ref,'chunks'),
          where('version','==',meta.version),limit(meta.chunk_count+1)));
        assert.equal(chunks.size,1);
        const text=chunks.docs[0].data().content;
        assert.equal(digest(text),meta.sha256);
        assert.equal(Buffer.byteLength(text),meta.byte_count);
        visible.push([manifest.id,meta.table,meta.parent_id,JSON.parse(text)]);
        after=manifest.id;
      }
      if(snap.size<3) break;
    }
    assert.deepEqual(visible,rows.flatMap(([table,s,parent,data],i)=>
      s===scope?[[id(i+1),table,parent?id(parent):'',data]]:[]));
  }
  await assertFails(getDocFromServer(doc(records(stranger),id(8))));
  const progress=doc(records(recipient),id(8));
  let unsubscribe;
  try {
    await new Promise((resolve,reject)=>{
      const timer=setTimeout(()=>reject(Error('No confirmed progress update')),30000);
      const finish=err=>{clearTimeout(timer); if(err)reject(err); else resolve();};
      let started=false;
      unsubscribe=onSnapshot(progress,{includeMetadataChanges:true},snapshot=>{
        if(snapshot.metadata.fromCache||snapshot.metadata.hasPendingWrites)return;
        if(snapshot.data()?.revision===1&&!started){
          started=true;
          publish(8,2,{progress_percent:100}).catch(finish);
        }else if(started&&snapshot.data()?.revision===2) finish();
      },finish);
    });
  } finally { unsubscribe?.(); }
  const latest=doc(progress,'chunks',id(8002)+'_00');
  assert.equal((await getDocFromServer(latest)).data().content,'{"progress_percent":100}');
  await updateDoc(link(recipient),{status:'revoked',updated_at:serverTimestamp()});
  await assertFails(getDocFromServer(progress));
  await assertFails(getDocFromServer(latest));
  console.log('PASS: 10 record types, scope pagination, UTF-8 chunks, student binding, live update and revocation');
}
