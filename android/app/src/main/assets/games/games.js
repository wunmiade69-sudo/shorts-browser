/* Offline, local-only game screens. No fetch/XHR, trackers, sign-in or external assets. */
(() => {
  'use strict';
  const R = window.GameRules;
  const $ = id => document.getElementById(id);
  const KEY = 'shorts.arcade.v1.';
  const names = {snake:'Snake', puzzle:'2048', ttt:'Tic-Tac-Toe', memory:'Memory Match', chess:'Chess', checkers:'Checkers', connect:'Connect Four', sudoku:'Sudoku'};
  const descriptions = {snake:'ARCADE · SOLO',puzzle:'NUMBER PUZZLE · SOLO',ttt:'STRATEGY · VS COMPUTER',memory:'MEMORY · SOLO',chess:'STRATEGY · TWO PLAYERS',checkers:'CLASSIC · TWO PLAYERS',connect:'STRATEGY · SOLO OR FRIEND',sudoku:'NUMBER PUZZLE · SOLO'};
  const get = (name, fallback) => {try {const value=localStorage.getItem(KEY+name);return value===null?fallback:JSON.parse(value);}catch(_){return fallback;}};
  const set = (name, data) => {try{localStorage.setItem(KEY+name,JSON.stringify(data));}catch(_){notify('Unable to save progress: device storage is full or unavailable.');}};
  const safeNumber = name => Math.max(0,Number(get(name,0))||0);
  const make = (tag, className, text) => { const el=document.createElement(tag);if(className)el.className=className;if(text!==undefined)el.textContent=String(text);return el; };
  const button = (text, callback, style='control-button') => {const el=make('button',style,text);el.type='button';el.addEventListener('click',callback);return el;};
  const area=$('gameArea'),controls=$('gameControls'),message=$('gameMessage'),scores=$('scoreStrip'),options=$('gameOptions');
  let active=null,state=null,selected=null,finished=false,notificationTimer=null,clock=null,timeout=null,previous2048=null,tttSeries=null;
  const side = turn => turn==='w'?'White':'Black';
  function notify(text){const el=$('toast');el.textContent=text;el.hidden=false;clearTimeout(notificationTimer);notificationTimer=setTimeout(()=>el.hidden=true,2500);}
  function scoreCard(label,value){const card=make('div','score-card'),a=make('small','',label),b=make('strong','',value);card.append(a,b);return card;}
  function stats(){
    document.querySelector('[data-stats=snake]').textContent='Best '+safeNumber('snake.best');
    document.querySelector('[data-stats=puzzle]').textContent='Best '+safeNumber('puzzle.best');
    document.querySelector('[data-stats=ttt]').textContent='Wins '+safeNumber('ttt.wins');
    const best=safeNumber('memory.best');document.querySelector('[data-stats=memory]').textContent=best?'Best '+best+' moves':'Best —';
    document.querySelector('[data-stats=connect]').textContent='Wins '+safeNumber('connect.wins');
    const completed=safeNumber('sudoku.completed');document.querySelector('[data-stats=sudoku]').textContent=completed?completed+' solved':'Best —';
  }
  function setStats(entries){scores.replaceChildren(...entries.map(item=>scoreCard(item[0],item[1])));}
  function setHelp(text){$('gameHelp').textContent=text;}
  function showMessage(text){message.textContent=text||'';}
  function closeModal(){$('modal').hidden=true;$('modalActions').replaceChildren();}
  function modal(title,description,actions,icon='✦'){
    $('modalTitle').textContent=title;$('modalText').textContent=description;$('modalEmoji').textContent=icon;
    const target=$('modalActions');target.replaceChildren();
    actions.forEach(([label,callback,secondary])=>target.append(button(label,()=>{closeModal();callback();},secondary?'secondary':'')));
    $('modal').hidden=false;
    const first=target.querySelector('button');if(first)first.focus();
  }
  function clearTimers(){clearInterval(clock);clearTimeout(timeout);clock=null;timeout=null;}
  function back(){if(!active)return false;if(!settingsOverlay.hidden){closeSettings();return true;}if(!$('modal').hidden){closeModal();return true;}clearTimers();closeModal();closeSettings();active=null;state=null;selected=null;finished=false;$('play').hidden=true;$('home').hidden=false;stats();window.scrollTo(0,0);return true;}
  // Android hardware Back calls this function before closing the Games activity.
  window.ShortsGames={back,isPlaying:()=>!!active};
  function openGame(name){
    if(!names[name])return;
    clearTimers();closeModal();closeSettings();active=name;selected=null;finished=false;previous2048=null;
    $('home').hidden=true;$('play').hidden=false;
    $('gameName').textContent=names[name];$('gameType').textContent=descriptions[name];
    $('restart').textContent='↻ New game';area.replaceChildren();controls.replaceChildren();options.replaceChildren();
    $('controlHint').textContent=['snake','puzzle'].includes(name)?'Swipe the board to play':'No internet needed';
    window.scrollTo(0,0);requestAnimationFrame(()=>window.scrollTo(0,0));
    if(name==='snake')initSnake();
    if(name==='puzzle')init2048();
    if(name==='ttt')initTtt();
    if(name==='memory')initMemory();
    if(name==='chess')initChess();
    if(name==='checkers')initCheckers();
    if(name==='connect')initConnect();
    if(name==='sudoku')initSudoku();
  }
  document.querySelectorAll('[data-game]').forEach(card=>card.addEventListener('click',()=>openGame(card.dataset.game)));
  $('backToGames').addEventListener('click',back);
  $('helpButton').addEventListener('click',()=>modal(names[active]+' · How to play',$('gameHelp').textContent,[['Got it',()=>{}]],'❔'));
  const settingsOverlay=$('settingsOverlay');
  function closeSettings(){settingsOverlay.hidden=true;$('play').inert=false;$('settingsButton').focus();}
  function openSettings(){const empty=$('settingsEmpty');empty.hidden=options.childElementCount>0;settingsOverlay.hidden=false;$('play').inert=true;$('settingsClose').focus();}
  $('settingsButton').addEventListener('click',openSettings);
  $('settingsClose').addEventListener('click',closeSettings);
  $('settingsDone').addEventListener('click',closeSettings);
  settingsOverlay.addEventListener('click',event=>{if(event.target===settingsOverlay)closeSettings();});
  document.addEventListener('keydown',event=>{
    if(settingsOverlay.hidden)return;
    if(event.key==='Escape'){event.preventDefault();closeSettings();return;}
    if(event.key==='Tab'){
      const buttons=[...settingsOverlay.querySelectorAll('button:not(:disabled)')].filter(el=>el.getClientRects().length);
      const index=buttons.indexOf(document.activeElement);
      event.preventDefault();
      buttons[(index<0?(event.shiftKey?buttons.length-1:0):(index+(event.shiftKey?-1:1)+buttons.length)%buttons.length)]?.focus();
    }
  });
  const chip=(label,callback,chosen=false)=>{const b=button(label,callback,'option-chip'+(chosen?' active':''));b.setAttribute('aria-pressed',String(chosen));return b;};
  const settingRow=(title)=>{const r=make('div','setting-row');r.append(make('span','setting-title',title));options.append(r);return r;};
  $('restart').addEventListener('click',()=>{
    if(!active)return;
    const name=active;
    modal('Start a new game?','Your current board will be replaced. Saved best scores will stay.',[['Keep playing',()=>{},true],['New game',()=>resetGame(name)]],'↻');
  });
  function resetGame(name){
    if(name==='chess'||name==='checkers'||name==='puzzle')set(name+'.save',null);
    if(name==='ttt'){set('ttt.save',null);if(tttPrefs().mode==='friend')tttNewSeries(tttPrefs().rounds);}
    if(name==='memory')set('memory.save',null);
    if(name==='connect')set('connect.save',null);
    if(name==='sudoku')set('sudoku.save',null);
    openGame(name);
  }
  function touchSwipe(node,callback){let x=0,y=0;
    node.addEventListener('touchstart',e=>{if(e.touches.length!==1)return;x=e.touches[0].clientX;y=e.touches[0].clientY;},{passive:true});
    node.addEventListener('touchend',e=>{if(!e.changedTouches.length)return;const dx=e.changedTouches[0].clientX-x,dy=e.changedTouches[0].clientY-y;if(Math.max(Math.abs(dx),Math.abs(dy))<22)return;callback(Math.abs(dx)>Math.abs(dy)?(dx>0?'right':'left'):(dy>0?'down':'up'));},{passive:true});
  }
  document.addEventListener('keydown',event=>{
    if(event.defaultPrevented||!settingsOverlay.hidden||!active||!$('modal').hidden)return;
    const dirs={ArrowUp:'up',ArrowDown:'down',ArrowLeft:'left',ArrowRight:'right',w:'up',s:'down',a:'left',d:'right'};
    if(dirs[event.key]&&['snake','puzzle'].includes(active)){event.preventDefault();if(active==='snake')steer(dirs[event.key]);else move2048(dirs[event.key]);}
    if(event.key==='Escape'){event.preventDefault();back();}
  });
  document.addEventListener('visibilitychange',()=>{
    if(active==='snake'&&document.hidden){state.paused=true;clearInterval(clock);clock=null;showMessage('Paused · tap Resume to keep playing');updateSnakeControls();}
    if(['memory','sudoku'].includes(active)&&document.hidden){clearInterval(clock);clock=null;}
    else if(active==='memory'&&!document.hidden&&state&&!state.done)startMemoryClock();
    else if(active==='sudoku'&&!document.hidden&&state&&!state.done)startSudokuClock();
  });

  /* SNAKE */
  let snakeNodes=[];
  const speedDelay={easy:240,normal:165,fast:105};
  function snakeStart(){const body=[[7,7],[7,6],[7,5]];return {body,direction:'right',next:'right',food:snakeFood(body),score:0,paused:true,over:false};}
  function snakeFood(body){const free=[];for(let r=0;r<16;r++)for(let c=0;c<16;c++)if(!body.some(p=>p[0]===r&&p[1]===c))free.push([r,c]);return free.length?free[Math.floor(Math.random()*free.length)]:null;}
  function initSnake(){state=snakeStart();setHelp('Swipe up, down, left or right anywhere on the board to steer. Collect the pink dots to grow. Avoid the wall and your tail. Tap Pause to take a break. Optional arrows are under Controls.');
    snakeOptions();
    setStats([['Score',0],['Best',safeNumber('snake.best')]]);showMessage('Tap Start to begin');
    const board=make('div','board snake-board');board.setAttribute('role','img');board.setAttribute('aria-label','Snake board');board.style.gridTemplateColumns='repeat(16,1fr)';
    snakeNodes=Array.from({length:256},()=>make('div','cell'));board.append(...snakeNodes);area.append(board);touchSwipe(board,steer);
    renderSnake();updateSnakeControls();
  }
  function steer(direction){if(active!=='snake'||state.over)return;const dirs={up:[-1,0],down:[1,0],left:[0,-1],right:[0,1]};const a=dirs[direction],b=dirs[state.direction];if(a[0]===-b[0]&&a[1]===-b[1])return;state.next=direction;}
  function snakeOptions(){
    options.replaceChildren();const speed=settingRow('Speed');
    for(const v of ['easy','normal','fast'])speed.append(chip(v[0].toUpperCase()+v.slice(1),()=>{
      set('snake.speed',v);snakeOptions();if(active==='snake'&&!state.paused&&!state.over){clearInterval(clock);clock=setInterval(snakeTick,speedDelay[v]);}
    },get('snake.speed','normal')===v));
    const prefs=settingRow('Controls');
    const arrows=!!get('snake.arrows',false);
    prefs.append(chip(arrows?'Hide arrows':'Show arrows',()=>{set('snake.arrows',!arrows);snakeOptions();updateSnakeControls();},arrows));
  }
  function updateSnakeControls(){
    controls.replaceChildren();
    if(get('snake.arrows',false)){
      const pad=make('div','dpad');
      for(const [d,label] of [['up','↑'],['left','←'],['down','↓'],['right','→']])pad.append(button(label,()=>steer(d),' '+d));
      controls.append(pad);
    }
    const label=state.over?'Try again':state.paused?'▶ Start / Resume':'Ⅱ Pause';
    controls.append(button(label,()=>{
      if(state.over){openGame('snake');return;}
      state.paused=!state.paused;clearInterval(clock);clock=null;
      if(!state.paused)clock=setInterval(snakeTick,speedDelay[get('snake.speed','normal')]||165);
      showMessage(state.paused?'Paused':'Collect the red dots');updateSnakeControls();
    }));
  }
  function snakeTick(){if(active!=='snake'||state.paused||state.over)return;
    state.direction=state.next;
    const step={up:[-1,0],down:[1,0],left:[0,-1],right:[0,1]}[state.direction];const head=[state.body[0][0]+step[0],state.body[0][1]+step[1]];
    const ate=state.food&&head[0]===state.food[0]&&head[1]===state.food[1];
    const obstacle=ate?state.body:state.body.slice(0,-1);
    if(head[0]<0||head[0]>=16||head[1]<0||head[1]>=16||obstacle.some(p=>p[0]===head[0]&&p[1]===head[1])){
      state.over=true;state.paused=true;clearInterval(clock);clock=null;showMessage('Game over');updateSnakeControls();
      modal('Game over','Your score: '+state.score,[['Play again',()=>openGame('snake')],['Game library',back,true]],'🐍');return;
    }
    state.body.unshift(head);
    if(ate){state.score+=10;state.food=snakeFood(state.body);if(state.score>safeNumber('snake.best'))set('snake.best',state.score);}
    else state.body.pop();
    if(!state.food){state.over=true;state.paused=true;clearInterval(clock);clock=null;modal('Perfect game!','You filled the entire board.',[['Play again',()=>openGame('snake')]],'🏆');}
    renderSnake();
  }
  function renderSnake(){if(active!=='snake')return;
    for(const el of snakeNodes)el.className='cell';
    for(const [r,c] of state.body)snakeNodes[r*16+c].className='cell snake';
    const [hr,hc]=state.body[0];snakeNodes[hr*16+hc].className='cell head';
    if(state.food){const [r,c]=state.food;snakeNodes[r*16+c].className='cell food';}
    setStats([['Score',state.score],['Best',Math.max(safeNumber('snake.best'),state.score)]]);
  }

  /* 2048 */
  function valid2048(value){return value&&Array.isArray(value.board)&&value.board.length===16&&value.board.every(n=>Number.isInteger(n)&&n>=0)&&Number.isFinite(value.score);}
  function init2048(){state=get('puzzle.save',null);if(!valid2048(state))state=R.new2048();
    setHelp('Swipe in any direction on the tiles. Two matching tiles merge into one, doubling their value. Combine tiles to reach 2048. Undo reverses the last move; progress saves automatically.');
    showMessage('Swipe to combine matching tiles');render2048();puzzleOptions();
  }
  function puzzleOptions(){
    options.replaceChildren();const row=settingRow('Controls');const arrows=!!get('puzzle.arrows',false);
    row.append(chip(arrows?'Hide arrows':'Show arrows',()=>{set('puzzle.arrows',!arrows);puzzleOptions();puzzleControls();},arrows));puzzleControls();
  }
  function puzzleControls(){
    controls.replaceChildren(button('↶ Undo',()=>{if(!previous2048)return;state=previous2048;previous2048=null;set('puzzle.save',state);render2048();}));
    if(get('puzzle.arrows',false)){
      const pad=make('div','compact-pad');
      for(const [d,symbol] of [['left','←'],['up','↑'],['down','↓'],['right','→']])pad.append(button(symbol,()=>move2048(d)));
      controls.append(pad);
    }
  }
  function move2048(d){if(active!=='puzzle'||finished)return;const result=R.slide2048(state,d);if(!result.moved)return;previous2048=state;state=result.state;set('puzzle.save',state);if(state.score>safeNumber('puzzle.best'))set('puzzle.best',state.score);render2048();
    if(result.over){finished=true;showMessage('No moves left');modal('No more moves','You scored '+state.score+'.',[['Try a new board',()=>resetGame('puzzle')],['Back to games',back,true]],'🧩');}
    else if(state.won&&!get('puzzle.winShown',false)){set('puzzle.winShown',true);modal('2048 achieved!','Amazing! You can keep going or start again.',[['Keep playing',()=>{}],['New game',()=>resetGame('puzzle'),true]],'🏆');}
  }
  function render2048(){area.replaceChildren();const board=make('div','board puzzle-board');board.style.gridTemplateColumns='repeat(4,1fr)';for(const value of state.board){board.append(make('div','cell'+(value?' v'+value:''),value||''));}area.append(board);touchSwipe(board,move2048);setStats([['Score',state.score],['Best',Math.max(safeNumber('puzzle.best'),state.score)]]);}

  /* TIC-TAC-TOE: local two-player series with a rotating starter. */
  const tttPrefs=()=>{const raw=get('ttt.prefs',{});return {mode:raw.mode==='friend'?'friend':'cpu',human:raw.human==='O'?'O':'X',level:['easy','normal','hard'].includes(raw.level)?raw.level:'normal',rounds:[3,5,7].includes(raw.rounds)?raw.rounds:5,xName:(typeof raw.xName==='string'&&raw.xName.trim()?raw.xName.trim().slice(0,18):'You'),oName:(typeof raw.oName==='string'&&raw.oName.trim()?raw.oName.trim().slice(0,18):'Friend')};};
  function tttNewSeries(rounds){tttSeries={rounds:[3,5,7].includes(rounds)?rounds:5,round:1,xWins:0,oWins:0,draws:0,starter:'X'};set('ttt.series',tttSeries);return tttSeries;}
  function tttLoadSeries(){const raw=get('ttt.series',null);if(!raw||![3,5,7].includes(raw.rounds)||!Number.isInteger(raw.round)||raw.round<1||raw.round>raw.rounds||!Number.isInteger(raw.xWins)||!Number.isInteger(raw.oWins)||!Number.isInteger(raw.draws)||!['X','O'].includes(raw.starter)){return tttNewSeries(tttPrefs().rounds);}tttSeries=raw;return tttSeries;}
  function tttNew(){const prefs=tttPrefs();if(prefs.mode==='friend')tttLoadSeries();return {board:Array(9).fill(''),finished:false,turn:prefs.mode==='friend'?tttSeries.starter:'X',...prefs};}
  function initTtt(){state=get('ttt.save',null);
    if(!state||!Array.isArray(state.board)||state.board.length!==9||state.board.some(x=>!['','X','O'].includes(x)))state=tttNew();
    if(!['cpu','friend'].includes(state.mode))state=tttNew();
    if(!['X','O'].includes(state.turn))state.turn=state.board.filter(Boolean).length%2?'O':'X';
    if(state.mode==='friend')tttLoadSeries();
    setHelp('Get three Xs or Os in a row. Choose 2 Players to take turns on this phone. A match has five rounds by default: X starts round 1, O starts round 2, then the starting player alternates. Use the gear to choose 3, 5 or 7 rounds and enter player names. For online play on separate phones, both devices need a shared connection feature; this game is pass-and-play on one phone.');
    tttOptions();renderTtt();if(state.mode==='cpu'&&state.turn!==state.human&&!state.finished)tttComputer();
  }
  function tttSetPrefs(patch){const prefs={...tttPrefs(),...patch};set('ttt.prefs',prefs);set('ttt.save',null);if(prefs.mode==='friend')tttNewSeries(prefs.rounds);state=tttNew();tttOptions();renderTtt();if(state.mode==='cpu'&&state.turn!==state.human)tttComputer();}
  function tttOptions(){options.replaceChildren();let row=settingRow('Play');
    row.append(chip('Computer',()=>tttSetPrefs({mode:'cpu'}),state.mode==='cpu'));
    row.append(chip('2 Players',()=>tttSetPrefs({mode:'friend'}),state.mode==='friend'));
    if(state.mode==='friend'){
      row=settingRow('Rounds');for(const rounds of [3,5,7])row.append(chip(String(rounds)+' rounds',()=>tttSetPrefs({rounds}),tttPrefs().rounds===rounds));
      const prefs=tttPrefs();
      for(const [key,labelText,fallback] of [['xName','Player X','You'],['oName','Player O','Friend']]){
        const field=make('label','player-name-setting');field.append(make('span','setting-title',labelText));
        const input=make('input','player-name-input');input.type='text';input.maxLength=18;input.autocomplete='off';input.value=prefs[key];input.setAttribute('aria-label',labelText+' name');
        input.addEventListener('change',()=>{const next={...tttPrefs(),[key]:input.value.trim().slice(0,18)||fallback};set('ttt.prefs',next);renderTtt();});field.append(input);options.append(field);
      }
      const tip=make('p','settings-note','Take turns on this phone. The first move switches between X and O each round.');options.append(tip);
    }else{
      row=settingRow('Your mark');for(const symbol of ['X','O'])row.append(chip(symbol,()=>tttSetPrefs({human:symbol}),state.human===symbol));
      row=settingRow('Computer');for(const level of ['easy','normal','hard'])row.append(chip(level[0].toUpperCase()+level.slice(1),()=>tttSetPrefs({level}),state.level===level));
    }
  }
  function tttComputer(){
    if(active!=='ttt'||state.mode!=='cpu'||state.finished||state.turn===state.human)return;
    const ai=state.human==='X'?'O':'X',index=R.tttCpuMove(state.board,ai,state.level);
    if(index>=0){state.board[index]=ai;state.turn=state.human;finishTtt();}
  }
  function playTtt(i){
    if(active!=='ttt'||state.finished||state.board[i]||(state.mode==='cpu'&&state.turn!==state.human))return;
    state.board[i]=state.turn;state.turn=state.turn==='X'?'O':'X';
    if(finishTtt())return;
    if(state.mode==='cpu')tttComputer();else{set('ttt.save',state);renderTtt();}
  }
  function tttScoreText(){const prefs=tttPrefs();return prefs.xName+' '+tttSeries.xWins+' · '+prefs.oName+' '+tttSeries.oWins+' · Draws '+tttSeries.draws;}
  function tttMatchWinner(){return tttSeries.xWins>tttSeries.oWins?'X':tttSeries.oWins>tttSeries.xWins?'O':'draw';}
  function startNextTttRound(){
    tttSeries.round++;tttSeries.starter=tttSeries.round%2===0?'O':'X';set('ttt.series',tttSeries);
    state=tttNew();selected=null;finished=false;set('ttt.save',state);tttOptions();renderTtt();
  }
  function startFreshTttMatch(){tttNewSeries(tttPrefs().rounds);state=tttNew();selected=null;finished=false;set('ttt.save',state);tttOptions();renderTtt();}
  function finishTtt(){const result=R.tttResult(state.board);
    if(result){state.finished=true;
      if(state.mode==='cpu'){
        if(result===state.human)set('ttt.wins',safeNumber('ttt.wins')+1);
        else if(result==='draw')set('ttt.draws',safeNumber('ttt.draws')+1);
        else set('ttt.losses',safeNumber('ttt.losses')+1);
      }else{
        tttLoadSeries();
        if(result==='draw'){tttSeries.draws++;set('ttt.friend.draws',safeNumber('ttt.friend.draws')+1);}
        else if(result==='X'){tttSeries.xWins++;set('ttt.friend.X',safeNumber('ttt.friend.X')+1);}
        else{tttSeries.oWins++;set('ttt.friend.O',safeNumber('ttt.friend.O')+1);}
        set('ttt.series',tttSeries);
      }
    }
    set('ttt.save',state);renderTtt();
    if(result){
      if(state.mode==='friend'){
        const last=tttSeries.round>=tttSeries.rounds;
        if(last){const winner=tttMatchWinner();const prefs=tttPrefs();const winnerName=winner==='X'?prefs.xName:winner==='O'?prefs.oName:'';const headline=winner==='draw'?'Match tied!':winnerName+' wins the match!';const detail='Final score: '+prefs.xName+' (X) '+tttSeries.xWins+' · '+prefs.oName+' (O) '+tttSeries.oWins+' · Draws '+tttSeries.draws+'.';modal(headline,detail,[['New match',startFreshTttMatch],['Game library',back,true]],winner==='draw'?'🤝':'🏆');}
        else{const prefs=tttPrefs();const roundLabel=result==='draw'?'Round '+tttSeries.round+' is a draw.':(result==='X'?prefs.xName:prefs.oName)+' wins round '+tttSeries.round+'.';const nextStarter=tttSeries.round%2===1?'O':'X';modal('Round '+tttSeries.round+' complete',roundLabel+'  '+tttScoreText()+'. Round '+(tttSeries.round+1)+' starts with '+(nextStarter==='X'?tttPrefs().xName:tttPrefs().oName)+' ('+nextStarter+').',[['Next round',startNextTttRound],['End match',back,true]],result==='draw'?'🤝':'🏆');}
      }else{const title=result==='draw'?'Draw!':result===state.human?'You win!':'Computer wins';modal(title,'Ready for another round?',[['Play again',()=>resetGame('ttt')],['Game library',back,true]],result==='draw'?'✦':'🏆');}
    }
    return !!result;
  }
  function renderTtt(){$('gameType').textContent=state.mode==='friend'?'LOCAL MATCH · FRIENDS':'STRATEGY · VS COMPUTER';area.replaceChildren();const board=make('div','board ttt-board');
    board.style.gridTemplateColumns='repeat(3,1fr)';const result=R.tttResult(state.board);
    state.board.forEach((v,i)=>{const cell=button(v,()=>playTtt(i),v?v.toLowerCase():'');cell.setAttribute('aria-label','Cell '+(i+1)+(v?' '+v:'')+(state.finished?' · round complete':''));
      if(result&&result!=='draw')for(const line of [[0,1,2],[3,4,5],[6,7,8],[0,3,6],[1,4,7],[2,5,8],[0,4,8],[2,4,6]])if(line.every(k=>state.board[k]===result)&&line.includes(i))cell.classList.add('win-cell');board.append(cell);});area.append(board);
    if(state.mode==='friend'){tttLoadSeries();const prefs=tttPrefs();setStats([['Round',tttSeries.round+' / '+tttSeries.rounds],[prefs.xName+' wins',tttSeries.xWins],[prefs.oName+' wins',tttSeries.oWins]]);}
    else setStats([['Your wins',safeNumber('ttt.wins')],['Draws',safeNumber('ttt.draws')],['CPU wins',safeNumber('ttt.losses')]]);
    showMessage(result?(result==='draw'?'Draw':state.mode==='friend'?(result==='X'?tttPrefs().xName:tttPrefs().oName)+' wins round '+tttSeries.round:result===state.human?'You win!':'Computer wins'):(state.mode==='friend'?(state.turn==='X'?tttPrefs().xName:tttPrefs().oName)+' to move · '+state.turn:state.turn===state.human?'Your turn · '+state.human:'Computer thinking…'));
    controls.replaceChildren();
  }

  /* MEMORY MATCH */
  const symbols=['🍒','🌈','⭐','🍀','🎵','🚀','🐯','💎'];
  function newMemory(){return {deck:R.memoryDeck(),shown:[],matched:[],moves:0,seconds:0,done:false};}
  function validMemory(s){return s&&Array.isArray(s.deck)&&s.deck.length===16&&s.deck.every(x=>Number.isInteger(x)&&x>=0&&x<8)&&Array.isArray(s.matched)&&typeof s.moves==='number';}
  function initMemory(){state=get('memory.save',null);if(!validMemory(state)||state.done)state=newMemory();state.shown=[];set('memory.save',state);
    setHelp('Flip two cards to find a matching pair. The timer stops when you leave the game. Fewer moves are better.');renderMemory();startMemoryClock();}
  function startMemoryClock(){if(clock||active!=='memory'||state.done)return;clock=setInterval(()=>{state.seconds++;set('memory.save',state);renderMemoryStats();},1000);}
  function tapMemory(i){if(active!=='memory'||state.done||state.shown.length>=2||state.matched.includes(i)||state.shown.includes(i))return;
    state.shown.push(i);if(state.shown.length===2){state.moves++;const [a,b]=state.shown;
      if(state.deck[a]===state.deck[b]){state.matched.push(a,b);state.shown=[];if(state.matched.length===16){state.done=true;clearTimers();const best=safeNumber('memory.best');if(!best||state.moves<best)set('memory.best',state.moves);showMessage('Perfect match!');modal('All pairs matched!','Finished in '+state.moves+' moves and '+state.seconds+' seconds.',[['Play again',()=>resetGame('memory')],['Game library',back,true]],'🏆');}}
      else timeout=setTimeout(()=>{timeout=null;if(active!=='memory'||!state)return;state.shown=[];set('memory.save',state);renderMemory();},850);
    }
    set('memory.save',state);renderMemory();
  }
  function renderMemoryStats(){setStats([['Moves',state.moves],['Matched',state.matched.length/2+'/8'],['Time',state.seconds+'s']]);}
  function renderMemory(){area.replaceChildren();const board=make('div','board memory-board');board.style.gridTemplateColumns='repeat(4,1fr)';
    state.deck.forEach((v,i)=>{const face=state.matched.includes(i)||state.shown.includes(i),matched=state.matched.includes(i);const cell=button(face?symbols[v]:'✦',()=>tapMemory(i),face?'faceup'+(matched?' matched':''):'');cell.setAttribute('aria-label',face?'Card '+(i+1)+' '+symbols[v]:'Face-down card '+(i+1));board.append(cell);});area.append(board);renderMemoryStats();showMessage(state.done?'You matched them all!':'Find all eight pairs');}

  /* CHESS */
  const chessGlyph={K:'♔',Q:'♕',R:'♖',B:'♗',N:'♘',P:'♙',k:'♚',q:'♛',r:'♜',b:'♝',n:'♞',p:'♟'};
  function validBoard(s){return s&&Array.isArray(s.board)&&s.board.length===8&&s.board.every(row=>Array.isArray(row)&&row.length===8)&&['w','b'].includes(s.turn);}
  function initChess(){state=get('chess.save',null);if(!validBoard(state)||typeof state.castle!=='string')state=R.newChess();setHelp('Two players share this phone. Tap a piece, then a highlighted square. Standard movement, check, castling, en passant and automatic queen promotion.');renderChess();}
  function tapChess(r,c){if(active!=='chess')return;
    const status=R.chessStatus(state);if(status==='checkmate'||status==='stalemate')return;
    if(selected){const legal=R.chessMoves(state,selected[0],selected[1]);const mv=legal.find(m=>m.tr===r&&m.tc===c);
      if(mv){state=R.chessApply(state,mv);set('chess.save',state);selected=null;renderChess();const next=R.chessStatus(state);if(next==='checkmate'||next==='stalemate')modal(next==='checkmate'?side(state.turn==='w'?'b':'w')+' wins!':'Stalemate',next==='checkmate'?'Checkmate. Great match!':'No legal moves, but the king is not in check. It’s a draw.',[['New match',()=>resetGame('chess')],['Game library',back,true]],'♚');return;}
    }
    selected=state.board[r][c]&&((state.board[r][c]===state.board[r][c].toUpperCase())===(state.turn==='w'))?[r,c]:null;renderChess();
  }
  function renderChess(){area.replaceChildren();const board=make('div','board chess-board');board.style.gridTemplateColumns='repeat(8,1fr)';
    const allowed=selected?R.chessMoves(state,selected[0],selected[1]):[];
    for(let r=0;r<8;r++)for(let c=0;c<8;c++){
      const piece=state.board[r][c],tile=button(chessGlyph[piece]||'',()=>tapChess(r,c),(r+c)%2?'dark':'light');
      if(piece)tile.classList.add(piece===piece.toUpperCase()?'white-piece':'black-piece');
      if(selected&&selected[0]===r&&selected[1]===c)tile.classList.add('selected');
      if(state.last&&((state.last[0]===r&&state.last[1]===c)||(state.last[2]===r&&state.last[3]===c)))tile.classList.add('last-square');
      const hint=allowed.find(m=>m.tr===r&&m.tc===c);if(hint)tile.classList.add(piece?'capture-hint':'hint');
      tile.setAttribute('aria-label',String.fromCharCode(97+c)+(8-r)+(piece?' '+piece:''));board.append(tile);
    }
    area.append(board);const status=R.chessStatus(state);setStats([['Turn',side(state.turn)],['Move',Math.floor((state.ply||0)/2)+1],['State',status==='checkmate'?'Mate':status==='stalemate'?'Draw':status==='check'?'Check':'Playing']]);
    showMessage(status==='check'?'Check! '+side(state.turn)+' to move':status==='checkmate'?'Checkmate · '+side(state.turn==='w'?'b':'w')+' wins':status==='stalemate'?'Draw by stalemate':side(state.turn)+' to move');
    controls.replaceChildren();
  }

  /* CHECKERS */
  function initCheckers(){state=get('checkers.save',null);if(!validBoard(state)||!('winner' in state))state=R.newCheckers();setHelp('Two players on one phone. White starts. Captures are mandatory. A jumping piece must keep jumping; kings move both directions.');renderCheckers();}
  function tapCheckers(r,c){if(active!=='checkers'||state.winner)return;
    if(selected){const next=R.checkersApply(state,{fr:selected[0],fc:selected[1],tr:r,tc:c});
      if(next){state=next;selected=state.forced?state.forced.slice():null;set('checkers.save',state);renderCheckers();if(state.winner)modal(side(state.winner)+' wins!','The other player has no legal moves left.',[['New match',()=>resetGame('checkers')],['Game library',back,true]],'⛀');return;}
    }
    selected=state.board[r][c]&&state.board[r][c].toLowerCase()===state.turn&&R.checkersMoves(state,r,c).length?[r,c]:null;renderCheckers();
  }
  function renderCheckers(){area.replaceChildren();const board=make('div','board checkers-board');board.style.gridTemplateColumns='repeat(8,1fr)';
    const allowed=selected?R.checkersMoves(state,selected[0],selected[1]):[];
    for(let r=0;r<8;r++)for(let c=0;c<8;c++){
      const piece=state.board[r][c],tile=button('',()=>tapCheckers(r,c),(r+c)%2?'dark':'light');
      if(piece)tile.append(make('span','man '+piece.toLowerCase()+(piece!==piece.toLowerCase()?' king':'')));
      if(selected&&selected[0]===r&&selected[1]===c)tile.classList.add('selected');
      const hint=allowed.find(m=>m.tr===r&&m.tc===c);if(hint)tile.classList.add(hint.jump?'capture-hint':'hint');
      if(state.last&&((state.last[0]===r&&state.last[1]===c)||(state.last[2]===r&&state.last[3]===c)))tile.classList.add('last-square');
      tile.setAttribute('aria-label',String.fromCharCode(97+c)+(8-r)+(piece?' '+side(piece.toLowerCase()):''));board.append(tile);
    }
    area.append(board);
    const count=who=>state.board.flat().filter(piece=>piece&&piece.toLowerCase()===who).length;
    setStats([['Turn',state.winner?'Finished':side(state.turn)],['White',count('w')],['Black',count('b')]]);
    showMessage(state.winner?side(state.winner)+' wins':state.forced?'Jump again · same piece':side(state.turn)+' to move');
    controls.replaceChildren();
  }
  /* CONNECT FOUR: instant local friend play or lightweight device opponent. */
  const connectMode=()=>get('connect.mode','cpu')==='friend'?'friend':'cpu';
  function initConnect(){state=get('connect.save',null);
    if(!state||!Array.isArray(state.board)||state.board.length!==42||state.board.some(v=>!['','R','Y'].includes(v))||!['R','Y'].includes(state.turn))state={...R.newConnect4(),mode:connectMode()};
    setHelp('Drop a disc by tapping a column. The first player to connect four discs horizontally, vertically or diagonally wins. Red moves first. Choose Computer or Friend; with a friend, take turns on the same phone.');
    connectOptions();renderConnect();
    if(state.mode==='cpu'&&state.turn==='Y'&&!state.winner)connectComputer();
  }
  function connectOptions(){options.replaceChildren();const row=settingRow('Play');
    for(const [id,title] of [['cpu','Computer'],['friend','Friend']])row.append(chip(title,()=>{
      if(state.mode===id)return;
      modal('Change opponent?','Starting a new match will reset the board.',[['Cancel',()=>{},true],['Change',()=>{
        set('connect.mode',id);set('connect.save',null);state={...R.newConnect4(),mode:id};connectOptions();renderConnect();
      }]],'🔴');
    },state.mode===id));
  }
  function connectComputer(){if(active!=='connect'||state.winner||state.mode!=='cpu'||state.turn!=='Y')return;
    const col=R.c4Cpu(state.board);if(col>=0)dropConnect(col);
  }
  function dropConnect(col){if(state.winner)return;
    const next=R.c4Drop(state.board,col,state.turn);if(!next)return;
    const played=state.turn;state.board=next;state.turn=played==='R'?'Y':'R';state.moves++;
    state.winner=R.c4Result(state.board);
    if(state.winner){
      if(state.mode==='cpu'&&state.winner==='R')set('connect.wins',safeNumber('connect.wins')+1);
      else if(state.mode==='cpu'&&state.winner==='Y')set('connect.losses',safeNumber('connect.losses')+1);
      else if(state.mode==='friend'&&['R','Y'].includes(state.winner))set('connect.friend.'+state.winner,safeNumber('connect.friend.'+state.winner)+1);
      else if(state.winner==='draw')set('connect.draws',safeNumber('connect.draws')+1);
    }
    set('connect.save',state);renderConnect();
    if(state.winner){const title=state.winner==='draw'?'A draw!':state.mode==='cpu'?(state.winner==='R'?'You win!':'Computer wins'):state.winner==='R'?'Red wins!':'Yellow wins!';
      modal(title,'Nice match!',[['Play again',()=>resetGame('connect')],['Game library',back,true]],'🏆');
    }
  }
  function tapConnect(col){if(active!=='connect'||state.winner||(state.mode==='cpu'&&state.turn==='Y'))return;
    dropConnect(col);if(!state.winner&&state.mode==='cpu')connectComputer();
  }
  function renderConnect(){area.replaceChildren();const board=make('div','board connect-board');
    for(let col=0;col<7;col++){
      const top=button('↓',()=>tapConnect(col),'column-target');
      top.setAttribute('aria-label','Drop in column '+(col+1));board.append(top);
    }
    for(let r=0;r<6;r++)for(let c=0;c<7;c++){
      const v=state.board[r*7+c];const cell=button('',()=>tapConnect(c),'connect-hole');
      cell.setAttribute('aria-label','Row '+(r+1)+', column '+(c+1)+(v?' '+(v==='R'?'Red':'Yellow'):''));
      cell.append(make('span','disc '+(v==='R'?'red':v==='Y'?'yellow':'')));board.append(cell);
    }
    area.append(board);
    if(state.mode==='cpu')setStats([['Your wins',safeNumber('connect.wins')],['Draws',safeNumber('connect.draws')],['CPU wins',safeNumber('connect.losses')]]);
    else setStats([['Red wins',safeNumber('connect.friend.R')],['Draws',safeNumber('connect.draws')],['Yellow wins',safeNumber('connect.friend.Y')]]);
    showMessage(state.winner?(state.winner==='draw'?'Match drawn':(state.winner==='R'?'Red':'Yellow')+' connected four!'):(state.mode==='cpu'?(state.turn==='R'?'Your turn · Red':'Computer turn · Yellow'):(state.turn==='R'?'Red':'Yellow')+' to move'));
    controls.replaceChildren();
  }

  /* SUDOKU: bundled puzzles, three levels, pencil marks, hints and auto-save. */
  const sudokuDifficulty=()=>['easy','medium','hard'].includes(get('sudoku.diff','easy'))?get('sudoku.diff','easy'):'easy';
  let sudokuIndex=null;
  function newSudoku(){const level=sudokuDifficulty(),puzzles=window.ShortsSudokuPuzzles[level];
    const index=Math.floor(Math.random()*puzzles.length),puzzle=puzzles[index];
    return {difficulty:level,puzzle:puzzle.puzzle,solution:puzzle.solution,
      board:[...puzzle.puzzle].map(Number),givens:[...puzzle.puzzle].map(n=>n!=='0'),
      notes:Array.from({length:81},()=>[]),seconds:0,hints:0,selected:puzzle.puzzle.indexOf('0'),notesMode:false,done:false};
  }
  function validSudoku(s){const bank=window.ShortsSudokuPuzzles[s&&s.difficulty];
    return !!(s&&bank&&bank.some(x=>x.puzzle===s.puzzle&&x.solution===s.solution)&&
      Array.isArray(s.board)&&s.board.length===81&&s.board.every(v=>Number.isInteger(v)&&v>=0&&v<=9)&&
      Array.isArray(s.givens)&&s.givens.length===81&&Array.isArray(s.notes)&&s.notes.length===81);
  }
  function initSudoku(){state=get('sudoku.save',null);if(!validSudoku(state)||state.done)state=newSudoku();
    setHelp('Fill every row, column and 3×3 box with digits 1–9, without repeating a digit. Tap an empty square, then tap a number. Notes adds possible candidates; Erase clears a square. Hint fills one answer. Progress saves on your phone.');
    sudokuOptions();renderSudoku();startSudokuClock();
  }
  function startSudokuClock(){if(clock||active!=='sudoku'||state.done)return;
    clock=setInterval(()=>{if(active!=='sudoku'||state.done)return;state.seconds=(state.seconds||0)+1;set('sudoku.save',state);renderSudokuStats();},1000);
  }
  function sudokuOptions(){options.replaceChildren();const row=settingRow('Difficulty');
    for(const diff of ['easy','medium','hard'])row.append(chip(diff[0].toUpperCase()+diff.slice(1),()=>{
      if(state.difficulty===diff)return;
      modal('Change difficulty?','Your current Sudoku will be replaced.',[['Keep playing',()=>{},true],['Switch',()=>{
        set('sudoku.diff',diff);set('sudoku.save',null);clearTimers();state=newSudoku();sudokuOptions();renderSudoku();startSudokuClock();
      }]],'🔢');
    },state.difficulty===diff));
  }
  function sudokuSelect(index){state.selected=index;set('sudoku.save',state);renderSudoku();}
  function sudokuInput(number){if(state.done||!Number.isInteger(state.selected)||state.selected<0||state.selected>=81||state.givens[state.selected])return;
    const i=state.selected;
    if(state.notesMode&&number){const setNotes=new Set(state.notes[i]);if(setNotes.has(number))setNotes.delete(number);else setNotes.add(number);
      state.notes[i]=[...setNotes].sort((a,b)=>a-b);
    }else{
      state.board[i]=number;state.notes[i]=[];
      if(number){for(let j=0;j<81;j++)if(j!==i)state.notes[j]=state.notes[j].filter(v=>v!==number||(!(Math.floor(j/9)===Math.floor(i/9)||j%9===i%9||Math.floor(j/27)===Math.floor(i/27)&&Math.floor(j%9/3)===Math.floor(i%9/3))));}
    }
    set('sudoku.save',state);sudokuCheck();renderSudoku();
  }
  function sudokuHint(){if(state.done)return;
    let i=state.selected;
    if(!Number.isInteger(i)||i<0||i>80||state.givens[i]||state.board[i]===Number(state.solution[i]))i=state.board.findIndex((v,j)=>!state.givens[j]&&v!==Number(state.solution[j]));
    if(i<0)return;
    state.board[i]=Number(state.solution[i]);state.notes[i]=[];state.selected=i;state.hints++;
    state.notesMode=false;set('sudoku.save',state);sudokuCheck();renderSudoku();
  }
  function sudokuCheck(){if(!R.sudokuFinished(state.board,[...state.solution].map(Number)))return;
    state.done=true;clearTimers();set('sudoku.save',state);
    const bestKey='sudoku.best.'+state.difficulty,best=safeNumber(bestKey);
    if(!best||state.seconds<best)set(bestKey,state.seconds);
    set('sudoku.completed',safeNumber('sudoku.completed')+1);
    modal('Sudoku completed!','Solved '+state.difficulty+' in '+formatDuration(state.seconds)+'. Hints used: '+state.hints+'.',
      [['New puzzle',()=>resetGame('sudoku')],['Games library',back,true]],'🏆');
  }
  function formatDuration(seconds){const s=Math.max(0,Number(seconds)||0);return Math.floor(s/60)+':'+String(s%60).padStart(2,'0');}
  function renderSudokuStats(){if(active!=='sudoku')return;setStats([['Time',formatDuration(state.seconds)],['Hints',state.hints],['Best',safeNumber('sudoku.best.'+state.difficulty)?formatDuration(safeNumber('sudoku.best.'+state.difficulty)):'—']]);}
  function renderSudoku(){area.replaceChildren();const board=make('div','board sudoku-board');
    for(let i=0;i<81;i++){
      const value=state.board[i],isGiven=state.givens[i],cell=button('',()=>sudokuSelect(i),'sudoku-cell');
      cell.setAttribute('aria-label','Row '+(Math.floor(i/9)+1)+' column '+(i%9+1)+(value?' '+value:' empty')+(isGiven?' fixed':''));
      if(isGiven)cell.classList.add('given');
      if(i===state.selected)cell.classList.add('active');
      if(state.selected>=0&&(Math.floor(i/9)===Math.floor(state.selected/9)||i%9===state.selected%9||Math.floor(i/27)===Math.floor(state.selected/27)&&Math.floor(i%9/3)===Math.floor(state.selected%9/3)))cell.classList.add('related');
      if(state.selected>=0&&value&&state.board[state.selected]===value)cell.classList.add('same-digit');
      if(i%9===2||i%9===5)cell.classList.add('box-right');
      if(Math.floor(i/9)===2||Math.floor(i/9)===5)cell.classList.add('box-bottom');
      if(value){cell.textContent=String(value);if(!R.sudokuAllowed(state.board,i,value))cell.classList.add('conflict');}
      else if(state.notes[i]&&state.notes[i].length){const notes=make('span','pencil-notes');for(let n=1;n<=9;n++)notes.append(make('span','',state.notes[i].includes(n)?n:''));cell.append(notes);}
      board.append(cell);
    }
    area.append(board);renderSudokuStats();showMessage(state.done?'Solved!':'Every row, column and box needs 1–9');
    controls.replaceChildren();const tray=make('div','number-tray');for(let n=1;n<=9;n++)tray.append(button(n,()=>sudokuInput(n),'number-button'));controls.append(tray);
    const tools=make('div','sudoku-tools');
    tools.append(chip('✎ Notes '+(state.notesMode?'ON':'OFF'),()=>{state.notesMode=!state.notesMode;set('sudoku.save',state);renderSudoku();},state.notesMode));
    tools.append(button('⌫ Erase',()=>sudokuInput(0)));
    tools.append(button('✦ Hint',sudokuHint));controls.append(tools);
  }


  stats();
})();
