(() => {
'use strict';
const $ = id => document.getElementById(id);
const keys = {books:'shorts-reading-v2-books', saved:'shorts-reading-v2-saved', readings:'shorts-reading-v2-notes', notes:'shorts-reading-v2-notepad', size:'shorts-reading-v2-size'};
const read = (key,fallback) => {try {const data=JSON.parse(localStorage.getItem(key)); return data===null?fallback:data;}catch(e){return fallback;}};
const write = (key,value) => {try {localStorage.setItem(key,JSON.stringify(value));return true;}catch(e){notice('Not enough space to save. Free some phone storage and try again.');return false;}};
let books=[],surahs=[],section='bible',filter='all',current=null,currentBook=null,noteId=null;
let size=Math.max(16,Math.min(30,Number(read(keys.size,20))||20));
function notice(message){const el=$('status');el.hidden=false;el.textContent=message;}
function clearNotice(){$('status').hidden=true;$('status').textContent='';}
function node(tag,cls,text){const el=document.createElement(tag);if(cls)el.className=cls;if(text!==undefined)el.textContent=String(text);return el;}
function clear(element){while(element.firstChild)element.removeChild(element.firstChild);}
function btn(label,action,css){let b=node('button',css,label);b.type='button';b.addEventListener('click',action);return b;}
async function json(path){const response=await fetch(path,{cache:'force-cache'});if(!response.ok)throw new Error('Resource unavailable: '+path);return response.json();}
function show(sectionName){section=sectionName;current=null;clearNotice();$('library').hidden=!(section==='bible'||section==='quran');$('chapter').hidden=true;$('notes').hidden=section!=='notes';$('saved').hidden=section!=='saved';
 document.querySelectorAll('.tabs button').forEach(b=>{b.classList.toggle('selected',b.dataset.tab===section);b.setAttribute('aria-current',b.dataset.tab===section?'page':'false');});
 if(section==='bible'||section==='quran'){filter='all';$('search').value='';$('testamentFilters').hidden=section!=='bible';$('libraryTitle').textContent=section==='bible'?'Bible books':'Quran surahs';$('libraryCount').textContent=section==='bible'?'66 books':'114 surahs';$('collectionTag').textContent=section==='bible'?'KING JAMES VERSION':'ARABIC · UTHMANI';$('libraryHelp').textContent=section==='bible'?'Genesis to Revelation · 39 Old Testament books and 27 New Testament books.':'Complete Arabic text · 114 surahs · 6,236 ayahs.';$('search').placeholder=section==='bible'?'Search books':'Search surahs';renderLibrary();}
 else if(section==='notes'){showNoteList();}else{renderSaved();}
 window.scrollTo(0,0);
}
function renderLibrary(){const list=$('items');clear(list);const search=$('search').value.trim().toLowerCase();const rows=section==='bible'?books:surahs;
 const matches=rows.filter(x=>{const match=([x.name,x.arabicName||'',x.number||''].join(' ')).toLowerCase().indexOf(search)>=0;return match&&(section!=='bible'||filter==='all'||x.testament===filter);});
 matches.forEach(item=>{const card=btn('',()=>openItem(item),'book-card');const title=node('strong','',item.name);card.appendChild(title);if(section==='quran'){card.appendChild(node('div','arabic-name',item.arabicName));card.appendChild(node('small','',item.ayahCount+' ayahs'));}else{card.appendChild(node('small','',item.chapters+' chapters · '+item.testament));}list.appendChild(card);});
 if(!matches.length)list.appendChild(node('p','helper','No matches. Try another name.'));
}
function readingKey(){return current?(current.kind==='bible'?'b|'+current.item.name+'|'+current.chapter:'q|'+current.item.number):'';}
function readingName(key){
 if(key.indexOf('b|')===0){const parts=key.split('|');return parts[1]+' '+parts[2]+' (KJV)';}
 if(key.indexOf('q|')===0){const id=Number(key.slice(2));const s=surahs.find(x=>x.number===id);return s?s.name+' (Quran)':'Surah '+id;}
 return key;
}
async function openItem(item,chapter){clearNotice();const isBible=section==='bible';current={kind:section,item,chapter:isBible?(chapter||1):1};$('chapter').hidden=false;$('library').hidden=true;$('notes').hidden=true;$('saved').hidden=true;$('chapterTitle').textContent=item.name+(isBible?' '+current.chapter:'');$('chapterLabel').textContent=isBible?'KING JAMES VERSION':'QURAN · ARABIC';$('chapterMeta').textContent=isBible?'King James Version · Chapter '+current.chapter:item.arabicName+' · '+item.ayahCount+' ayahs';
 $('chapterChoice').hidden=!isBible;$('chapterChoiceLabel').hidden=!isBible;
 const select=$('chapterChoice');clear(select);if(isBible){for(let i=1;i<=item.chapters;i++){let opt=node('option','',String(i));opt.value=String(i);if(i===current.chapter)opt.selected=true;select.appendChild(opt);}}
 $('verses').classList.toggle('arabic',!isBible);clear($('verses'));
 $('verses').appendChild(node('p','helper','Opening reading…'));
 let documentData;
 try {documentData=isBible?(currentBook && currentBook.book===item.name?currentBook:await json('../scripture/kjv/'+encodeURIComponent(item.file))):await json('../quran/surahs/'+item.number+'.json');
  if(isBible)currentBook=documentData;
  clear($('verses'));
  const verses=isBible?documentData.chapters[current.chapter-1].verses.map(v=>v.text):documentData.ayahs;
  if(!Array.isArray(verses)||verses.length===0)throw new Error('Empty chapter');
  if(!isBible && item.number!==1 && item.number!==9){
      const basmala=node('p','verse','بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ');
      basmala.style.textAlign='center';
      $('verses').appendChild(basmala);
  }
  verses.forEach((line,i)=>{const p=node('p','verse');const sup=node('sup','',String(i+1));p.appendChild(sup);p.appendChild(document.createTextNode(line));$('verses').appendChild(p);});
  const bookmarks=read(keys.saved,[]);$('bookmark').textContent=bookmarks.indexOf(readingKey())>=0?'★ Saved':'☆ Save';
  $('verses').style.setProperty('--script',size+'px');
  const rnotes=read(keys.readings,{});$('readerNote').value=rnotes[readingKey()]||'';
  const isFirst=isBible?(books.indexOf(item)===0&&current.chapter===1):item.number===1;
  const isLast=isBible?(books.indexOf(item)===books.length-1&&current.chapter===item.chapters):item.number===114;
  $('previous').disabled=isFirst;$('next').disabled=isLast;
 }catch(e){clear($('verses'));$('verses').appendChild(node('p','helper',isBible?'This Bible book is not bundled in this APK. Install a build that passes the complete-KJV content check.':'This surah could not be opened. Reinstall the complete package.'));notice('Reading content unavailable.');}
 window.scrollTo(0,0);
}
function navigate(delta){if(!current)return;const old=current;if(old.kind==='bible'){let i=books.indexOf(old.item),c=old.chapter+delta;if(c<1){if(i===0)return;openItem(books[i-1],books[i-1].chapters);}else if(c>old.item.chapters){if(i>=books.length-1)return;openItem(books[i+1],1);}else openItem(old.item,c);}else{let i=old.item.number+delta;if(i>0&&i<=114)openItem(surahs[i-1]);}}
function renderSaved(){const list=$('savedList');clear(list);const saved=read(keys.saved,[]);saved.forEach(key=>{const c=btn(readingName(key),()=>{if(key.indexOf('b|')===0){const arr=key.split('|');const item=books.find(x=>x.name===arr[1]);if(item){section='bible';openItem(item,Number(arr[2]));}}else{const item=surahs.find(x=>x.number===Number(key.slice(2)));if(item){section='quran';openItem(item);}}},'book-card');list.appendChild(c);});if(!saved.length)list.appendChild(node('p','helper','No saved readings yet. Open a chapter or surah and tap Save.'));}
function showNoteList(){$('noteEditor').hidden=true;$('noteList').hidden=false;const search=$('noteSearch').value.toLowerCase();const entries=read(keys.notes,[]).slice().sort((a,b)=>b.updated-a.updated);clear($('noteList'));entries.filter(v=>(v.title+' '+v.body).toLowerCase().indexOf(search)>=0).forEach(entry=>{const el=btn('',()=>editNote(entry.id),'book-card');el.appendChild(node('strong','',entry.title||'Untitled note'));el.appendChild(node('small','',new Date(entry.updated).toLocaleDateString()+' · '+entry.body.slice(0,75)));$('noteList').appendChild(el);});if(!$('noteList').childNodes.length)$('noteList').appendChild(node('p','helper','Your notes will appear here.'));}
function editNote(id){noteId=id;const old=read(keys.notes,[]).find(n=>n.id===id);$('noteTitle').value=old?old.title:'';$('noteBody').value=old?old.body:'';$('noteDelete').hidden=!old;$('noteEditor').hidden=false;$('noteList').hidden=true;$('noteTitle').focus();window.scrollTo(0,0);}
function saveNote(){const notes=read(keys.notes,[]);const title=$('noteTitle').value.trim(),body=$('noteBody').value.trim();if(!title&&!body){notice('Write a title or note before saving.');return;}const updated=Date.now();const record={id:noteId||'n'+updated+'-'+Math.floor(Math.random()*100000),title:title||'Untitled note',body,updated};const index=notes.findIndex(n=>n.id===record.id);if(index<0)notes.push(record);else notes[index]=record;if(write(keys.notes,notes)){noteId=null;clearNotice();showNoteList();}}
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
// Bring forward saved notes from the earlier selected-passage KJV reader.
function migrateSelectedBibleNotes(){
 const marker='shorts-reading-v2-migration';
 try{if(localStorage.getItem(marker))return;
  const lookup={ps23:'Psalms|23',ps121:'Psalms|121',gen1:'Genesis|1',john3:'John|3',prov3:'Proverbs|3',matt6:'Matthew|6',phil4:'Philippians|4',josh1:'Joshua|1',rom8:'Romans|8',isa40:'Isaiah|40',mic6:'Micah|6',mark12:'Mark|12'};
  const notes=read(keys.readings,{}),saved=read(keys.saved,[]);
  const previous=read('shorts-bible-bookmarks',[]);
  Object.keys(lookup).forEach(id=>{
   const key='b|'+lookup[id];
   const old=read('shorts-bible-note-'+id,'');
   if(old && !notes[key])notes[key]=old;
   if(Array.isArray(previous)&&previous.indexOf(id)>=0&&saved.indexOf(key)<0)saved.push(key);
  });
  if(write(keys.readings,notes)&&write(keys.saved,saved))localStorage.setItem(marker,'1');
 }catch(e){}
}
// Local backups: documents contain only reading notes/bookmarks, never Vault credentials or files.
const backupKeys={saved:keys.saved,readings:keys.readings,notes:keys.notes};
function validNote(note){return note && typeof note==='object' && typeof note.id==='string' && note.id.length<=120 && typeof note.body==='string' && note.body.length<=50000 && typeof note.title==='string' && note.title.length<=120 && Number.isFinite(note.updated);}
function validReadingNotes(obj){return obj && !Array.isArray(obj) && typeof obj==='object' && Object.entries(obj).length<=20000 && Object.entries(obj).every(([key,value])=>key.length<=160 && typeof value==='string' && value.length<=10000);}
window.ReaderBackup={
 exportData(){return {format:1,app:'Shorts Browser',saved:read(keys.saved,[]),readings:read(keys.readings,{}),notes:read(keys.notes,[]) };},
 restoreData(payload){
  try{
   if(typeof payload!=='string'||payload.length>2097152)return false;
   const incoming=JSON.parse(payload);
   if(!incoming||incoming.format!==1||incoming.app!=='Shorts Browser')return false;
   if(!Array.isArray(incoming.saved)||incoming.saved.length>5000||!incoming.saved.every(key=>typeof key==='string'&&key.length<=160&&/^(b\|[^|]+\|[0-9]+|q\|[0-9]+)$/.test(key)))return false;
   if(!validReadingNotes(incoming.readings))return false;
   if(!Array.isArray(incoming.notes)||incoming.notes.length>1000||!incoming.notes.every(validNote))return false;
   const saved=new Set(read(keys.saved,[]));incoming.saved.forEach(key=>saved.add(key));
   const readingNotes=Object.assign(Object.create(null),incoming.readings,read(keys.readings,{})); // Keep existing chapter notes.
   const notes=read(keys.notes,[]).slice();
   incoming.notes.forEach(note=>{const i=notes.findIndex(existing=>existing.id===note.id);if(i<0)notes.push(note);else if(note.updated>notes[i].updated)notes[i]=note;});
   // Validate size before writing. Prior version of the user's data is retained in memory.
   const changes=[[keys.saved,Array.from(saved)],[keys.readings,readingNotes],[keys.notes,notes]];
   if(changes.some(([key,value])=>JSON.stringify(value).length>1048576))return false;
   const previous=changes.map(([key])=>localStorage.getItem(key));
   try{changes.forEach(([key,value])=>localStorage.setItem(key,JSON.stringify(value)));}
   catch(error){changes.forEach(([key],i)=>{if(previous[i]===null)localStorage.removeItem(key);else localStorage.setItem(key,previous[i]);});return false;}
   if(section==='notes')showNoteList();else if(section==='saved')renderSaved();
   notice('Reading notes restored.');return true;
  }catch(error){return false;}
 }
};
$('exportBackup').addEventListener('click',()=>{location.href='shorts://backup/export';});
$('importBackup').addEventListener('click',()=>{location.href='shorts://backup/import';});

// Load indexes only: never parse the entire KJV/Quran corpus into RAM at once.
Promise.all([json('../scripture/kjv/books.json'),json('../quran/index.json')]).then(data=>{books=data[0];surahs=data[1];migrateSelectedBibleNotes();let target=location.hash.replace('#','');if(['bible','quran','notes','saved'].indexOf(target)<0)target='bible';show(target);}).catch(e=>{notice('Reading library unavailable. Check the installed app files.');});
})();
