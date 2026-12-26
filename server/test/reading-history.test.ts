import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import type { AddressInfo } from "node:net";
import { createApp } from "../src/app.ts";

test("Authenticated seven-day history preserves exact dated book records and unknown legacy remainders", async () => {
  const root = fs.mkdtempSync(path.join(os.tmpdir(), "dengye-daily-history-"));
  let app = createApp({host:"127.0.0.1",port:0,dataDir:root}); let base="";
  const listen=async()=>{await new Promise<void>(resolve=>app.server.listen(0,"127.0.0.1",resolve));base=`http://127.0.0.1:${(app.server.address() as AddressInfo).port}`;};
  async function req(method:string,url:string,token?:string,body?:unknown) {
    const r=await fetch(base+url,{method,headers:{...(token?{Authorization:`Bearer ${token}`}:{}),
      ...(body===undefined?{}:{"Content-Type":"application/json"})},body:body===undefined?undefined:JSON.stringify(body)});
    const text=await r.text();return {status:r.status,data:text?JSON.parse(text):{}};
  }
  const d="2026-12-24", end="2026-12-25";
  try {
    await listen();
    const first=(await req("POST","/api/auth/register",undefined,{username:"history_a",password:"password123",displayName:"甲"})).data;
    await req("PUT","/api/admin/invite",first.token,{inviteCode:"HISTORY"});
    const second=(await req("POST","/api/auth/register",undefined,{username:"history_b",password:"password123",displayName:"乙",inviteCode:"HISTORY"})).data;
    const a=first.token,b=second.token,uid=first.user.id;
    const create=async(title:string,linked?:string)=>(await req("POST","/api/books",a,{title,author:"原作者",wereadBookId:linked})).data.book.id;
    const book=await create("第一本","source-A"), edition=await create("同源不同版","source-A"), other=await create("另一本");
    // Reopen a real older schema containing legacy aggregate and source notes.
    app.db.exec("DROP TRIGGER preserve_reading_history_metadata; DROP TABLE reader_book_daily; DROP TABLE reading_history_book_metadata; DROP INDEX idx_annotation_client_identity; ALTER TABLE annotations DROP COLUMN client_annotation_id;");
    app.db.prepare("INSERT INTO daily_reading_stats VALUES(?,?,?,?,?)").run(uid,d,1000,800,1);
    app.db.prepare("INSERT INTO annotations(id,user_id,book_id,chapter_index,chapter_title,start_offset,end_offset,quote_text,note_text,style_key,color_key,source,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)")
      .run("legacy-note",uid,book,0,"章节",0,2,"旧引文","旧笔记","wave","lamp","LOCAL",1,1);
    await app.close();app=createApp({host:"127.0.0.1",port:0,dataDir:root});await listen();
    assert.equal((await req("GET",`/api/books/${book}/annotations`,a)).data.annotations[0].id,"legacy-note");
    const report=async(token:string,id:string,date:string,reader:number,imported:number)=>{
      assert.equal((await req("POST","/api/stats/reading",token,{bookId:id,dateKey:date,readerDeltaSeconds:reader,wereadDailyMap:{[date]:imported}})).status,200);
    };
    await report(a,book,d,30,120);await report(a,book,d,30,120);
    await report(a,edition,d,20,180);await report(a,edition,d,0,10); // stale cumulative daily must not reduce a verified value
    await report(a,other,"2026-12-25",30,40);await report(a,other,"2026-12-18",7,8); // outside the seven actual dates
    await report(b,book,d,999,999);
    const stats=async(token:string)=>(await req("GET",`/api/stats/profile?endDate=${end}`,token)).data.stats;
    let s=await stats(a);
    assert.deepEqual(s.dailyTotals.map((x:any)=>x.dateKey),["2026-12-19","2026-12-20","2026-12-21","2026-12-22","2026-12-23",d,end]);
    const day=()=>s.dailyTotals[5];
    assert.deepEqual(day(),{dateKey:d,readerSeconds:1080,wereadSeconds:680,unattributedReaderSeconds:1000,unattributedWeReadSeconds:500});
    const exact=()=>s.dailyBookTimes.filter((x:any)=>x.dateKey===d);
    assert.equal(exact().length,2);
    assert.equal(exact().find((x:any)=>x.bookId===book).readerSeconds,60);
    assert.equal(exact().find((x:any)=>x.bookId===edition).wereadSeconds,180);
    assert.equal(s.dailyBookTimes.some((x:any)=>x.dateKey==="2026-12-18"),false);
    assert.equal((await stats(b)).dailyTotals[5].readerSeconds,999);
    assert.equal((await stats(b)).dailyBookTimes.length,1);
    assert.equal((await req("GET",`/api/stats/profile?endDate=2026-02-31`,a)).status,400);
    assert.equal((await req("POST","/api/stats/reading",a,{bookId:book,dateKey:"2026-02-31",readerDeltaSeconds:1})).status,400);
    assert.equal((await req("GET",`/api/stats/profile?endDate=${end}`)).status,401);
    await req("PUT",`/api/books/${book}/shelf`,a,{inShelf:false});
    s=await stats(a);assert.equal(day().readerSeconds,1080);
    await req("PUT",`/api/books/${book}/shelf`,a,{inShelf:true});
    s=await stats(a);assert.equal(day().wereadSeconds,680);

    // Identical logical imported IDs from separate account/book pairs must
    // coexist, and standalone imported thoughts need no fabricated quotation.
    const thought = {id:"same-external",source:"WEREAD",chapterIndex:-1,startOffset:-1,endOffset:-1,quoteText:"",noteText:"真实想法"};
    const write=async(token:string,id:string,noteText:string)=>{
      const r=await req("PUT",`/api/books/${id}/annotations`,token,{annotations:[{...thought,noteText}]});
      assert.equal(r.status,200);assert(r.data.annotations.some((x:any)=>x.id===thought.id&&x.noteText===noteText&&x.quoteText===""));
    };
    await write(a,book,"甲想法");await write(b,book,"乙想法");await write(a,edition,"同账号另一书");
    const ann=async(token:string,id:string)=>(await req("GET",`/api/books/${id}/annotations`,token)).data.annotations;
    assert.equal((await ann(a,book)).find((x:any)=>x.id===thought.id).noteText,"甲想法");
    assert.equal((await ann(b,book)).find((x:any)=>x.id===thought.id).noteText,"乙想法");
    assert.equal((await ann(a,edition)).find((x:any)=>x.id===thought.id).noteText,"同账号另一书");
    const rejected=await req("PUT",`/api/books/${edition}/annotations`,a,{annotations:[{...thought,id:"empty-local",source:"LOCAL"}]});
    assert(!rejected.data.annotations.some((x:any)=>x.id==="empty-local"));
    await req("DELETE",`/api/books/${book}/annotations/${thought.id}`,a);
    assert(!(await ann(a,book)).some((x:any)=>x.id===thought.id));
    assert((await ann(b,book)).some((x:any)=>x.id===thought.id));assert((await ann(a,edition)).some((x:any)=>x.id===thought.id));
    await req("DELETE",`/api/books/${book}`,a);
    s=await stats(a);
    const archived=exact().find((x:any)=>x.bookId===book);
    assert.equal(archived.title,"第一本");assert.equal(archived.author,"原作者");assert.equal(archived.readerSeconds,60);assert.equal(archived.wereadSeconds,120);
    assert.equal(day().readerSeconds,1080);assert.equal(day().wereadSeconds,680);
    await app.close();app=createApp({host:"127.0.0.1",port:0,dataDir:root});await listen();
    s=await stats(a);assert.equal(day().readerSeconds,1080);
    assert.equal((await ann(a,edition)).find((x:any)=>x.id===thought.id).noteText,"同账号另一书");
  } finally {await app.close();fs.rmSync(root,{recursive:true,force:true});}
});
