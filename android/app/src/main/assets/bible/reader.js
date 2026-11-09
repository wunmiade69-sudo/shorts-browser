(() => {
  'use strict';
  // Accurate, selected public-domain King James Version (KJV) readings.
  // This offline library is intentionally labeled "selected passages", not the full Bible.
  const passages = [
    {id:'ps23',title:'Psalm 23',category:'Peace & Guidance',verses:[
      'The LORD is my shepherd; I shall not want.',
      'He maketh me to lie down in green pastures: he leadeth me beside the still waters.',
      'He restoreth my soul: he leadeth me in the paths of righteousness for his name\'s sake.',
      'Yea, though I walk through the valley of the shadow of death, I will fear no evil: for thou art with me; thy rod and thy staff they comfort me.',
      'Thou preparest a table before me in the presence of mine enemies: thou anointest my head with oil; my cup runneth over.',
      'Surely goodness and mercy shall follow me all the days of my life: and I will dwell in the house of the LORD for ever.']},
    {id:'ps121',title:'Psalm 121',category:'Help & Protection',verses:[
      'I will lift up mine eyes unto the hills, from whence cometh my help.',
      'My help cometh from the LORD, which made heaven and earth.',
      'He will not suffer thy foot to be moved: he that keepeth thee will not slumber.',
      'Behold, he that keepeth Israel shall neither slumber nor sleep.',
      'The LORD is thy keeper: the LORD is thy shade upon thy right hand.',
      'The sun shall not smite thee by day, nor the moon by night.',
      'The LORD shall preserve thee from all evil: he shall preserve thy soul.',
      'The LORD shall preserve thy going out and thy coming in from this time forth, and even for evermore.']},
    {id:'gen1',title:'Genesis 1:1–5',category:'Creation',verses:[
      'In the beginning God created the heaven and the earth.',
      'And the earth was without form, and void; and darkness was upon the face of the deep. And the Spirit of God moved upon the face of the waters.',
      'And God said, Let there be light: and there was light.',
      'And God saw the light, that it was good: and God divided the light from the darkness.',
      'And God called the light Day, and the darkness he called Night. And the evening and the morning were the first day.']},
    {id:'john3',title:'John 3:16–17',category:'Faith & Love',start:16,verses:[
      'For God so loved the world, that he gave his only begotten Son, that whosoever believeth in him should not perish, but have everlasting life.',
      'For God sent not his Son into the world to condemn the world; but that the world through him might be saved.']},
    {id:'prov3',title:'Proverbs 3:5–6',category:'Trust',start:5,verses:[
      'Trust in the LORD with all thine heart; and lean not unto thine own understanding.',
      'In all thy ways acknowledge him, and he shall direct thy paths.']},
    {id:'matt6',title:'Matthew 6:9–13',category:'Prayer',start:9,verses:[
      'After this manner therefore pray ye: Our Father which art in heaven, Hallowed be thy name.',
      'Thy kingdom come. Thy will be done in earth, as it is in heaven.',
      'Give us this day our daily bread.',
      'And forgive us our debts, as we forgive our debtors.',
      'And lead us not into temptation, but deliver us from evil: For thine is the kingdom, and the power, and the glory, for ever. Amen.']},
    {id:'phil4',title:'Philippians 4:6–7',category:'Peace of Mind',start:6,verses:[
      'Be careful for nothing; but in every thing by prayer and supplication with thanksgiving let your requests be made known unto God.',
      'And the peace of God, which passeth all understanding, shall keep your hearts and minds through Christ Jesus.']},
    {id:'josh1',title:'Joshua 1:9',category:'Courage',start:9,verses:[
      'Have not I commanded thee? Be strong and of a good courage; be not afraid, neither be thou dismayed: for the LORD thy God is with thee whithersoever thou goest.']},
    {id:'rom8',title:'Romans 8:28',category:'Hope',start:28,verses:[
      'And we know that all things work together for good to them that love God, to them who are the called according to his purpose.']},
    {id:'isa40',title:'Isaiah 40:31',category:'Renewal',start:31,verses:[
      'But they that wait upon the LORD shall renew their strength; they shall mount up with wings as eagles; they shall run, and not be weary; and they shall walk, and not faint.']},
    {id:'mic6',title:'Micah 6:8',category:'Justice & Mercy',start:8,verses:[
      'He hath shewed thee, O man, what is good; and what doth the LORD require of thee, but to do justly, and to love mercy, and to walk humbly with thy God?']},
    {id:'mark12',title:'Mark 12:30–31',category:'Love & Kindness',start:30,verses:[
      'And thou shalt love the Lord thy God with all thy heart, and with all thy soul, and with all thy mind, and with all thy strength: this is the first commandment.',
      'And the second is like, namely this, Thou shalt love thy neighbour as thyself. There is none other commandment greater than these.']},
  ];
  const plan=['gen1','ps23','prov3','matt6','john3','phil4','rom8'];
  const byId=id=>passages.find(p=>p.id===id);
  const $=id=>document.getElementById(id);
  const store={read:(key,fallback)=>{try{return JSON.parse(localStorage.getItem('shorts-bible-'+key))??fallback;}catch(_){return fallback;}},write:(key,value)=>{try{localStorage.setItem('shorts-bible-'+key,JSON.stringify(value));return true;}catch(_){return false;}}};
  const saved=()=>store.read('bookmarks',[]).filter(id=>byId(id));
  let current=null;
  function el(tag,text,cl){const node=document.createElement(tag);if(text!==undefined)node.textContent=text;if(cl)node.className=cl;return node;}
  function makeCard(p){const card=el('article',undefined,'card');card.append(el('div',p.category,'category'),el('h3',p.title));card.append(el('p',p.verses[0],'excerpt'));
    const button=el('button','Open reading','outline');button.type='button';button.addEventListener('click',()=>open(p.id));card.append(button);return card;}
  function cards(list,target){target.replaceChildren();if(!list.length){target.append(el('p','No readings found. Try another word.','muted'));return;}list.forEach(p=>target.append(makeCard(p)));}
  function daily(){const p=passages[Math.floor(Date.now()/86400000)%passages.length];const content=$('daily');content.replaceChildren();content.append(el('p','TODAY’S READING','eyebrow'),el('h2','A moment in Scripture'),el('p','“'+p.verses[0]+'”','scripture'),el('p',p.title+' · King James Version','citation'));
    const button=el('button','Read passage →','primary');button.addEventListener('click',()=>open(p.id));content.append(button);}
  function toggleSaved(){const keep=new Set(saved());if(keep.has(current))keep.delete(current);else keep.add(current);store.write('bookmarks',[...keep]);updateBookmark();}
  function updateBookmark(){$('bookmarkButton').textContent=saved().includes(current)?'★ Saved':'☆ Save passage';}
  function open(id){const p=byId(id);if(!p)return;current=id;$('readerTitle').textContent=p.title;$('readerSub').textContent=p.category+' · King James Version';updateBookmark();
    $('verses').replaceChildren();p.verses.forEach((line,index)=>{const paragraph=el('p',undefined,'verse'),number=el('sup',String((p.start||1)+index));paragraph.append(number,document.createTextNode(line));$('verses').append(paragraph);});
    $('reflection').value=store.read('note-'+id,'');$('noteStatus').textContent='';$('libraryScreen').hidden=true;$('readerScreen').hidden=false;window.scrollTo(0,0);}
  function home(){current=null;$('readerScreen').hidden=true;$('libraryScreen').hidden=false;renderView('readings');window.scrollTo(0,0);}
  function renderView(view){['readings','bookmarks','plan'].forEach(name=>{const visible=view===name;$(name+'View').hidden=!visible;document.querySelector('[data-view="'+name+'"]').setAttribute('aria-selected',String(visible));});
    if(view==='bookmarks'){cards(saved().map(byId),$('savedCards'));if(!saved().length)$('savedCards').replaceChildren(el('p','Saved passages will appear here.','muted'));}
    if(view==='plan')renderPlan();}
  function renderPlan(){let done=store.read('plan',[]);if(!Array.isArray(done))done=[];done=done.filter(id=>plan.includes(id));$('planBar').style.width=Math.round(done.length/plan.length*100)+'%';$('planCount').textContent=done.length+' of 7 readings completed';$('planCards').replaceChildren();
    plan.forEach((id,index)=>{const passage=byId(id),row=el('div',undefined,'plan-item'),text=el('div');text.append(el('b','Day '+(index+1)+' · '+passage.title),el('small',done.includes(id)?'Completed ✓':passage.category));
      const controls=el('div',undefined,'bar'),read=el('button','Read','outline'),toggle=el('button',done.includes(id)?'✓ Done':'Mark done','outline');read.addEventListener('click',()=>open(id));toggle.addEventListener('click',()=>{
        const next=new Set(store.read('plan',[]));if(next.has(id))next.delete(id);else next.add(id);store.write('plan',[...next]);renderPlan();});controls.append(read,toggle);row.append(text,controls);$('planCards').append(row);});}
  $('search').addEventListener('input',e=>{const q=e.target.value.trim().toLowerCase();cards(passages.filter(p=>(p.title+' '+p.category+' '+p.verses.join(' ')).toLowerCase().includes(q)),$('passageCards'));});
  document.querySelectorAll('[data-view]').forEach(button=>button.addEventListener('click',()=>renderView(button.dataset.view)));
  $('backButton').addEventListener('click',home);
  $('backButtonBottom').addEventListener('click',home);
  $('bookmarkButton').addEventListener('click',toggleSaved);
  let scriptureSize=Number(store.read('fontSize',19));
  if (!Number.isFinite(scriptureSize)) scriptureSize=19;
  scriptureSize=Math.max(16,Math.min(26,scriptureSize));
  function updateSize(){document.documentElement.style.setProperty('--scripture-size',scriptureSize+'px');store.write('fontSize',scriptureSize);}
  $('fontMinus').addEventListener('click',()=>{scriptureSize=Math.max(16,scriptureSize-1);updateSize();});
  $('fontPlus').addEventListener('click',()=>{scriptureSize=Math.min(26,scriptureSize+1);updateSize();});
  updateSize();
  $('saveNote').addEventListener('click',()=>{$('noteStatus').textContent=store.write('note-'+current,$('reflection').value.slice(0,6000))?'Note saved on this device':'Unable to save note';});
  daily();cards(passages,$('passageCards'));
})();
