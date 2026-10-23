(() => {
'use strict';
const $ = id => document.getElementById(id);
const keys = {
 books:'shorts-reading-v2-books', saved:'shorts-reading-v2-saved',
 readings:'shorts-reading-v2-notes', notes:'shorts-reading-v2-notepad', size:'shorts-reading-v2-size'
};
const read = (key, fallback) => { try { const data = JSON.parse(localStorage.getItem(key)); return data === null ? fallback : data; } catch (e) { return fallback; } };
const write = (key, value) => { try { localStorage.setItem(key, JSON.stringify(value)); return true; } catch (e) { notice('Not enough space to save. Free some phone storage and try again.'); return false; } };
const sections = ['bible','quran','hymns-en','hymns-yo','notes','saved'];
let books=[], surahs=[], englishHymns=[], yorubaHymns=[];
let section='bible', filter='all', current=null, currentBook=null, noteId=null;
let size=Math.max(16,Math.min(30,Number(read(keys.size,20))||20));
function notice(message){const el=$('status');el.hidden=false;el.textContent=message;}
function clearNotice(){$('status').hidden=true;$('status').textContent='';}
function node(tag,cls,text){const el=document.createElement(tag);if(cls)el.className=cls;if(text!==undefined)el.textContent=String(text);return el;}
function clear(element){while(element.firstChild)element.removeChild(element.firstChild);}
function btn(label,action,css){const b=node('button',css,label);b.type='button';b.addEventListener('click',action);return b;}
async function json(path){const response=await fetch(path,{cache:'force-cache'});if(!response.ok)throw new Error('Resource unavailable: '+path);return response.json();}
function isCollection(name){return ['bible','quran','hymns-en','hymns-yo'].includes(name);}
function show(sectionName){
 section=sections.includes(sectionName)?sectionName:'bible'; current=null; clearNotice();
 $('library').hidden=!isCollection(section); $('chapter').hidden=true; $('notes').hidden=section!=='notes'; $('saved').hidden=section!=='saved';
 document.querySelectorAll('.tabs button').forEach(b=>{b.classList.toggle('selected',b.dataset.tab===section);b.setAttribute('aria-current',b.dataset.tab===section?'page':'false');});
 if(isCollection(section)){
  filter='all';$('search').value='';$('testamentFilters').hidden=section!=='bible';
  const data=collectionData(section);
  $('libraryTitle').textContent=data.title;$('libraryCount').textContent=data.count;$('collectionTag').textContent=data.tag;
  $('libraryHelp').textContent=data.help;$('search').placeholder=data.search;
  document.querySelectorAll('.filters button').forEach(b=>b.classList.toggle('active',b.dataset.group==='all'));
  renderLibrary();
 } else if(section==='notes'){showNoteList();} else {renderSaved();}
 window.scrollTo(0,0);
}
function collectionData(kind){
 if(kind==='bible')return {title:'Bible books',count:'66 books',tag:'KING JAMES VERSION',help:'Genesis to Revelation · 39 Old Testament books and 27 New Testament books.',search:'Search books'};
 if(kind==='quran')return {title:'Quran surahs',count:'114 surahs',tag:'QURAN · ARABIC',help:'Complete Arabic text · 114 surahs · 6,236 ayahs. No translation is included in this edition.',search:'Search surahs'};
 if(kind==='hymns-en')return {title:'English hymns',count:englishHymns.length+' hymns',tag:'CHRISTIAN HYMNBOOK · ENGLISH',help:'Classic public-domain hymns for worship, choir practice and personal devotion.',search:'Search English hymns'};
 return {title:'Yoruba hymns',count:yorubaHymns.length+' hymns',tag:'ÌWÉ ORIN ÌYÌN · YORÙBÁ',help:'Original Yoruba-language worship texts prepared for this reader.',search:'Search Yoruba hymns'};
}
function collectionItems(kind){return kind==='bible'?books:kind==='quran'?surahs:kind==='hymns-en'?englishHymns:yorubaHymns;}
function itemTitle(item){return item.title||item.name||'Untitled';}
function renderLibrary(){
 const list=$('items');clear(list);const search=$('search').value.trim().toLowerCase();const rows=collectionItems(section);
 const matches=rows.filter(x=>{
  const text=[itemTitle(x),x.name||'',x.arabicName||'',x.number||'',x.author||'',x.testament||''].join(' ').toLowerCase();
  const match=text.indexOf(search)>=0;
  return match&&(section!=='bible'||filter==='all'||x.testament===filter);
 });
 matches.forEach(item=>{
  const card=btn('',()=>openItem(item,1),'book-card');
  card.appendChild(node('strong','',itemTitle(item)));
  if(section==='quran'){card.appendChild(node('div','arabic-name',item.arabicName));card.appendChild(node('small','',item.ayahCount+' ayahs'));}
  else if(section==='bible'){card.appendChild(node('small','',item.chapters+' chapters · '+item.testament));}
  else {card.appendChild(node('small','',item.author||'Hymn'));card.appendChild(node('small','',item.stanzas.length+' verses / stanzas'));}
  list.appendChild(card);
 });
 if(!matches.length)list.appendChild(node('p','helper','No matches. Try another name.'));
}
function readingKey(){
 if(!current)return '';
 if(current.kind==='bible')return 'b|'+current.item.name+'|'+current.chapter;
 if(current.kind==='quran')return 'q|'+current.item.number;
 if(current.kind==='hymns-en')return 'e|'+current.item.id;
 if(current.kind==='hymns-yo')return 'y|'+current.item.id;
 return '';
}
function readingName(key){
 if(key.indexOf('b|')===0){const parts=key.split('|');return parts[1]+' '+parts[2]+' (KJV)';}
 if(key.indexOf('q|')===0){const id=Number(key.slice(2));const s=surahs.find(x=>x.number===id);return s?s.name+' (Quran)':'Surah '+id;}
 if(key.indexOf('e|')===0){const h=englishHymns.find(x=>x.id===Number(key.slice(2)));return h?h.title+' (English hymn)':'English hymn';}
 if(key.indexOf('y|')===0){const h=yorubaHymns.find(x=>x.id===Number(key.slice(2)));return h?h.title+' (Yoruba hymn)':'Yoruba hymn';}
 return key;
}
async function openItem(item,chapter){
 clearNotice();const kind=section,isBible=kind==='bible',isQuran=kind==='quran',isHymn=kind==='hymns-en'||kind==='hymns-yo';
 current={kind,item,chapter:isBible?(chapter||1):1};
 $('chapter').hidden=false;$('library').hidden=true;$('notes').hidden=true;$('saved').hidden=true;
 $('chapterTitle').textContent=isBible?item.name+' '+current.chapter:itemTitle(item);
 $('chapterLabel').textContent=isBible?'KING JAMES VERSION':isQuran?'QURAN · ARABIC':kind==='hymns-en'?'ENGLISH HYMNBOOK':'YORUBA HYMNBOOK';
 $('chapterMeta').textContent=isBible?'King James Version · Chapter '+current.chapter:isQuran?item.arabicName+' · '+item.ayahCount+' ayahs · Arabic text':(item.author||'Hymn')+' · '+(kind==='hymns-en'?'English':'Yoruba');
 $('chapterChoice').hidden=!isBible;$('chapterChoiceLabel').hidden=!isBible;
 const select=$('chapterChoice');clear(select);
 if(isBible){for(let i=1;i<=item.chapters;i++){const opt=node('option','',String(i));opt.value=String(i);if(i===current.chapter)opt.selected=true;select.appendChild(opt);}}
 $('verses').classList.toggle('arabic',isQuran);$('verses').classList.toggle('hymn-verses',isHymn);clear($('verses'));
 $('verses').appendChild(node('p','helper','Opening reading…'));
 try{
  let documentData=null, verseLines=[];
  if(isBible){documentData=(currentBook&&currentBook.book===item.name)?currentBook:await json('../scripture/kjv/'+encodeURIComponent(item.file));currentBook=documentData;verseLines=documentData.chapters[current.chapter-1].verses.map(v=>v.text);}
  else if(isQuran){documentData=await json('../quran/surahs/'+item.number+'.json');verseLines=documentData.ayahs;}
  else verseLines=item.stanzas;
  if(!Array.isArray(verseLines)||verseLines.length===0)throw new Error('Empty reading');
  clear($('verses'));
  if(isQuran&&item.number!==1&&item.number!==9){const basmala=node('p','verse','بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ');basmala.style.textAlign='center';$('verses').appendChild(basmala);}
  verseLines.forEach((line,i)=>{const p=node('p','verse');const sup=node('sup','',String(i+1));p.appendChild(sup);p.appendChild(document.createTextNode(line));$('verses').appendChild(p);});
  const bookmarks=read(keys.saved,[]);$('bookmark').textContent=bookmarks.indexOf(readingKey())>=0?'★ Saved':'☆ Save';
  $('verses').style.setProperty('--script',size+'px');
  const rnotes=read(keys.readings,{});$('readerNote').value=rnotes[readingKey()]||'';
  const rows=collectionItems(kind);const index=rows.indexOf(item);
  const isFirst=isBible?(index===0&&current.chapter===1):index===0;
  const isLast=isBible?(index===rows.length-1&&current.chapter===item.chapters):index===rows.length-1;
  $('previous').disabled=isFirst;$('next').disabled=isLast;
 }catch(e){clear($('verses'));$('verses').appendChild(node('p','helper',isBible?'This Bible book is not bundled in this APK. Install a build that passes the complete-KJV content check.':isQuran?'This surah could not be opened. Reinstall the complete package.':'This hymn could not be opened. Reinstall the current app update.'));notice('Reading content unavailable.');}
 window.scrollTo(0,0);
}
function navigate(delta){
 if(!current)return;const old=current;
 if(old.kind==='bible'){
  const i=books.indexOf(old.item),c=old.chapter+delta;
  if(c<1){if(i===0)return;openItem(books[i-1],books[i-1].chapters);}
  else if(c>old.item.chapters){if(i>=books.length-1)return;openItem(books[i+1],1);}
  else openItem(old.item,c);
 } else {
  const rows=collectionItems(old.kind),i=rows.indexOf(old.item),target=rows[i+delta];if(target)openItem(target,1);
 }
}
function openSavedReading(key){
 if(key.indexOf('b|')===0){const arr=key.split('|');const item=books.find(x=>x.name===arr[1]);if(item){show('bible');openItem(item,Number(arr[2]));}}
 else if(key.indexOf('q|')===0){const item=surahs.find(x=>x.number===Number(key.slice(2)));if(item){show('quran');openItem(item,1);}}
 else if(key.indexOf('e|')===0){const item=englishHymns.find(x=>x.id===Number(key.slice(2)));if(item){show('hymns-en');openItem(item,1);}}
 else if(key.indexOf('y|')===0){const item=yorubaHymns.find(x=>x.id===Number(key.slice(2)));if(item){show('hymns-yo');openItem(item,1);}}
}
function renderSaved(){
 const list=$('savedList');clear(list);const saved=read(keys.saved,[]);
 saved.forEach(key=>{const c=btn(readingName(key),()=>openSavedReading(key),'book-card');list.appendChild(c);});
 if(!saved.length)list.appendChild(node('p','helper','Open a chapter, surah or hymn and tap Save to keep it here.'));
}
function localDate(date){const d=date||new Date();return d.getFullYear()+'-'+String(d.getMonth()+1).padStart(2,'0')+'-'+String(d.getDate()).padStart(2,'0');}
function noteSummary(entry){
 const meta=[];if(entry.date)meta.push(entry.date);if(entry.time)meta.push(entry.time);if(entry.church)meta.push(entry.church);if(entry.location)meta.push(entry.location);if(entry.scripture)meta.push(entry.scripture);
 return meta.join(' · ')+(entry.body?' — '+entry.body.slice(0,80):'');
}
function showNoteList(){
 $('noteEditor').hidden=true;$('noteList').hidden=false;
 const search=$('noteSearch').value.toLowerCase().trim();const entries=read(keys.notes,[]).slice().sort((a,b)=>(b.updated||0)-(a.updated||0));clear($('noteList'));
 entries.filter(v=>[v.title,v.body,v.date,v.time,v.church,v.location,v.service,v.speaker,v.scripture,v.topic,v.tags].join(' ').toLowerCase().indexOf(search)>=0).forEach(entry=>{
  const el=btn('',()=>editNote(entry.id),'book-card');el.appendChild(node('strong','',entry.title||'Untitled note'));el.appendChild(node('small','',noteSummary(entry)));$('noteList').appendChild(el);
 });
 if(!$('noteList').childNodes.length)$('noteList').appendChild(node('p','helper','Your church and study notes will appear here.'));
}
function editNote(id){
 noteId=id;const old=read(keys.notes,[]).find(n=>n.id===id);$('noteTitle').value=old?old.title:'';$('noteBody').value=old?old.body:'';
 $('noteDate').value=old&&old.date?old.date:localDate();$('noteTime').value=old&&old.time?old.time:'';
 $('noteChurch').value=old&&old.church?old.church:'';$('noteLocation').value=old&&old.location?old.location:'';
 $('noteService').value=old&&old.service?old.service:'Sunday service';$('noteSpeaker').value=old&&old.speaker?old.speaker:'';
 $('noteScripture').value=old&&old.scripture?old.scripture:'';$('noteTopic').value=old&&old.topic?old.topic:'';$('noteTags').value=old&&old.tags?old.tags:'';
 $('noteDelete').hidden=!old;$('noteEditor').hidden=false;$('noteList').hidden=true;$('noteTitle').focus();window.scrollTo(0,0);
}
function saveNote(){
 const notes=read(keys.notes,[]);const title=$('noteTitle').value.trim(),body=$('noteBody').value.trim();
 const updated=Date.now();
 const record={
  id:noteId||'n'+updated+'-'+Math.floor(Math.random()*100000),title:title||$('noteTopic').value.trim()||'Church notes',body,updated,
  date:$('noteDate').value||localDate(),time:$('noteTime').value,
  church:$('noteChurch').value.trim(),location:$('noteLocation').value.trim(),service:$('noteService').value,
  speaker:$('noteSpeaker').value.trim(),scripture:$('noteScripture').value.trim(),topic:$('noteTopic').value.trim(),tags:$('noteTags').value.trim()
 };
 if(!body&&!record.topic&&!record.scripture){notice('Add your notes, topic or Bible passage before saving.');return;}
 const index=notes.findIndex(n=>n.id===record.id);if(index<0)notes.push(record);else notes[index]=record;
 if(write(keys.notes,notes)){noteId=null;clearNotice();showNoteList();}
}
function deleteNote(){if(!noteId)return;if(!confirm('Delete this note permanently?'))return;const notes=read(keys.notes,[]).filter(n=>n.id!==noteId);if(write(keys.notes,notes)){noteId=null;showNoteList();}}
// Wire view navigation.
document.querySelectorAll('.tabs button').forEach(b=>b.addEventListener('click',()=>show(b.dataset.tab)));
$('search').addEventListener('input',renderLibrary);
document.querySelectorAll('.filters button').forEach(b=>b.addEventListener('click',()=>{filter=b.dataset.group;document.querySelectorAll('.filters button').forEach(x=>x.classList.toggle('active',x===b));renderLibrary();}));
$('chapterBack').addEventListener('click',()=>show(section));
$('chapterChoice').addEventListener('change',()=>{if(current)openItem(current.item,Number($('chapterChoice').value));});
$('previous').addEventListener('click',()=>navigate(-1));$('next').addEventListener('click',()=>navigate(1));
$('smaller').addEventListener('click',()=>{size=Math.max(16,size-2);$('verses').style.setProperty('--script',size+'px');write(keys.size,size);});
$('larger').addEventListener('click',()=>{size=Math.min(30,size+2);$('verses').style.setProperty('--script',size+'px');write(keys.size,size);});
$('bookmark').addEventListener('click',()=>{if(!current)return;const key=readingKey();const saved=read(keys.saved,[]);const i=saved.indexOf(key);if(i>=0)saved.splice(i,1);else saved.push(key);if(write(keys.saved,saved))$('bookmark').textContent=i>=0?'☆ Save':'★ Saved';});
$('saveReaderNote').addEventListener('click',()=>{if(!current)return;const notes=read(keys.readings,{});notes[readingKey()]=$('readerNote').value;if(write(keys.readings,notes))notice('Reading note saved on this device.');});
$('noteSearch').addEventListener('input',showNoteList);
$('newNote').addEventListener('click',()=>editNote(null));$('noteBack').addEventListener('click',showNoteList);
$('noteSave').addEventListener('click',saveNote);$('noteDelete').addEventListener('click',deleteNote);
// Bring forward notes from older selected-passage Bible readers.
function migrateSelectedBibleNotes(){
 const marker='shorts-reading-v2-migration';
 try{if(localStorage.getItem(marker))return;
  const lookup={ps23:'Psalms|23',ps121:'Psalms|121',gen1:'Genesis|1',john3:'John|3',prov3:'Proverbs|3',matt6:'Matthew|6',phil4:'Philippians|4',josh1:'Joshua|1',rom8:'Romans|8',isa40:'Isaiah|40',mic6:'Micah|6',mark12:'Mark|12'};
  const notes=read(keys.readings,{}),saved=read(keys.saved,[]),previous=read('shorts-bible-bookmarks',[]);
  Object.keys(lookup).forEach(id=>{const key='b|'+lookup[id];const old=read('shorts-bible-note-'+id,'');if(old&&!notes[key])notes[key]=old;if(Array.isArray(previous)&&previous.indexOf(id)>=0&&saved.indexOf(key)<0)saved.push(key);});
  if(write(keys.readings,notes)&&write(keys.saved,saved))localStorage.setItem(marker,'1');
 }catch(e){}
}
const backupKeys={saved:keys.saved,readings:keys.readings,notes:keys.notes};
function validOptional(note,name,max){return note[name]===undefined||(typeof note[name]==='string'&&note[name].length<=max);}
function validNote(note){return note&&typeof note==='object'&&typeof note.id==='string'&&note.id.length<=120&&typeof note.body==='string'&&note.body.length<=50000&&typeof note.title==='string'&&note.title.length<=120&&Number.isFinite(note.updated)&&['date','time','church','location','service','speaker','scripture','topic','tags'].every((k)=>validOptional(note,k,k==='body'?50000:300));}
function validReadingNotes(obj){return obj&&!Array.isArray(obj)&&typeof obj==='object'&&Object.entries(obj).length<=20000&&Object.entries(obj).every(([key,value])=>key.length<=160&&typeof value==='string'&&value.length<=10000);}
window.ReaderBackup={
 exportData(){return {format:1,app:'Shorts Browser',saved:read(keys.saved,[]),readings:read(keys.readings,{}),notes:read(keys.notes,[]) };},
 restoreData(payload){
  try{
   if(typeof payload!=='string'||payload.length>2097152)return false;const incoming=JSON.parse(payload);
   if(!incoming||incoming.format!==1||incoming.app!=='Shorts Browser')return false;
   if(!Array.isArray(incoming.saved)||incoming.saved.length>5000||!incoming.saved.every(key=>typeof key==='string'&&key.length<=160&&/^(b\|[^|]+\|[0-9]+|q\|[0-9]+|e\|[0-9]+|y\|[0-9]+)$/.test(key)))return false;
   if(!validReadingNotes(incoming.readings))return false;
   if(!Array.isArray(incoming.notes)||incoming.notes.length>1000||!incoming.notes.every(validNote))return false;
   const saved=new Set(read(keys.saved,[]));incoming.saved.forEach(key=>saved.add(key));
   const readingNotes=Object.assign(Object.create(null),incoming.readings,read(keys.readings,{}));
   const notes=read(keys.notes,[]).slice();incoming.notes.forEach(note=>{const i=notes.findIndex(existing=>existing.id===note.id);if(i<0)notes.push(note);else if(note.updated>notes[i].updated)notes[i]=note;});
   const changes=[[keys.saved,Array.from(saved)],[keys.readings,readingNotes],[keys.notes,notes]];
   if(changes.some(([key,value])=>JSON.stringify(value).length>1048576))return false;
   const previous=changes.map(([key])=>localStorage.getItem(key));
   try{changes.forEach(([key,value])=>localStorage.setItem(key,JSON.stringify(value)));}
   catch(error){changes.forEach(([key],i)=>{if(previous[i]===null)localStorage.removeItem(key);else localStorage.setItem(key,previous[i]);});return false;}
   if(section==='notes')showNoteList();else if(section==='saved')renderSaved();notice('Reading notes restored.');return true;
  }catch(error){return false;}
 }
};
$('exportBackup').addEventListener('click',()=>{location.href='shorts://backup/export';});
$('importBackup').addEventListener('click',()=>{location.href='shorts://backup/import';});
// Load only small indexes, never the entire Bible or Quran into memory at once.
Promise.all([
 json('../scripture/kjv/books.json'),json('../quran/index.json'),
 json('hymns-en.json'),json('hymns-yo.json')
]).then(data=>{
 books=data[0];surahs=data[1];englishHymns=data[2].hymns;yorubaHymns=data[3].hymns;
 migrateSelectedBibleNotes();const target=location.hash.replace('#','');show(sections.includes(target)?target:'bible');
}).catch(e=>{notice('The reading library could not load. Reinstall the current app update.');});
})();
