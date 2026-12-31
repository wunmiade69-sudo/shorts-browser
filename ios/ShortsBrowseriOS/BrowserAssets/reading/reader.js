(() => {
'use strict';
const $ = id => document.getElementById(id);
const keys = {
 books:'shorts-reading-v2-books', saved:'shorts-reading-v2-saved',
 readings:'shorts-reading-v2-notes', notes:'shorts-reading-v2-notepad', size:'shorts-reading-v2-size',
 csHymns:'shorts-reading-v1-cs-offline-hymns', customEnglish:'shorts-reading-v1-custom-english-hymns', customYoruba:'shorts-reading-v1-custom-yoruba-hymns',
 lastRead:'shorts-reading-v1-last-read', highlights:'shorts-reading-v1-verse-highlights', theme:'shorts-reading-v1-theme'
};
const read = (key, fallback) => { try { const data = JSON.parse(localStorage.getItem(key)); return data === null ? fallback : data; } catch (e) { return fallback; } };
const write = (key, value) => { try { localStorage.setItem(key, JSON.stringify(value)); return true; } catch (e) { notice('Not enough space to save. Free some phone storage and try again.'); return false; } };
const sections = ['bible','quran','hymns-cs','hymns-en','hymns-yo','notes','saved'];
const bibleSectionInfo = {
 'Law':{testament:'Old Testament',note:'Creation, covenant and the journey to the promised land'},
 'History':{testament:'Old Testament',note:'Israel’s story from conquest to exile and return'},
 'Poetry & Wisdom':{testament:'Old Testament',note:'Worship, suffering, love and wise living'},
 'Major Prophets':{testament:'Old Testament',note:'The long prophetic books of judgment and hope'},
 'Minor Prophets':{testament:'Old Testament',note:'Twelve shorter prophetic books of repentance and promise'},
 'Gospels':{testament:'New Testament',note:'The life, teaching, death and resurrection of Jesus'},
 'Church History':{testament:'New Testament',note:'The Spirit’s work in the early church'},
 'Pauline Epistles':{testament:'New Testament',note:'Letters of Paul to churches and leaders'},
 'General Epistles':{testament:'New Testament',note:'Letters to the wider church'},
 'Prophecy':{testament:'New Testament',note:'The vision of Christ’s return and the new creation'}
};
let books=[], surahs=[], englishHymns=[], yorubaHymns=[], csClassicsHymns=[], csOfflineHymns=[];
let englishCategories=[], yorubaCategories=[], csCategories=[];
let section='home', faithGroup='', filter='all', current=null, currentBook=null, noteId=null;
let lastHymnSection='hymns-en';
let size=Math.max(16,Math.min(30,Number(read(keys.size,20))||20));
function notice(message){const el=$('status');el.hidden=false;el.textContent=message;}
function clearNotice(){$('status').hidden=true;$('status').textContent='';}
function applyReaderTheme(theme, persist=true){
 const chosen=theme==='light'?'light':'dark';document.documentElement.dataset.theme=chosen;
 const button=$('readingThemeToggle');if(button){button.textContent=chosen==='dark'?'☼ Day mode':'☾ Night mode';button.setAttribute('aria-pressed',chosen==='light'?'true':'false');button.setAttribute('aria-label',chosen==='dark'?'Switch to light reader theme':'Switch to dark reader theme');}
 if(persist){try{localStorage.setItem(keys.theme,chosen);}catch(_){}}
}
function saveLastRead(){
 if(!current)return;const key=readingKey();if(!key)return;
 let title='';if(current.kind==='bible')title=current.item.name+' '+current.chapter+' · KJV';
 else if(current.kind==='quran')title='Surah '+current.item.number+' · '+current.item.name;
 else title=itemTitle(current.item)+' · '+(current.kind==='hymns-en'?'English hymn':current.kind==='hymns-yo'?'Yoruba hymn':'C&S Classic');
 try{localStorage.setItem(keys.lastRead,JSON.stringify({key,title,updated:Date.now()}));}catch(_){}
 syncContinueCard();
}
function syncContinueCard(){
 const card=$('continueCard');if(!card)return;
 const last=read(keys.lastRead,null);if(!last||typeof last.key!=='string'||!last.key){card.hidden=true;return;}
 $('continueTitle').textContent=last.title||readingName(last.key);$('continueMeta').textContent='Saved on this phone';card.hidden=false;
}
function clearLastRead(){try{localStorage.removeItem(keys.lastRead);}catch(_){}syncContinueCard();notice('Last-reading shortcut cleared. Your bookmarks and notes are unchanged.');}
function applyVerseSearch(){
 const input=$('verseSearch');if(!input)return;const query=input.value.trim().toLocaleLowerCase();const verses=Array.from($('verses').querySelectorAll('.verse'));let matches=0;
 verses.forEach(p=>{const match=!query||p.textContent.toLocaleLowerCase().includes(query);p.hidden=!match;if(match)matches++;});
 const hint=current&&current.kind.indexOf('hymns-')===0?'Tap a stanza to highlight it':'Tap a verse to highlight it';
 $('verseSearchCount').textContent=query?(matches?matches+' match'+(matches===1?'':'es'):'No matches in this reading'):hint;
}
function toggleVerseHighlight(p){
 if(!current||!p.dataset.verseIndex)return;const index=Number(p.dataset.verseIndex);if(!Number.isInteger(index)||index<1)return;
 const all=read(keys.highlights,{});const key=readingKey();const currentHighlights=Array.isArray(all[key])?all[key]:[];const at=currentHighlights.indexOf(index);
 if(at>=0)currentHighlights.splice(at,1);else currentHighlights.push(index);
 if(currentHighlights.length)all[key]=currentHighlights;else delete all[key];
 if(write(keys.highlights,all)){const active=currentHighlights.includes(index);p.classList.toggle('verse-highlighted',active);p.setAttribute('aria-pressed',active?'true':'false');}
}
function restoreVerseHighlights(){
 const all=read(keys.highlights,{}),saved=Array.isArray(all[readingKey()])?all[readingKey()]:[];
 $('verses').querySelectorAll('.verse[data-verse-index]').forEach(p=>{const active=saved.includes(Number(p.dataset.verseIndex));p.classList.toggle('verse-highlighted',active);p.setAttribute('aria-pressed',active?'true':'false');});
}
function node(tag,cls,text){const el=document.createElement(tag);if(cls)el.className=cls;if(text!==undefined)el.textContent=String(text);return el;}
function clear(element){while(element.firstChild)element.removeChild(element.firstChild);}
function btn(label,action,css){const b=node('button',css,label);b.type='button';b.addEventListener('click',action);return b;}
async function json(path){const response=await fetch(path,{cache:'force-cache'});if(!response.ok)throw new Error('Resource unavailable: '+path);return response.json();}
function isCollection(name){return ['bible','quran','hymns-en','hymns-yo'].includes(name);}
function customHymns(key){const value=read(key,[]);return Array.isArray(value)?value:[];}
function hideReaderViews(){
 $('library').hidden=true;$('chapter').hidden=true;$('notes').hidden=true;$('saved').hidden=true;$('csHymns').hidden=true;
}
function showFaithHome(){
 section='home';faithGroup='';current=null;clearNotice();syncContinueCard();$('faithHome').hidden=false;$('faithBar').hidden=true;$('tabs').hidden=true;$('hymnTabs').hidden=true;hideReaderViews();window.scrollTo(0,0);
}
function openFaith(group,target){
 faithGroup=group==='muslim'?'muslim':'christian';
 $('faithHome').hidden=true;$('faithBar').hidden=false;$('tabs').hidden=false;
 $('faithTitle').textContent=faithGroup==='christian'?'Christian Section':'Muslim Section';
 $('faithEyebrow').textContent=faithGroup==='christian'?'CHRISTIAN LIBRARY':'MUSLIM LIBRARY';
 document.querySelectorAll('.tabs button').forEach(b=>{b.hidden=!(b.dataset.faith==='both'||b.dataset.faith===faithGroup);});
 show(target||(faithGroup==='christian'?'bible':'quran'));
}
function show(sectionName){
 if(sectionName==='hymns')sectionName=lastHymnSection||'hymns-en';
 if(sectionName==='quran')faithGroup='muslim';
 else if(['bible','hymns-cs','hymns-en','hymns-yo','notes'].includes(sectionName))faithGroup='christian';
 else if(sectionName==='saved'&&!faithGroup)faithGroup='christian';
 section=sections.includes(sectionName)?sectionName:'bible'; current=null; clearNotice();
 if(section.indexOf('hymns-')===0)lastHymnSection=section;
 $('faithHome').hidden=true;$('faithBar').hidden=false;$('tabs').hidden=false;
 $('faithTitle').textContent=faithGroup==='muslim'?'Muslim Section':'Christian Section';
 $('faithEyebrow').textContent=faithGroup==='muslim'?'MUSLIM LIBRARY':'CHRISTIAN LIBRARY';
 const primary=section.indexOf('hymns-')===0?'hymns':section;
 document.querySelectorAll('.tabs button').forEach(b=>{b.hidden=!(b.dataset.faith==='both'||b.dataset.faith===faithGroup);const active=b.dataset.primary===primary;b.classList.toggle('selected',active);b.setAttribute('aria-current',active?'page':'false');});
 const hymnOpen=section.indexOf('hymns-')===0;$('hymnTabs').hidden=!hymnOpen;
 document.querySelectorAll('#hymnTabs button').forEach(b=>{const active=b.dataset.hymn===section;b.classList.toggle('selected',active);b.setAttribute('aria-current',active?'page':'false');});
 $('library').hidden=!isCollection(section); $('chapter').hidden=true; $('notes').hidden=section!=='notes'; $('saved').hidden=section!=='saved'; $('csHymns').hidden=section!=='hymns-cs'; $('hymnPackToolbar').hidden=!(section==='hymns-en'||section==='hymns-yo');
 if(isCollection(section)){
  syncHymnPackToolbar();
  filter='all';$('search').value='';$('testamentFilters').hidden=section!=='bible';$('hymnFilters').hidden=!(section==='hymns-en'||section==='hymns-yo');
  const data=collectionData(section);
  $('libraryTitle').textContent=data.title;$('libraryCount').textContent=data.count;$('collectionTag').textContent=data.tag;
  $('libraryHelp').textContent=data.help;$('search').placeholder=data.search;
  renderHymnFilters();
  renderLibrary();
 } else if(section==='notes'){showNoteList();} else if(section==='saved'){renderSaved();} else if(section==='hymns-cs'){renderCSHymns();} else {syncHymnPackToolbar();}
 window.scrollTo(0,0);
}
function collectionData(kind){
 if(kind==='bible')return {title:'Bible books',count:'66 books',tag:'KING JAMES VERSION',help:'Complete King James Version · 66 books · 1,189 chapters · 31,102 verses, grouped in ten canonical sections.',search:'Search books by name or section'};
 if(kind==='quran')return {title:'Quran surahs',count:'114 surahs',tag:'QURAN · ARABIC',help:'Complete Arabic text · 114 surahs · 6,236 ayahs. No translation is included in this edition.',search:'Search surahs'};
 if(kind==='hymns-en'){const n=englishHymns.length+customHymns(keys.customEnglish).length;return {title:'English hymns',count:n+' hymns · offline',tag:'CHRISTIAN HYMNBOOK · ENGLISH',help:'50 curated public-domain hymns with full stanzas, refrains, tunes, themes and sources. Imported hymns appear alongside them and everything works offline.',search:'Search titles, authors, themes or lyrics'};}
 if(kind==='hymns-yo'){const n=yorubaHymns.length+customHymns(keys.customYoruba).length;return {title:'Yoruba hymns',count:n+' hymns · offline',tag:'ÌWÉ ORIN ÌYÌN · YORÙBÁ',help:'16 authentic Yoruba hymns from the CMS Iwe Orin Mimo tradition, grouped by theme. They work offline, and you can import an authorized Yoruba hymn pack.',search:'Search titles, themes or lyrics'};}
 if(kind==='hymns-cs'){const n=csClassicsHymns.length+customHymns(keys.csHymns).length;return {title:'C&S Classics',count:n+' hymns · offline',tag:'C&S CLASSICS · PUBLIC DOMAIN',help:'11 public-domain hymns historically used in C&S worship, with C&S numbers and original source data. Download the pack or import additional hymns you have permission to store.',search:'Search titles, hymn numbers or lyrics'};}
 return {title:'Unknown',count:'0',tag:'',help:'',search:''};
}
function categoryOf(item){return item&&typeof item.category==='string'&&item.category.trim()?item.category.trim():'Other';}
function hymnCategoryList(kind,rows){
 const base=(kind==='hymns-en'?englishCategories:yorubaCategories)||[];
 const out=[];
 base.forEach(name=>{if(rows.some(h=>categoryOf(h)===name)&&!out.includes(name))out.push(name);});
 rows.forEach(h=>{const name=categoryOf(h);if(!out.includes(name))out.push(name);});
 return out;
}
function renderHymnFilters(){
 const bar=$('hymnFilters');clear(bar);
 if(section!=='hymns-en'&&section!=='hymns-yo'){bar.hidden=true;return;}
 const rows=collectionItems(section);const cats=hymnCategoryList(section,rows);
 bar.hidden=false;
 const all=btn('All hymns',()=>setCollectionFilter('all'),'active');all.dataset.category='all';bar.appendChild(all);
 cats.forEach(name=>{const chip=btn(name,()=>setCollectionFilter(name),'');chip.dataset.category=name;bar.appendChild(chip);});
}
function setCollectionFilter(value){filter=value||'all';syncFilterStates();renderLibrary();}
function syncFilterStates(){
 if(section==='bible')document.querySelectorAll('#testamentFilters button').forEach(b=>b.classList.toggle('active',(b.dataset.group||'all')===(filter||'all')));
 else if(section==='hymns-en'||section==='hymns-yo')document.querySelectorAll('#hymnFilters button').forEach(b=>b.classList.toggle('active',(b.dataset.category||'all')===(filter||'all')));
}
function collectionItems(kind){return kind==='bible'?books:kind==='quran'?surahs:kind==='hymns-en'?englishHymns.concat(customHymns(keys.customEnglish)):kind==='hymns-yo'?yorubaHymns.concat(customHymns(keys.customYoruba)):kind==='hymns-cs'?csClassicsHymns.concat(customHymns(keys.csHymns)):[];}
function itemTitle(item){return item.title||item.name||'Untitled';}
function renderBookCard(item){
 const card=btn('',()=>openItem(item,1),'book-card bible-card');
 card.appendChild(node('span','card-kicker',item.testament==='Old Testament'?'Old Testament':'New Testament'));
 card.appendChild(node('strong','',item.name));
 card.appendChild(node('small','',item.chapters+' chapters'));
 return card;
}
function renderHymnCard(item){
 const card=btn('',()=>openItem(item,1),'book-card hymn-card');
 const top=node('div','hymn-card-top');
 if(/^\d+$/.test(String(item.id)))top.appendChild(node('span','hymn-number',String(item.id).padStart(2,'0')));
 if(item.category)top.appendChild(node('span','hymn-category',item.category));
 if(top.childNodes.length)card.appendChild(top);
 card.appendChild(node('strong','',itemTitle(item)));
 card.appendChild(node('small','card-author',item.author||'Hymn'));
 const meta=[];
 if(Array.isArray(item.stanzas)&&item.stanzas.length)meta.push(item.stanzas.length+' stanza'+(item.stanzas.length===1?'':'s'));
 if(item.refrain)meta.push('refrain');
 if(item.tune)meta.push(item.tune);
 if(meta.length)card.appendChild(node('small','hymn-card-meta',meta.join(' · ')));
 card.appendChild(node('span','offline-ready','✓ Available offline'));
 return card;
}
function renderLibrary(){
 const list=$('items');clear(list);const search=$('search').value.trim().toLowerCase();const rows=collectionItems(section);
 if(section==='bible'){
  list.className='shelf-list';
  const matches=rows.filter(x=>{
   const text=[x.name||'',x.testament||'',x.section||''].join(' ').toLowerCase();
   return text.indexOf(search)>=0&&(filter==='all'||x.testament===filter);
  });
  const groups=[];
  matches.forEach(item=>{
   const name=item.section||'Bible';
   let group=groups.find(g=>g.name===name);
   if(!group){group={name,items:[]};groups.push(group);}
   group.items.push(item);
  });
  groups.forEach(group=>{
   const info=bibleSectionInfo[group.name]||{};
   const wrap=node('section','shelf-group');wrap.dataset.section=group.name;wrap.setAttribute('aria-label',group.name+' books');
   const head=node('div','shelf-head');
   const titles=node('div','shelf-titles');titles.appendChild(node('h3','',group.name));if(info.note)titles.appendChild(node('p','shelf-note',info.note));
   head.appendChild(titles);
   const count=group.items.length;head.appendChild(node('span','shelf-count',count+(count===1?' book':' books')));
   wrap.appendChild(head);
   const grid=node('div','book-grid');group.items.forEach(item=>grid.appendChild(renderBookCard(item)));wrap.appendChild(grid);
   list.appendChild(wrap);
  });
  if(!matches.length)list.appendChild(node('p','helper','No Bible books match that search or filter.'));
 } else {
  list.className=section==='quran'?'book-grid surah-grid':'book-grid hymn-grid';
  const matches=rows.filter(x=>{
   if(section==='quran'){const text=[itemTitle(x),x.name||'',x.arabicName||'',x.number||''].join(' ').toLowerCase();return text.indexOf(search)>=0;}
   const text=[itemTitle(x),x.author||'',x.number||'',x.category||'',...(Array.isArray(x.topics)?x.topics:[]),x.tune||'',x.meter||'',x.refrain||'',...(Array.isArray(x.stanzas)?x.stanzas:[])].join(' ').toLowerCase();
   return text.indexOf(search)>=0&&(filter==='all'||categoryOf(x)===filter);
  });
  matches.forEach(item=>{
   if(section==='quran'){
    const card=btn('',()=>openItem(item,1),'book-card');
    card.appendChild(node('strong','',itemTitle(item)));
    card.appendChild(node('div','arabic-name',item.arabicName));
    card.appendChild(node('small','',item.ayahCount+' ayahs'));
    list.appendChild(card);
   } else list.appendChild(renderHymnCard(item));
  });
  if(!matches.length)list.appendChild(node('p','helper',section==='quran'?'No surahs match that search.':'No hymns match that search or theme.'));
 }
 syncFilterStates();
}
function readingKey(){
 if(!current)return '';
 if(current.kind==='bible')return 'b|'+current.item.name+'|'+current.chapter;
 if(current.kind==='quran')return 'q|'+current.item.number;
 if(current.kind==='hymns-en')return 'e|'+String(current.item.id);
 if(current.kind==='hymns-yo')return 'y|'+String(current.item.id);
 if(current.kind==='hymns-cs')return 'c|'+String(current.item.id);
 return '';
}
function readingName(key){
 if(key.indexOf('b|')===0){const parts=key.split('|');return parts[1]+' '+parts[2]+' (KJV)';}
 if(key.indexOf('q|')===0){const id=Number(key.slice(2));const s=surahs.find(x=>x.number===id);return s?s.name+' (Quran)':'Surah '+id;}
 if(key.indexOf('e|')===0){const h=collectionItems('hymns-en').find(x=>String(x.id)===key.slice(2));return h?h.title+' (English hymn)':'English hymn';}
 if(key.indexOf('y|')===0){const h=collectionItems('hymns-yo').find(x=>String(x.id)===key.slice(2));return h?h.title+' (Yoruba hymn)':'Yoruba hymn';}
 if(key.indexOf('c|')===0){const h=collectionItems('hymns-cs').find(x=>String(x.id)===key.slice(2));return h?h.title+' (C&S hymn)':'C&S hymn';}
 return key;
}
function renderHymnMeta(item){
 const box=$('hymnMeta');clear(box);
 const pills=node('div','hymn-meta-grid');let pillCount=0;
 const add=(label,value)=>{if(!value)return;const pill=node('span','hymn-meta-pill');pill.appendChild(node('b','',label));pill.appendChild(node('span','',String(value)));pills.appendChild(pill);pillCount++;};
 if(item.number)add('Number','#'+item.number);
 if(item.category)add('Theme',item.category);
 if(item.tune)add('Tune',item.tune);
 if(item.meter)add('Meter',item.meter);
 if(item.language&&item.language!=='English'&&item.language!=='Yoruba')add('Language',item.language);
 if(Array.isArray(item.topics)&&item.topics.length)add('Topics',item.topics.join(' · '));
 if(Array.isArray(item.scripture)&&item.scripture.length)add('Scripture',item.scripture.join(' · '));
 if(pillCount)box.appendChild(pills);
 if(item.source&&typeof item.source==='object'&&typeof item.source.url==='string'&&/^https:\/\//.test(item.source.url)){
  const line=node('p','hymn-source','Source: ');const link=node('a','',item.source.name||'Open source');link.href=item.source.url;link.target='_blank';link.rel='noopener noreferrer';line.appendChild(link);line.appendChild(document.createTextNode(' ↗'));box.appendChild(line);
 }
 if(typeof item.rights==='string'&&item.rights.trim())box.appendChild(node('p','hymn-rights',item.rights));
 box.hidden=!box.childNodes.length;
}
function addVerseNode(container,line,index,kindLabel){
 const p=node('p','verse'+(kindLabel==='hymn'?' hymn-stanza':''));
 const sup=node('sup','',String(index+1));p.appendChild(sup);p.appendChild(document.createTextNode(line));
 p.dataset.verseIndex=String(index+1);p.tabIndex=0;p.setAttribute('role','button');p.setAttribute('aria-pressed','false');
 p.setAttribute('aria-label',(kindLabel==='hymn'?'Stanza ':'Verse ')+(index+1)+'. Tap to highlight or unhighlight.');
 p.title=kindLabel==='hymn'?'Tap to highlight this stanza':'Tap to highlight this verse';
 p.style.animationDelay=(Math.min(index,18)*12)+'ms';
 p.addEventListener('click',()=>toggleVerseHighlight(p));
 p.addEventListener('keydown',event=>{if(event.key==='Enter'||event.key===' '){event.preventDefault();toggleVerseHighlight(p);}});
 container.appendChild(p);return p;
}
function renderHymnStanzas(item,lines){
 const container=$('verses');clear(container);
 if(typeof item.refrain==='string'&&item.refrain.trim()){
  const box=node('aside','hymn-refrain');box.setAttribute('aria-label','Refrain');
  box.appendChild(node('span','refrain-label','Refrain'));
  box.appendChild(node('p','refrain-text',item.refrain));
  container.appendChild(box);
 }
 lines.forEach((line,i)=>addVerseNode(container,line,i,'hymn'));
}
async function openItem(item,chapter){
 clearNotice();const kind=section,isBible=kind==='bible',isQuran=kind==='quran',isHymn=kind==='hymns-en'||kind==='hymns-yo'||kind==='hymns-cs';
 current={kind,item,chapter:isBible?(chapter||1):1};saveLastRead();$('verseSearch').value='';$('verseSearchCount').textContent=isHymn?'Tap a stanza to highlight it':'Tap a verse to highlight it';
 $('chapter').hidden=false;$('library').hidden=true;$('notes').hidden=true;$('saved').hidden=true;$('csHymns').hidden=true;$('hymnPackToolbar').hidden=true;
 $('chapterTitle').textContent=isBible?item.name+' '+current.chapter:itemTitle(item);
 $('chapterLabel').textContent=isBible?'KING JAMES VERSION':isQuran?'QURAN · ARABIC':kind==='hymns-en'?'ENGLISH HYMNBOOK':kind==='hymns-cs'?'C&S CLASSICS':'YORUBA HYMNBOOK';
 $('chapterMeta').textContent=isBible?'King James Version · '+(item.section?item.section+' · ':'')+'Chapter '+current.chapter+' of '+item.chapters:isQuran?item.arabicName+' · '+item.ayahCount+' ayahs · Arabic text':(item.author||item.number||'Hymn')+' · '+(kind==='hymns-en'?'English':kind==='hymns-cs'?(item.language||'C&S collection'):'Yoruba')+' · offline';
 $('chapterBack').textContent=isBible?'← All books':isQuran?'← Quran surahs':kind==='hymns-en'?'← English Hymns':kind==='hymns-yo'?'← Yoruba Hymns':'← C&S Classics';
 $('chapterChoice').hidden=!isBible;$('chapterChoiceLabel').hidden=!isBible;
 const select=$('chapterChoice');clear(select);
 if(isBible){for(let i=1;i<=item.chapters;i++){const opt=node('option','',String(i));opt.value=String(i);if(i===current.chapter)opt.selected=true;select.appendChild(opt);}}
 if(isHymn)renderHymnMeta(item);else{clear($('hymnMeta'));$('hymnMeta').hidden=true;}
 $('readerTip').textContent=isHymn?'Tip: tap a stanza to highlight it. Your highlights stay on this phone.':'Tip: tap a verse to highlight it. Your highlights stay on this phone.';
 $('noteContextHelp').textContent=isHymn?'Keep a note for this hymn or reading.':isBible?'Keep a note for this Bible chapter.':'Keep a note for this surah.';
 $('verses').classList.toggle('arabic',isQuran);$('verses').classList.toggle('hymn-verses',isHymn);clear($('verses'));
 $('verses').appendChild(node('p','helper','Opening reading…'));
 try{
  let documentData=null, verseLines=[];
  if(isBible){documentData=(currentBook&&currentBook.book===item.name)?currentBook:await json('../scripture/kjv/'+encodeURIComponent(item.file));currentBook=documentData;verseLines=documentData.chapters[current.chapter-1].verses.map(v=>v.text);}
  else if(isQuran){documentData=await json('../quran/surahs/'+item.number+'.json');verseLines=documentData.ayahs;}
  else verseLines=Array.isArray(item.stanzas)?item.stanzas:[];
  if(!Array.isArray(verseLines)||verseLines.length===0)throw new Error('Empty reading');
  if(isHymn){renderHymnStanzas(item,verseLines);}
  else{
   clear($('verses'));
   if(isQuran&&item.number!==1&&item.number!==9){const basmala=node('p','verse','بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ');basmala.style.textAlign='center';$('verses').appendChild(basmala);}
   verseLines.forEach((line,i)=>addVerseNode($('verses'),line,i,'verse'));
  }
  const bookmarks=read(keys.saved,[]);$('bookmark').textContent=bookmarks.indexOf(readingKey())>=0?'★ Saved':'☆ Save';
  $('verses').style.setProperty('--script',size+'px');restoreVerseHighlights();applyVerseSearch();
  const rnotes=read(keys.readings,{});$('readerNote').value=rnotes[readingKey()]||'';
  const rows=collectionItems(kind);const index=rows.indexOf(item);
  const isFirst=isBible?(index===0&&current.chapter===1):index===0;
  const isLast=isBible?(index===rows.length-1&&current.chapter===item.chapters):index===rows.length-1;
  $('previous').disabled=isFirst;$('next').disabled=isLast;
 }catch(e){clear($('verses'));$('hymnMeta').hidden=true;clear($('hymnMeta'));$('verses').appendChild(node('p','helper',isBible?'This Bible book is not bundled in this APK. Install a build that passes the complete-KJV content check.':isQuran?'This surah could not be opened. Reinstall the complete package.':'This hymn could not be opened. Reinstall the current app update.'));notice('Reading content unavailable.');}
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
 else if(key.indexOf('e|')===0){const item=collectionItems('hymns-en').find(x=>String(x.id)===key.slice(2));if(item){show('hymns-en');openItem(item,1);}}
 else if(key.indexOf('y|')===0){const item=collectionItems('hymns-yo').find(x=>String(x.id)===key.slice(2));if(item){show('hymns-yo');openItem(item,1);}}
 else if(key.indexOf('c|')===0){const item=collectionItems('hymns-cs').find(x=>String(x.id)===key.slice(2));if(item){show('hymns-cs');openItem(item,1);}}
}
function renderSaved(){
 const list=$('savedList');clear(list);const saved=read(keys.saved,[]);
 saved.forEach(key=>{const c=btn(readingName(key),()=>openSavedReading(key),'book-card');list.appendChild(c);});
 if(!saved.length)list.appendChild(node('p','helper','Open a chapter, surah or hymn and tap Save to keep it here.'));
}
function renderCSHymns(){
 const rows=collectionItems('hymns-cs');const search=$('csSearch').value.trim().toLowerCase();clear($('csOfflineList'));
 $('csCount').textContent=rows.length+' bundled';$('exportCsHymns').hidden=!customHymns(keys.csHymns).length;
 const matches=rows.filter(h=>[h.title,h.number||'',h.language||'',h.author||'',h.category||'',h.refrain||'',...(Array.isArray(h.stanzas)?h.stanzas:[])].join(' ').toLowerCase().includes(search));
 matches.forEach(h=>{const card=btn('',()=>openItem(h,1),'book-card hymn-card offline-hymn-card');
  const top=node('div','hymn-card-top');if(h.number)top.appendChild(node('span','hymn-number',h.number));if(h.category)top.appendChild(node('span','hymn-category',h.category));if(top.childNodes.length)card.appendChild(top);
  card.appendChild(node('strong','',h.title));
  card.appendChild(node('small','',[h.author,h.language,Array.isArray(h.stanzas)?h.stanzas.length+' stanzas':''].filter(Boolean).join(' · ')));
  card.appendChild(node('span','offline-ready','✓ Available offline'));$('csOfflineList').appendChild(card);});
 if(!matches.length)$('csOfflineList').appendChild(node('p','helper',rows.length?'No hymns match that search.':'No C&S hymns available.'));
}
function syncHymnPackToolbar(){
 if(!$('hymnPackToolbar'))return;
 const isYoruba=section==='hymns-yo',isEnglish=section==='hymns-en';
 $('hymnPackToolbar').hidden=!(isYoruba||isEnglish);
 if(isYoruba||isEnglish){
  const name=isYoruba?'Yoruba':'English';
  $('hymnPackTitle').textContent=name+' hymns · offline';
  $('hymnPackHelp').textContent=(isYoruba?'The Yoruba hymn texts bundled with the app':'The public-domain English hymn texts bundled with the app')+' are ready without internet. Download a copy to keep or move phones, export this collection, or import additional hymns you have permission to store.';
 }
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
document.querySelectorAll('.tabs button').forEach(b=>b.addEventListener('click',()=>{
 if(b.dataset.primary==='hymns'){show(section.indexOf('hymns-')===0?section:lastHymnSection);return;}
 show(b.dataset.tab);
}));
document.querySelectorAll('#hymnTabs button').forEach(b=>b.addEventListener('click',()=>show(b.dataset.tab)));
$('openChristian').addEventListener('click',()=>openFaith('christian'));
$('openMuslim').addEventListener('click',()=>openFaith('muslim'));
$('faithBack').addEventListener('click',showFaithHome);
$('csSearch').addEventListener('input',renderCSHymns);
$('downloadCsClassics').addEventListener('click',()=>{location.href='shorts://hymns/export?collection=cs';});
$('downloadAllHymns').addEventListener('click',()=>{location.href='shorts://hymns/export?collection=all';});
$('downloadAllHymnsCs').addEventListener('click',()=>{location.href='shorts://hymns/export?collection=all';});
$('importCsHymns').addEventListener('click',()=>{location.href='shorts://hymns/import';});
$('exportCsHymns').addEventListener('click',()=>{location.href='shorts://hymns/export?collection=cs';});
$('exportHymnPack').addEventListener('click',()=>{location.href='shorts://hymns/export?collection='+(section==='hymns-yo'?'yoruba':section==='hymns-cs'?'cs':'english');});
$('importHymnPack').addEventListener('click',()=>{location.href='shorts://hymns/import';});
$('search').addEventListener('input',renderLibrary);
$('verseSearch').addEventListener('input',applyVerseSearch);
$('readingThemeToggle').addEventListener('click',()=>applyReaderTheme(document.documentElement.dataset.theme==='dark'?'light':'dark'));
$('continueReading').addEventListener('click',()=>{const last=read(keys.lastRead,null);if(last&&last.key)openSavedReading(last.key);else syncContinueCard();});
$('clearContinueReading').addEventListener('click',clearLastRead);
document.querySelectorAll('#testamentFilters button').forEach(b=>b.addEventListener('click',()=>{filter=b.dataset.group;syncFilterStates();renderLibrary();}));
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
   if(!Array.isArray(incoming.saved)||incoming.saved.length>5000||!incoming.saved.every(key=>typeof key==='string'&&key.length<=160&&/^(b\|[^|]+\|[0-9]+|q\|[0-9]+|[eyc]\|[A-Za-z0-9_-]{1,80})$/.test(key)))return false;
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
// Offline hymn packs are imported only from a file chosen by the user. No C&S website is scraped.
const OFFLINE_PACK_APP='Shorts Browser Hymn Pack';
function localHymnStorage(collection){return collection==='cs'?keys.csHymns:collection==='english'?keys.customEnglish:keys.customYoruba;}
function builtinHymns(collection){return collection==='english'?englishHymns.concat(customHymns(keys.customEnglish)):collection==='yoruba'?yorubaHymns.concat(customHymns(keys.customYoruba)):collection==='cs'?csClassicsHymns.concat(customHymns(keys.csHymns)):customHymns(keys.csHymns);}
function normalizeImportedHymn(item,index){
 if(!item||typeof item!=='object'||Array.isArray(item))return null;
 const id=String(item.id===undefined?'':item.id).trim(),title=String(item.title||'').trim();
 if(!/^[A-Za-z0-9_-]{1,80}$/.test(id)||!title||title.length>180)return null;
 if(!Array.isArray(item.stanzas)||item.stanzas.length<1||item.stanzas.length>100)return null;
 const stanzas=item.stanzas.map(s=>typeof s==='string'?s.trim():'');
 if(stanzas.some(s=>!s||s.length>12000))return null;
 const language=String(item.language||'').trim();
 if(language&&!['English','Yoruba','Mixed','English and Yoruba','C&S','English/Yoruba'].includes(language))return null;
 if(item.refrain!==undefined&&item.refrain!==null&&(typeof item.refrain!=='string'||item.refrain.length>12000))return null;
 const text=(value,max)=>typeof value==='string'?value.trim().slice(0,max):'';
 const list=(value,maxItems,maxLength)=>Array.isArray(value)?value.filter(x=>typeof x==='string').slice(0,maxItems).map(x=>x.trim().slice(0,maxLength)).filter(Boolean):[];
 let source=null;
 if(item.source&&typeof item.source==='object'&&typeof item.source.url==='string'&&/^https:\/\//.test(item.source.url)&&item.source.url.length<=500)source={name:text(item.source.name,120)||'Source',url:item.source.url};
 return {id,title,number:text(item.number,80),language:language||'C&S',author:text(item.author,180),category:text(item.category,80),topics:list(item.topics,8,60),tune:text(item.tune,120),meter:text(item.meter,80),scripture:list(item.scripture,8,80),refrain:text(item.refrain,12000),stanzas,rights:text(item.rights,300),source};
}
window.ReaderOfflineHymns={
 exportPack(collection){
  if(!['cs','english','yoruba'].includes(collection))throw new Error('Unknown hymn collection');
  const hymns=builtinHymns(collection);
  return JSON.stringify({format:1,app:OFFLINE_PACK_APP,collection,language:collection==='yoruba'?'Yoruba':collection==='english'?'English':'Mixed',rightsNotice:'Use and share this pack only where you have permission to store and redistribute the included lyrics.',hymnCount:hymns.length,hymns});
 },
 exportAllPacks(){
  // One combined pack with every bundled collection so a user can download the whole library at once.
  const collections={};let hymnCount=0;
  ['english','yoruba','cs'].forEach(name=>{
   const hymns=builtinHymns(name);
   collections[name]={language:name==='yoruba'?'Yoruba':name==='english'?'English':'Mixed',hymnCount:hymns.length,hymns};
   hymnCount+=hymns.length;
  });
  return JSON.stringify({format:1,app:OFFLINE_PACK_APP,collection:'all',rightsNotice:'Use and share this pack only where you have permission to store and redistribute the included lyrics.',hymnCount,collections});
 },
 importPack(payload){
  try{
   if(typeof payload!=='string'||payload.length>2097152)return false;
   const incoming=JSON.parse(payload);
   if(!incoming||incoming.format!==1||incoming.app!==OFFLINE_PACK_APP)return false;
   if(incoming.collection==='all'){
    // Combined pack: split into per-collection packs and import each.
    if(!incoming.collections||typeof incoming.collections!=='object')return false;
    let imported=0;
    ['english','yoruba','cs'].forEach(name=>{
     const sub=incoming.collections[name];
     if(!sub||!Array.isArray(sub.hymns)||!sub.hymns.length)return;
     const subPack=JSON.stringify({format:1,app:OFFLINE_PACK_APP,collection:name,language:sub.language||'Mixed',hymns:sub.hymns});
     if(this.importPack(subPack))imported+=sub.hymns.length;
    });
    if(imported)notice(imported+' hymns imported across all collections.');
    return imported>0;
   }
   if(!['cs','english','yoruba'].includes(incoming.collection)||!Array.isArray(incoming.hymns)||incoming.hymns.length>1500)return false;
   const normalized=[],seen=new Set();let total=0;
   for(let i=0;i<incoming.hymns.length;i++){
    const h=normalizeImportedHymn(incoming.hymns[i],i);if(!h||seen.has(h.id))return false;seen.add(h.id);total+=JSON.stringify(h).length;if(total>1800000)return false;normalized.push(h);
   }
   if(!normalized.length)return false;
   const key=localHymnStorage(incoming.collection),existing=customHymns(key),merged=existing.slice();
   const bundled=incoming.collection==='english'?englishHymns:incoming.collection==='yoruba'?yorubaHymns:[];
   const bundledIds=new Set(bundled.map(h=>String(h.id)));
   const additions=normalized.filter(h=>!bundledIds.has(h.id));
   if(!additions.length){notice('Those bundled hymns are already available offline.');return true;}
   additions.forEach(h=>{const idx=merged.findIndex(old=>String(old.id)===h.id);if(idx<0)merged.push(h);else merged[idx]=h;});
   if(merged.length>2000||JSON.stringify(merged).length>2200000)return false;
   if(!write(key,merged))return false;
   if(incoming.collection==='cs')csOfflineHymns=merged;
   if(section==='hymns-cs'&&incoming.collection==='cs')renderCSHymns();
   if(section==='hymns-en'&&incoming.collection==='english'){renderHymnFilters();renderLibrary();}
   if(section==='hymns-yo'&&incoming.collection==='yoruba'){renderHymnFilters();renderLibrary();}
   notice(additions.length+' hymns imported. They are now available offline on this phone.');return true;
  }catch(error){return false;}
 }
};
// Load only small indexes, never the entire Bible or Quran into memory at once.
Promise.all([

 json('../scripture/kjv/books.json'),json('../quran/index.json'),
 json('hymns-en.json'),json('hymns-yo.json'),json('hymns-cs.json')
]).then(data=>{
 books=data[0];surahs=data[1];englishHymns=data[2].hymns;yorubaHymns=data[3].hymns;csClassicsHymns=data[4].hymns;csOfflineHymns=customHymns(keys.csHymns);
 englishCategories=Array.isArray(data[2].categories)?data[2].categories:[];yorubaCategories=Array.isArray(data[3].categories)?data[3].categories:[];csCategories=Array.isArray(data[4].categories)?data[4].categories:[];
 let savedTheme='dark';try{savedTheme=localStorage.getItem(keys.theme)==='light'?'light':'dark';}catch(_){}
 applyReaderTheme(savedTheme,false);
 migrateSelectedBibleNotes();syncContinueCard();let target=location.hash.replace('#','');if(target==='hymns')target=lastHymnSection;if(sections.includes(target))openFaith(target==='quran'?'muslim':'christian',target);else showFaithHome();syncHymnPackToolbar();
}).catch(e=>{notice('The reading library could not load. Reinstall the current app update.');});
})();
