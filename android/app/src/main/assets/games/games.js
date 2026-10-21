/* Offline, local-only game screens. No fetch/XHR, trackers, sign-in or external assets. */
(() => {
  'use strict';
  const R = window.GameRules;
  const $ = id => document.getElementById(id);
  const KEY = 'shorts.arcade.v1.';
  const names = {snake:'Snake', puzzle:'2048', ttt:'Tic-Tac-Toe', memory:'Memory Match', chess:'Chess', checkers:'Checkers'};
  const descriptions = {snake:'ARCADE · SOLO',puzzle:'NUMBER PUZZLE · SOLO',ttt:'STRATEGY · VS COMPUTER',memory:'MEMORY · SOLO',chess:'STRATEGY · TWO PLAYERS',checkers:'CLASSIC · TWO PLAYERS'};
  const get = (name, fallback) => {try {const value=localStorage.getItem(KEY+name);return value===null?fallback:JSON.parse(value);}catch(_){return fallback;}};
  const set = (name, data) => {try{localStorage.setItem(KEY+name,JSON.stringify(data));}catch(_){notify('Unable to save progress: device storage is full or unavailable.');}};
  const safeNumber = name => Math.max(0,Number(get(name,0))||0);
  const make = (tag, className, text) => { const el=document.createElement(tag);if(className)el.className=className;if(text!==undefined)el.textContent=String(text);return el; };
  const button = (text, callback, style='control-button') => {const el=make('button',style,text);el.type='button';el.addEventListener('click',callback);return el;};
  const area=$('gameArea'),controls=$('gameControls'),message=$('gameMessage'),scores=$('scoreStrip');
  let active=null,state=null,selected=null,finished=false,notificationTimer=null,clock=null,timeout=null,previous2048=null;
  const side = turn => turn==='w'?'White':'Black';
  function notify(text){const el=$('toast');el.textContent=text;el.hidden=false;clearTimeout(notificationTimer);notificationTimer=setTimeout(()=>el.hidden=true,2500);}
  function scoreCard(label,value){const card=make('div','score-card'),a=make('small','',label),b=make('strong','',value);card.append(a,b);return card;}
  function stats(){
    document.querySelector('[data-stats=snake]').textContent='Best '+safeNumber('snake.best');
    document.querySelector('[data-stats=puzzle]').textContent='Best '+safeNumber('puzzle.best');
    document.querySelector('[data-stats=ttt]').textContent='Wins '+safeNumber('ttt.wins');
    const best=safeNumber('memory.best');document.querySelector('[data-stats=memory]').textContent=best?'Best '+best+' moves':'Best —';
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
  function back(){if(!active)return false;clearTimers();closeModal();active=null;state=null;selected=null;finished=false;$('play').hidden=true;$('home').hidden=false;stats();window.scrollTo(0,0);return true;}
  // Android hardware Back calls this function before closing the Games activity.
  window.ShortsGames={back,isPlaying:()=>!!active};
  function openGame(name){
    if(!names[name])return;
    clearTimers();closeModal();active=name;selected=null;finished=false;previous2048=null;
    $('home').hidden=true;$('play').hidden=false;
    $('gameName').textContent=names[name];$('gameType').textContent=descriptions[name];
    $('restart').textContent='↻ New game';area.replaceChildren();controls.replaceChildren();
    window.scrollTo(0,0);
    if(name==='snake')initSnake();
    if(name==='puzzle')init2048();
    if(name==='ttt')initTtt();
    if(name==='memory')initMemory();
    if(name==='chess')initChess();
    if(name==='checkers')initCheckers();
  }
  document.querySelectorAll('[data-game]').forEach(card=>card.addEventListener('click',()=>openGame(card.dataset.game)));
  $('backToGames').addEventListener('click',back);
  $('restart').addEventListener('click',()=>{
    if(!active)return;
    const name=active;
    modal('Start a new game?','Your current board will be replaced. Saved best scores will stay.',[['Keep playing',()=>{},true],['New game',()=>resetGame(name)]],'↻');
  });
  function resetGame(name){
    if(name==='chess'||name==='checkers'||name==='puzzle')set(name+'.save',null);
    if(name==='ttt')set('ttt.save',null);
    if(name==='memory')set('memory.save',null);
    openGame(name);
  }
  function touchSwipe(node,callback){let x=0,y=0;
    node.addEventListener('touchstart',e=>{if(e.touches.length!==1)return;x=e.touches[0].clientX;y=e.touches[0].clientY;},{passive:true});
    node.addEventListener('touchend',e=>{if(!e.changedTouches.length)return;const dx=e.changedTouches[0].clientX-x,dy=e.changedTouches[0].clientY-y;if(Math.max(Math.abs(dx),Math.abs(dy))<22)return;callback(Math.abs(dx)>Math.abs(dy)?(dx>0?'right':'left'):(dy>0?'down':'up'));},{passive:true});
  }
  document.addEventListener('keydown',event=>{
    if(!active||!$('modal').hidden)return;
    const dirs={ArrowUp:'up',ArrowDown:'down',ArrowLeft:'left',ArrowRight:'right',w:'up',s:'down',a:'left',d:'right'};
    if(dirs[event.key]&&['snake','puzzle'].includes(active)){event.preventDefault();if(active==='snake')steer(dirs[event.key]);else move2048(dirs[event.key]);}
    if(event.key==='Escape'){event.preventDefault();back();}
  });
  document.addEventListener('visibilitychange',()=>{
    if(active==='snake'&&document.hidden){state.paused=true;clearInterval(clock);clock=null;showMessage('Paused · tap Resume to keep playing');updateSnakeControls();}
    if(active==='memory'&&document.hidden){clearInterval(clock);clock=null;}
    else if(active==='memory'&&!document.hidden&&state&&!state.done)startMemoryClock();
  });

  /* SNAKE */
  let snakeNodes=[];
  function snakeStart(){const body=[[7,7],[7,6],[7,5]];return {body,direction:'right',next:'right',food:snakeFood(body),score:0,paused:true,over:false};}
  function snakeFood(body){const free=[];for(let r=0;r<16;r++)for(let c=0;c<16;c++)if(!body.some(p=>p[0]===r&&p[1]===c))free.push([r,c]);return free.length?free[Math.floor(Math.random()*free.length)]:null;}
  function initSnake(){state=snakeStart();setHelp('Swipe across the board or use the arrow pad. Eat the red dots. Avoid the wall and your tail.');
    setStats([['Score',0],['Best',safeNumber('snake.best')]]);showMessage('Tap Start to begin');
    const board=make('div','board snake-board');board.setAttribute('role','img');board.setAttribute('aria-label','Snake board');board.style.gridTemplateColumns='repeat(16,1fr)';
    snakeNodes=Array.from({length:256},()=>make('div','cell'));board.append(...snakeNodes);area.append(board);touchSwipe(board,steer);
    renderSnake();updateSnakeControls();
  }
  function steer(direction){if(active!=='snake'||state.over)return;const dirs={up:[-1,0],down:[1,0],left:[0,-1],right:[0,1]};const a=dirs[direction],b=dirs[state.direction];if(a[0]===-b[0]&&a[1]===-b[1])return;state.next=direction;}
  function updateSnakeControls(){
    controls.replaceChildren();const pad=make('div','dpad');
    for(const [d,label] of [['up','↑'],['left','←'],['down','↓'],['right','→']])pad.append(button(label,()=>steer(d),' '+d));
    controls.append(pad);
    const label=state.over?'Try again':state.paused?'▶ Start / Resume':'Ⅱ Pause';
    controls.append(button(label,()=>{
      if(state.over){openGame('snake');return;}
      state.paused=!state.paused;clearInterval(clock);clock=null;
      if(!state.paused)clock=setInterval(snakeTick,160);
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
  function init2048(){state=get('puzzle.save',null);if(!valid2048(state))state=R.new2048();setHelp('Swipe or tap a direction. Matching tiles join together. Reach 2048. Your board saves automatically.');showMessage('Join matching tiles to reach 2048');
    render2048();controls.append(button('Undo',()=>{if(!previous2048)return;state=previous2048;previous2048=null;set('puzzle.save',state);render2048();}));
    for(const [d,symbol] of [['left','←'],['up','↑'],['down','↓'],['right','→']])controls.append(button(symbol,()=>move2048(d)));
  }
  function move2048(d){if(active!=='puzzle'||finished)return;const result=R.slide2048(state,d);if(!result.moved)return;previous2048=state;state=result.state;set('puzzle.save',state);if(state.score>safeNumber('puzzle.best'))set('puzzle.best',state.score);render2048();
    if(result.over){finished=true;showMessage('No moves left');modal('No more moves','You scored '+state.score+'.',[['Try a new board',()=>resetGame('puzzle')],['Back to games',back,true]],'🧩');}
    else if(state.won&&!get('puzzle.winShown',false)){set('puzzle.winShown',true);modal('2048 achieved!','Amazing! You can keep going or start again.',[['Keep playing',()=>{}],['New game',()=>resetGame('puzzle'),true]],'🏆');}
  }
  function render2048(){area.replaceChildren();const board=make('div','board puzzle-board');board.style.gridTemplateColumns='repeat(4,1fr)';for(const value of state.board){board.append(make('div','cell'+(value?' v'+value:''),value||''));}area.append(board);touchSwipe(board,move2048);setStats([['Score',state.score],['Best',Math.max(safeNumber('puzzle.best'),state.score)]]);}

  /* TIC-TAC-TOE */
  function initTtt(){state=get('ttt.save',null);if(!state||!Array.isArray(state.board)||state.board.length!==9||state.board.some(x=>!['','X','O'].includes(x)))state={board:Array(9).fill(''),finished:false};
    setHelp('You play X and the computer plays O. Get three in a row to win. Scores stay on your device.');renderTtt();}
  function playTtt(i){if(active!=='ttt'||state.finished||state.board[i])return;state.board[i]='X';
    let result=R.tttResult(state.board);if(!result){const ai=R.tttCpu(state.board);if(ai>=0)state.board[ai]='O';result=R.tttResult(state.board);}
    if(result){state.finished=true;if(result==='X')set('ttt.wins',safeNumber('ttt.wins')+1);if(result==='O')set('ttt.losses',safeNumber('ttt.losses')+1);if(result==='draw')set('ttt.draws',safeNumber('ttt.draws')+1);}
    set('ttt.save',state);renderTtt();
    if(result)modal(result==='X'?'You win!':result==='O'?'Computer wins':'It’s a draw',result==='draw'?'Good match. Play another round?':'Ready for another round?',[['Play again',()=>resetGame('ttt')],['Game library',back,true]],result==='X'?'🏆':'✦');
  }
  function renderTtt(){area.replaceChildren();const board=make('div','board ttt-board');
    board.style.gridTemplateColumns='repeat(3,1fr)';const result=R.tttResult(state.board);
    state.board.forEach((v,i)=>{const cell=button(v,()=>playTtt(i),v?v.toLowerCase():'');cell.setAttribute('aria-label','Cell '+(i+1)+(v?' '+v:''));if(result&&result!=='draw')for(const line of [[0,1,2],[3,4,5],[6,7,8],[0,3,6],[1,4,7],[2,5,8],[0,4,8],[2,4,6]])if(line.every(k=>state.board[k]===result)&&line.includes(i))cell.classList.add('win-cell');board.append(cell);});area.append(board);
    setStats([['Your wins',safeNumber('ttt.wins')],['Draws',safeNumber('ttt.draws')],['CPU wins',safeNumber('ttt.losses')]]);
    showMessage(result?(result==='draw'?'Draw':result==='X'?'You win!':'Computer wins'):'Your turn · X');controls.replaceChildren();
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
    controls.replaceChildren(button('How to play',()=>modal('Chess · rules','White starts. Players take turns on one device. The game prevents moves that leave your king in check. Pawns automatically become queens. Threefold repetition, 50-move and insufficient-material draws are not detected.',[['Got it',()=>{}]],'♞')));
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
    controls.replaceChildren(button('How to play',()=>modal('Checkers · rules','White moves first. Ordinary pieces move and capture forward diagonally. Captures are required; complete every jump with the same piece. Kings move and capture both ways. Crowning ends that turn.',[['Got it',()=>{}]],'⛀')));
  }
  stats();
})();
