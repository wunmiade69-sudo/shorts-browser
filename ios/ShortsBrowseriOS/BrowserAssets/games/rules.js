/* Shorts Browser offline games. Pure local rules; no network or third-party libraries. */
(function (root) {
  'use strict';
  const clone = x => JSON.parse(JSON.stringify(x));
  const inside = (r,c) => r >= 0 && r < 8 && c >= 0 && c < 8;
  const side = p => !p ? null : p === p.toUpperCase() ? 'w' : 'b';
  const other = s => s === 'w' ? 'b' : 'w';
  const eq = (a,b) => a[0] === b[0] && a[1] === b[1];
  const shuffle = items => { const a = items.slice(); for(let i=a.length-1;i>0;i--){const j=Math.floor(Math.random()*(i+1));[a[i],a[j]]=[a[j],a[i]];}return a; };

  // 2048 merges each row/column once, preventing a second merge in the same move.
  const new2048 = () => { const s={board:Array(16).fill(0),score:0,won:false}; addTile(s);addTile(s);return s; };
  function addTile(s){ const empty=s.board.map((v,i)=>v===0?i:-1).filter(i=>i>=0);if(empty.length) s.board[empty[Math.floor(Math.random()*empty.length)]]=Math.random()<.9?2:4; }
  function slide2048(s,direction){
    const n=clone(s), from=s.board;
    for(let line=0;line<4;line++){
      const indices=Array.from({length:4},(_,i)=>direction==='left'?line*4+i:direction==='right'?line*4+3-i:direction==='up'?i*4+line:(3-i)*4+line);
      const values=indices.map(i=>from[i]).filter(v=>v!==0), next=[];
      for(let i=0;i<values.length;i++){ if(values[i]===values[i+1]){ const merged=values[i]*2;next.push(merged);n.score+=merged;i++; }else next.push(values[i]); }
      indices.forEach((index,i)=>n.board[index]=next[i]||0);
    }
    const moved=n.board.some((v,i)=>v!==from[i]);
    if(moved) addTile(n);
    n.won=n.won||n.board.includes(2048);
    return {state:n,moved,over:!n.board.includes(0)&&!has2048Move(n.board)};
  }
  function has2048Move(b){ if(b.includes(0))return true; for(let r=0;r<4;r++)for(let c=0;c<4;c++)if((c<3&&b[r*4+c]===b[r*4+c+1])||(r<3&&b[r*4+c]===b[(r+1)*4+c]))return true;return false; }

  const winLines=[[0,1,2],[3,4,5],[6,7,8],[0,3,6],[1,4,7],[2,5,8],[0,4,8],[2,4,6]];
  function tttResult(b){for(const [a,c,d] of winLines)if(b[a]&&b[a]===b[c]&&b[a]===b[d])return b[a];return b.every(Boolean)?'draw':null;}
  // Perfect-play computer opponent (O). Plays locally; no remote AI service.
  function tttCpu(b){
    let best=-Infinity,choice=-1;
    for(let i=0;i<9;i++)if(!b[i]){b[i]='O';const score=tttMinimax(b,false,0);b[i]='';if(score>best){best=score;choice=i;}}
    return choice;
  }
  function tttMinimax(b,maximizing,depth){const result=tttResult(b);if(result)return result==='O'?10-depth:result==='X'?depth-10:0;let best=maximizing?-Infinity:Infinity;for(let i=0;i<9;i++)if(!b[i]){b[i]=maximizing?'O':'X';const score=tttMinimax(b,!maximizing,depth+1);b[i]='';best=maximizing?Math.max(best,score):Math.min(best,score);}return best;}

  // The generic opponent chooses for either X or O, with explicit difficulty.
  function tttCpuMove(board, cpu='O', level='hard'){
    const empty=board.map((v,i)=>v?-1:i).filter(i=>i>=0);
    if(!empty.length || tttResult(board))return -1;
    const random=()=>empty[Math.floor(Math.random()*empty.length)];
    if(level==='easy')return random();
    const human=cpu==='X'?'O':'X';
    const immediate=piece=>empty.find(i=>{board[i]=piece;const won=tttResult(board)===piece;board[i]='';return won;});
    const win=immediate(cpu);if(win!==undefined)return win;
    const block=immediate(human);if(block!==undefined)return block;
    if(level==='normal')return [4,0,2,6,8,1,3,5,7].find(i=>!board[i]);
    function score(turn,depth){const end=tttResult(board);if(end)return end==='draw'?0:end===cpu?10-depth:depth-10;
      let best=turn===cpu?-Infinity:Infinity;
      for(let i=0;i<9;i++)if(!board[i]){board[i]=turn;const next=score(turn===cpu?human:cpu,depth+1);board[i]='';best=turn===cpu?Math.max(best,next):Math.min(best,next);}
      return best;
    }
    let best=-Infinity,choices=[];
    for(const i of empty){board[i]=cpu;const value=score(human,0);board[i]='';
      if(value>best){best=value;choices=[i];}else if(value===best)choices.push(i);
    }
    return choices[Math.floor(Math.random()*choices.length)];
  }

  /* Connect Four: six rows, seven columns, gravity and four-direction wins. */
  const newConnect4=()=>({board:Array(42).fill(''),turn:'R',winner:null,moves:0});
  const c4Other=p=>p==='R'?'Y':'R';
  function c4Result(board){
    for(let r=0;r<6;r++)for(let c=0;c<7;c++){
      const v=board[r*7+c];if(!v)continue;
      for(const [dr,dc] of [[0,1],[1,0],[1,1],[1,-1]]){
        if(r+3*dr>=6||c+3*dc>=7||c+3*dc<0)continue;
        if([1,2,3].every(k=>board[(r+k*dr)*7+c+k*dc]===v))return v;
      }
    }
    return board.every(Boolean)?'draw':null;
  }
  function c4Drop(board,col,player){
    if(!Number.isInteger(col)||col<0||col>6||!['R','Y'].includes(player)||board[col])return null;
    const next=board.slice();for(let r=5;r>=0;r--)if(!next[r*7+col]){next[r*7+col]=player;return next;}
    return null;
  }
  function c4Cpu(board){
    const columns=[3,2,4,1,5,0,6].filter(c=>!board[c]);if(!columns.length)return -1;
    for(const player of ['Y','R'])for(const c of columns)if(c4Result(c4Drop(board,c,player))===player)return c;
    // Prefer central columns while avoiding an immediate opponent victory.
    const safe=columns.filter(c=>{
      const trial=c4Drop(board,c,'Y');return !columns.some(j=>c4Drop(trial,j,'R')&&c4Result(c4Drop(trial,j,'R'))==='R');
    });
    return (safe.length?safe:columns)[0];
  }

  /* Sudoku: each supplied puzzle/solution pair is uniquely solvable, generated offline. */
  function sudokuAllowed(board,i,value){
    if(value<1||value>9)return false;
    const r=Math.floor(i/9),c=i%9;
    for(let j=0;j<9;j++)if((r*9+j!==i&&board[r*9+j]===value)||(j*9+c!==i&&board[j*9+c]===value))return false;
    for(let rr=Math.floor(r/3)*3;rr<Math.floor(r/3)*3+3;rr++)for(let cc=Math.floor(c/3)*3;cc<Math.floor(c/3)*3+3;cc++)if(rr*9+cc!==i&&board[rr*9+cc]===value)return false;
    return true;
  }
  const sudokuFinished=(board,solution)=>board.length===81&&board.every((x,i)=>x===solution[i]);

  function newChess(){ return {board:['rnbqkbnr','pppppppp','........','........','........','........','PPPPPPPP','RNBQKBNR'].map(row=>row.split('').map(p=>p==='.'?'':p)),turn:'w',castle:'KQkq',ep:null,ply:0,last:null}; }
  function chessAttack(s,r,c,by){
    const b=s.board;
    const pawn=by==='w'?'P':'p',dir=by==='w'?-1:1;
    for(const dc of [-1,1])if(inside(r-dir,c+dc)&&b[r-dir][c+dc]===pawn)return true;
    const knight=by==='w'?'N':'n';
    for(const [dr,dc] of [[1,2],[1,-2],[-1,2],[-1,-2],[2,1],[2,-1],[-2,1],[-2,-1]])if(inside(r+dr,c+dc)&&b[r+dr][c+dc]===knight)return true;
    const king=by==='w'?'K':'k';
    for(let dr=-1;dr<=1;dr++)for(let dc=-1;dc<=1;dc++)if((dr||dc)&&inside(r+dr,c+dc)&&b[r+dr][c+dc]===king)return true;
    for(const [dr,dc,which] of [[1,0,'RQ'],[-1,0,'RQ'],[0,1,'RQ'],[0,-1,'RQ'],[1,1,'BQ'],[1,-1,'BQ'],[-1,1,'BQ'],[-1,-1,'BQ']]){
      let nr=r+dr,nc=c+dc;
      while(inside(nr,nc)){const p=b[nr][nc];if(p){if(side(p)===by&&which.includes(p.toUpperCase()))return true;break;}nr+=dr;nc+=dc;}
    }
    return false;
  }
  function chessCheck(s,who){const k=who==='w'?'K':'k';for(let r=0;r<8;r++)for(let c=0;c<8;c++)if(s.board[r][c]===k)return chessAttack(s,r,c,other(who));return true;}
  function chessPseudo(s,r,c){
    const b=s.board,p=b[r][c],own=side(p);if(!own)return [];
    const moves=[], push=(rr,cc,extras={})=>{if(inside(rr,cc)&&side(b[rr][cc])!==own&&b[rr][cc].toLowerCase()!=='k')moves.push({fr:r,fc:c,tr:rr,tc:cc,...extras});};
    const kind=p.toUpperCase(),dir=own==='w'?-1:1;
    if(kind==='P'){
      if(inside(r+dir,c)&&!b[r+dir][c]){push(r+dir,c);if(r===(own==='w'?6:1)&&!b[r+2*dir][c])push(r+2*dir,c);}
      for(const dc of [-1,1])if(inside(r+dir,c+dc)){
        const target=b[r+dir][c+dc];if(target&&side(target)!==own)push(r+dir,c+dc);
        if(!target&&s.ep&&eq(s.ep,[r+dir,c+dc])&&b[r][c+dc]&&(b[r][c+dc].toUpperCase()==='P')&&side(b[r][c+dc])!==own)push(r+dir,c+dc,{enPassant:true});
      }
    } else if(kind==='N'){
      for(const [dr,dc] of [[1,2],[1,-2],[-1,2],[-1,-2],[2,1],[2,-1],[-2,1],[-2,-1]])push(r+dr,c+dc);
    } else if(kind==='K'){
      for(let dr=-1;dr<=1;dr++)for(let dc=-1;dc<=1;dc++)if(dr||dc)push(r+dr,c+dc);
      if(c===4&&r===(own==='w'?7:0)&&!chessCheck(s,own)){
        const enemy=other(own), flags=own==='w'?['K','Q']:['k','q'],rook=own==='w'?'R':'r';
        if(s.castle.includes(flags[0])&&b[r][7]===rook&&![5,6].some(col=>b[r][col])&&![5,6].some(col=>chessAttack(s,r,col,enemy)))push(r,6,{castle:true});
        if(s.castle.includes(flags[1])&&b[r][0]===rook&&![1,2,3].some(col=>b[r][col])&&![3,2].some(col=>chessAttack(s,r,col,enemy)))push(r,2,{castle:true});
      }
    } else {
      const directions=[];
      if(kind==='B'||kind==='Q')directions.push([1,1],[1,-1],[-1,1],[-1,-1]);
      if(kind==='R'||kind==='Q')directions.push([1,0],[-1,0],[0,1],[0,-1]);
      for(const [dr,dc] of directions){let nr=r+dr,nc=c+dc;while(inside(nr,nc)){if(side(b[nr][nc])===own)break;push(nr,nc);if(b[nr][nc])break;nr+=dr;nc+=dc;}}
    }
    return moves;
  }
  function chessApply(s,m,promotion){
    const n=clone(s),b=n.board,p=b[m.fr][m.fc],captured=b[m.tr][m.tc],own=side(p);
    b[m.fr][m.fc]='';
    if(m.enPassant)b[m.fr][m.tc]='';
    b[m.tr][m.tc]=p;
    if(m.castle&&p.toUpperCase()==='K'){
      if(m.tc===6){b[m.tr][5]=b[m.tr][7];b[m.tr][7]='';}
      else{b[m.tr][3]=b[m.tr][0];b[m.tr][0]='';}
    }
    if(p.toUpperCase()==='P'&&(m.tr===0||m.tr===7)) b[m.tr][m.tc]=own==='w'?(promotion||'Q').toUpperCase():(promotion||'q').toLowerCase();
    const forbid=flags=>{for(const flag of flags)n.castle=n.castle.replace(flag,'');};
    if(p==='K')forbid('KQ');if(p==='k')forbid('kq');
    if(p==='R'&&m.fr===7&&m.fc===0)forbid('Q');if(p==='R'&&m.fr===7&&m.fc===7)forbid('K');
    if(p==='r'&&m.fr===0&&m.fc===0)forbid('q');if(p==='r'&&m.fr===0&&m.fc===7)forbid('k');
    if(captured==='R'&&m.tr===7&&m.tc===0)forbid('Q');if(captured==='R'&&m.tr===7&&m.tc===7)forbid('K');
    if(captured==='r'&&m.tr===0&&m.tc===0)forbid('q');if(captured==='r'&&m.tr===0&&m.tc===7)forbid('k');
    n.ep=p.toUpperCase()==='P'&&Math.abs(m.tr-m.fr)===2?[(m.fr+m.tr)/2,m.fc]:null;
    n.turn=other(own);n.ply=(s.ply||0)+1;n.last=[m.fr,m.fc,m.tr,m.tc];
    return n;
  }
  function chessMoves(s,r,c){if(!inside(r,c)||side(s.board[r][c])!==s.turn)return [];return chessPseudo(s,r,c).filter(m=>!chessCheck(chessApply(s,m),s.turn));}
  function chessStatus(s){let any=false;for(let r=0;r<8&&!any;r++)for(let c=0;c<8&&!any;c++)if(side(s.board[r][c])===s.turn&&chessMoves(s,r,c).length)any=true;const check=chessCheck(s,s.turn);return any?(check?'check':'playing'):(check?'checkmate':'stalemate');}

  // American/English draughts: forward-only uncrowned pieces, mandatory jumps,
  // repeat captures with the same piece, crowning ends the turn.
  function newCheckers(){const b=Array.from({length:8},()=>Array(8).fill(''));for(let r=0;r<8;r++)for(let c=0;c<8;c++)if((r+c)%2===1){if(r<3)b[r][c]='b';if(r>4)b[r][c]='w';}return {board:b,turn:'w',forced:null,ply:0,last:null,winner:null};}
  function checkersPieceMoves(s,r,c,onlyCapture){
    const p=s.board[r][c],own=p.toLowerCase();if(!p)return [];
    const dirs=p===p.toUpperCase()?[-1,1]:[own==='w'?-1:1],out=[];
    for(const dr of dirs)for(const dc of [-1,1]){
      const nr=r+dr,nc=c+dc,jr=r+2*dr,jc=c+2*dc;
      if(inside(jr,jc)&&s.board[nr][nc]&&s.board[nr][nc].toLowerCase()!==own&&!s.board[jr][jc])out.push({fr:r,fc:c,tr:jr,tc:jc,jump:[nr,nc]});
      if(!onlyCapture&&inside(nr,nc)&&!s.board[nr][nc])out.push({fr:r,fc:c,tr:nr,tc:nc});
    }
    return out;
  }
  function checkersMoves(s,r,c){
    if(!inside(r,c)||!s.board[r][c]||s.board[r][c].toLowerCase()!==s.turn||s.winner)return [];
    if(s.forced&&!eq(s.forced,[r,c]))return [];
    let mustCapture=!!s.forced;
    if(!mustCapture)for(let rr=0;rr<8;rr++)for(let cc=0;cc<8;cc++)if(s.board[rr][cc]&&s.board[rr][cc].toLowerCase()===s.turn&&checkersPieceMoves(s,rr,cc,true).length)mustCapture=true;
    return checkersPieceMoves(s,r,c,mustCapture).filter(m=>!mustCapture||m.jump);
  }
  function checkersAvailable(s){for(let r=0;r<8;r++)for(let c=0;c<8;c++)if(s.board[r][c]&&s.board[r][c].toLowerCase()===s.turn&&checkersMoves(s,r,c).length)return true;return false;}
  function checkersApply(s,m){
    const legal=checkersMoves(s,m.fr,m.fc).find(x=>x.tr===m.tr&&x.tc===m.tc);if(!legal)return null;
    const n=clone(s),p=n.board[m.fr][m.fc],own=n.turn;
    n.board[m.fr][m.fc]='';n.board[m.tr][m.tc]=p;
    if(legal.jump)n.board[legal.jump[0]][legal.jump[1]]='';
    const crowned=p===p.toLowerCase()&&((own==='w'&&m.tr===0)||(own==='b'&&m.tr===7));
    if(crowned)n.board[m.tr][m.tc]=p.toUpperCase();
    n.forced=null;
    if(legal.jump&&!crowned&&checkersPieceMoves(n,m.tr,m.tc,true).length)n.forced=[m.tr,m.tc];
    else n.turn=other(own);
    n.ply=(s.ply||0)+1;n.last=[m.fr,m.fc,m.tr,m.tc];
    if(!n.forced&&!checkersAvailable(n))n.winner=own;
    return n;
  }

  const memoryDeck=()=>shuffle([...Array(8).keys(),...Array(8).keys()]);
  const api={new2048,slide2048,has2048Move,tttResult,tttCpu,tttCpuMove,newConnect4,c4Result,c4Drop,c4Cpu,sudokuAllowed,sudokuFinished,newChess,chessMoves,chessApply,chessCheck,chessStatus,newCheckers,checkersMoves,checkersApply,checkersAvailable,memoryDeck,shuffle};
  root.GameRules=api;
})(typeof window!=='undefined'?window:globalThis);
