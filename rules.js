const cols=['#fa5d6b','#49d698','#ffc453','#56aaff'],names=['Red','Green','Gold','Blue']
const safe=new Set([0,8,13,21,26,34,39,47])
const paths=[[1,6],[2,6],[3,6],[4,6],[5,6],[6,5],[6,4],[6,3],[6,2],[6,1],[6,0],[7,0],[8,0]]
const spin=([x,y],n)=>n?spin([14-y,x],n-1):[x,y]
const route=Array.from({length:4},(_,i)=>paths.map(p=>spin(p,i))).flat()
const jumps={2:23,7:29,16:36,21:42,28:75,35:50,47:68,60:82,73:94,86:98,26:5,32:11,44:18,53:31,59:39,66:45,79:56,88:65,93:70,97:77}
const cell=n=>{n=Math.max(1,n)-1;let row=Math.floor(n/10);return[row%2?9-n%10:n%10,9-row]}
const slot=(c,d)=>(13*c+d)%52
const xy=(c,d,i)=>d<0?spin([1.6+1.8*(i%2),1.6+1.8*Math.floor(i/2)],c):d<=50?route[slot(c,d)]:spin([d-50,7],c)
const rnd=()=>{let n;do{n=crypto.getRandomValues(new Uint8Array(1))[0]}while(n>=252);return n%6+1}
const fresh=(kind,seats,ids,custom=false)=>({kind,seats,ids,custom,turn:0,seq:0,sixes:0,rolled:0,last:0,champ:-1,history:[],log:'Roll to begin',pieces:seats.map(()=>kind==='snakes'?[0]:kind==='dash'?[0,-1,-1,-1]:[-1,-1,-1,-1]),stats:seats.map(()=>[0,0,0])})
function record(g,txt){g.log=txt;g.history.unshift(txt);g.history.length=Math.min(g.history.length,60)}
function choices(g){
 if(g.champ>=0||!g.rolled)return []
 return g.pieces[g.turn].map((p,i)=>g.kind==='snakes'?p+g.rolled<=100?i:-1:p<0?g.rolled===6?i:-1:p+g.rolled<=56?i:-1).filter(i=>i>=0)
}
function next(g,bonus){
 g.rolled=0
 if(!bonus){g.turn=(g.turn+1)%g.seats.length;g.sixes=0}
}
function roll(g,n){
 if(g.champ>=0||g.rolled||!Number.isInteger(n)||n<1||n>6)return false
 g.seq++;g.last=g.rolled=n;g.sixes=n===6?g.sixes+1:0
 let t=g.turn,s=names[g.seats[t]]+' rolled '+n
 g.stats[t][0]++
 if(g.sixes===3){record(g,s+' · third six, turn over');next(g,false)}
 else if(!choices(g).length){record(g,s+' · no move');next(g,n===6)}
 else record(g,s+' · choose a pawn')
 return true
}
function move(g,i){
 if(!choices(g).includes(i))return false
 const t=g.turn,c=g.seats[t],team=g.pieces[t],sn=g.kind==='snakes',n=g.rolled
 let d=team[i]<0?0:team[i]+n,bonus=n===6,what=names[c]+'  ·  '+n+'  ·  ',detail=d===0?'entered the board':'pawn '+(i+1)+' → '+d
 g.seq++
 if(sn){
   detail='square '+d
   if(jumps[d]){detail+=(jumps[d]>d?' ↗ ladder to ':' ↘ snake to ')+jumps[d];if(jumps[d]>d)g.stats[t][1]++;d=jumps[d]}
 }else if(d<51&&!safe.has(slot(c,d))){
   g.pieces.forEach((ps,j)=>{if(t!==j)ps.forEach((p,k)=>{
    if(p>=0&&p<=50&&slot(g.seats[j],p)===slot(c,d)){
     ps[k]=-1;g.stats[t][1]++;bonus=true;detail='captured '+names[g.seats[j]]
    }
   })})
 }else if(d===56){bonus=true;detail='made it home';g.stats[t][2]++}
 team[i]=d
 if(sn?d===100:g.stats[t][2]>=(g.kind==='dash'?1:4)){g.champ=t;g.rolled=0;detail+=' · wins!'}
 else next(g,bonus)
 record(g,what+detail);return true
}
function cpuPick(g){
 let t=g.turn,c=g.seats[t],score=i=>{
 const p=g.pieces[t][i],d=p<0?0:p+g.rolled,k=slot(c,d)
 if(d===56)return 200
 if(d<51&&!safe.has(k)&&g.pieces.some((pieces,j)=>j!==t&&pieces.some(n=>n>=0&&n<51&&slot(g.seats[j],n)===k)))return 150
 return (p<0?62:d)+(safe.has(k)?28:0)
 };return choices(g).sort((a,b)=>score(b)-score(a))[0]
}
function newDeck(){return {q:[[],[],[],[]],seen:{}}}
function schedule(g,deck,msg){
 if(!g.custom||g.champ>=0||msg.type!=='schedule'||!g.seats.includes(msg.color)||!Array.isArray(msg.plan)||![0,1,6].includes(msg.plan.length)||!msg.plan.every(n=>Number.isInteger(n)&&n>=1&&n<=6)||!Number.isSafeInteger(msg.serial)||msg.serial<1||!/^[0-9a-f]{16}$/.test(msg.from))return false
 if(msg.serial>(deck.seen[msg.from]||0)){deck.q[msg.color]=msg.plan.slice();deck.seen[msg.from]=msg.serial}
 return true
}
function tapRoll(g,deck,random=rnd){
 if(g.champ>=0||g.rolled)return false
 const q=deck.q[g.seats[g.turn]]
 return roll(g,g.custom&&q.length?q.shift():random())
}
