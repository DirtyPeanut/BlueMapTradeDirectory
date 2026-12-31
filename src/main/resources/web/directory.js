'use strict';
const $=id=>document.getElementById(id);
let data, failed=false, focusKey=location.hash.slice(1), villagers=focusKey?focusKey.startsWith('v'):new URLSearchParams(location.search).get('tab')==='villagers';
function el(tag,text,cls){
 const n=document.createElement(tag);
 if(text!=null)n.textContent=text;
 if(cls)n.className=cls;
 return n;
}
function age(ms){
 const seconds=Math.max(0,Math.floor((Date.now()-ms)/1000));
 return seconds<60?'just now':seconds<3600?Math.floor(seconds/60)+' min ago':new Date(ms).toLocaleString();
}
function displayInfo(i){
 if(!['potion','splash_potion','lingering_potion','tipped_arrow'].includes(i.id))return i.info;
 return i.info.map(line=>line.replace(/ (\d+:\d{2}|∞)$/,(_,time)=>time==='0:00'?'':' ('+time+')'));
}
// Java 26.3 MobEffects colors. Each amplifier contributes its level in shares.
const effectColors={speed:0x33ebff,
 slowness:0x8bafe0,
 haste:0xd9c043,
 mining_fatigue:0x4a4217,
 strength:0xffc700,
 instant_health:0xf82423,
 instant_damage:0xa9656a,
 jump_boost:0xfdff84,
 nausea:0x551d4a,
 regeneration:0xcd5cab,
 resistance:0x9146f0,
 fire_resistance:0xff9900,
 water_breathing:0x98dac0,
 invisibility:0xf6f6f6,
 blindness:0x1f1f23,
 night_vision:0xc2ff66,
 hunger:0x587653,
 weakness:0x484d48,
 poison:0x87a363,
 wither:0x736156,
 health_boost:0xf87d23,
 absorption:0x2552a5,
 saturation:0xf82423,
 glowing:0x94a061,
 levitation:0xceffff,
 luck:0x59c106,
 unluck:0xc0a44d,
 slow_falling:0xf3cfb9,
 conduit_power:0x1dc2d1,
 dolphins_grace:0x88a3be,
 bad_omen:0x0b6138,
 hero_of_the_village:0x44ff44,
 darkness:0x292721,
 trial_omen:0x16a6a6,
 raid_omen:0xde4058,
 wind_charged:0xbdc9ff,
 weaving:0x78695a,
 oozing:0x99ffa3,
 infested:0x8c9b8c,
 breath_of_the_nautilus:0x00ffee};
function potionTint(i,model=i.id){
 if(!['potion','splash_potion','lingering_potion','tipped_arrow'].includes(model))return;
 if(Number.isInteger(i.tint)&&i.tint>=0&&i.tint<=0xffffff)return '#'+i.tint.toString(16).padStart(6,'0');
 const rgb=[0,0,0];
 let weight=0;
 for(const line of i.info){
  const m=line.match(/^(.+?) (\d+) (?:\d+:\d{2}|∞)$/);
  if(!m)continue;
  const color=effectColors[m[1].toLowerCase().replaceAll(' ','_')];
  if(!Number.isInteger(color))continue;
  const level=Number(m[2]);
  weight+=level;
  for(let j=0;j<3;j++)rgb[j]+=level*((color>>(16-8*j))&255);
 }
 if(weight)return '#'+rgb.map(c=>Math.floor(c/weight).toString(16).padStart(2,'0')).join('');
}
let tradeIcons;
async function loadIcons(){
 const res=await fetch('items.json',{cache:'no-store',signal:AbortSignal.timeout(5000)});
 if(!res.ok)throw Error();
 const ids=await res.json(), atlas=new Image();
 atlas.src='atlas.png';
 await atlas.decode();
 const cols=atlas.width/32,rows=atlas.height/32;
 if(!Array.isArray(ids)||!Number.isInteger(cols)||!Number.isInteger(rows)||ids.length>cols*rows)throw Error();
 tradeIcons={ids:Object.fromEntries(ids.map((id,n)=>[id,n])),cols,rows};
 $('books').querySelector('.icon')?.remove();
 $('books').prepend(item({id:'enchanted_book',count:1}).querySelector('.icon'));
 render();
}
function unit(i,e){
 return e?.kind==='Villager'?(i.id==='emerald'?1:0):i.value||0;
}
function item(i,e,unitPrice=null){
 const model=Number.isInteger(tradeIcons?.ids[i.model])?i.model:i.id;
 const name=unitPrice===null&&i.id==='enchanted_book'?'Enchanted Book':i.name;
 const box=el('div',null,'item'), img=el('i',null,'icon'), label=el('span',i.count===1?name:name+' ('+i.count+')');
 img.setAttribute('aria-hidden','true');
 if(typeof tradeIcons!=='undefined'){
  const {ids,cols,rows}=tradeIcons;
  const n=ids[model];
  if(Number.isInteger(n)){
   img.style.backgroundSize=cols*100+'% '+rows*100+'%';
   img.style.backgroundPosition=(n%cols)*100/Math.max(1,cols-1)+'% '+Math.floor(n/cols)*100/Math.max(1,rows-1)+'%';
  }else img.hidden=true;
 }else img.hidden=true;
 const tint=potionTint(i,model);
 if(tint){
  img.classList.add('brewed',model);
  img.style.setProperty('--tint',tint);
 }
 // Older snapshots predate the explicit flag. Never override a recorded false.
 const glint=i.glint??(i.id==='enchanted_book'||i.info?.some(line=>/ \d+$/.test(line)));
 if(!img.hidden&&glint){
  const shine=el('span',null,'glint');
  if(!tint){
   shine.style.maskSize=img.style.backgroundSize;
   shine.style.maskPosition=img.style.backgroundPosition;
  }
  img.append(shine);
 }
 if(unitPrice!==null&&img.hidden)label.textContent=unitPrice+' '+name;
 // Only trade rows have a merchant. Item headings always show the name.
 if((unitPrice!==null||(e&&unit(i,e)))&&!img.hidden){
  box.classList.add('currency');
  label.textContent=unitPrice??i.count;
  box.title=label.textContent+' '+name;
  box.setAttribute('role','img');
  box.setAttribute('aria-label',box.title);
 }
 box.append(img,label);return box;
}
function row(...nodes){
 const line=el('div',null,'row');line.append(...nodes);return line;
}
const options=typeof directoryOptions==='undefined'?{}:directoryOptions;
const areaRadius=options.grouping||64;
function center(group,axis){
 return group.reduce((sum,v)=>sum+v[axis],0)/group.length;
}
function nearby(entries,homes=[]){
 const named=new Map(),clusters=[];
 const sorted=entries.slice().sort((a,b)=>a.map.localeCompare(b.map)||a.x-b.x||a.z-b.z||a.key.localeCompare(b.key));
 // The registry guarantees disjoint Homes in each world.
 for(const v of sorted){
  const h=homes.find(h=>v.map===h.map&&Math.hypot(v.x-h.x,v.z-h.z)<=h.radius);
  if(!h){
   const last=clusters.at(-1);
   if(last&&last.map===v.map&&last.x===v.x&&last.z===v.z)last.members.push(v);
   else clusters.push({members:[v],map:v.map,x:v.x,z:v.z});
   continue;
  }
  if(!named.has(h))named.set(h,Object.assign([],{home:h.label}));
  named.get(h).push(v);
 }
 // Cache each cluster's closest eligible partner to its right. Merging
 // changes only the two participating clusters. Preserve sorted tie order.
 function consider(a,b){
  if(a.map!==b.map)return;
  const dx=a.x-b.x,dz=a.z-b.z;
  const distance=Math.hypot(dx,dz);
  if(distance>2*areaRadius||distance>a.distance||
     distance===a.distance&&b.order>=a.partner.order)return;
  const n=a.members.length+b.members.length;
  const x=(a.sx+b.sx)/n,z=(a.sz+b.sz)/n;
  const outside=v=>Math.hypot(v.x-x,v.z-z)>areaRadius;
  if(a.members.some(outside)||b.members.some(outside))return;
  a.partner=b;a.distance=distance;
 }
 for(const [order,a] of clusters.entries()){
  a.order=order;a.sx=a.x*a.members.length;a.sz=a.z*a.members.length;
 }
 for(;;){
  let best;
  for(let i=0;i<clusters.length;i++){
   const a=clusters[i];
   if(a.distance===undefined){
    a.distance=Infinity;a.partner=null;
    for(let j=i+1;j<clusters.length;j++)consider(a,clusters[j]);
   }
   if(a.partner&&(!best||a.distance<best.distance))best=a;
  }
  if(!best)break;
  const other=best.partner;
  clusters.splice(clusters.indexOf(other),1);
  best.members=best.members.concat(other.members);
  best.sx+=other.sx;best.sz+=other.sz;
  best.x=best.sx/best.members.length;best.z=best.sz/best.members.length;
  best.distance=undefined;
  for(const a of clusters){
   if(a.partner===best||a.partner===other)a.distance=undefined;
   else if(a.order<best.order)consider(a,best);
  }
 }
 const areas=[...named.values(),...clusters.map(c=>c.members)];
 for(const area of areas)area.sort((a,b)=>a.name.localeCompare(b.name)||a.x-b.x||a.z-b.z);
 return areas.sort((a,b)=>a[0].map.localeCompare(b[0].map)||b.length-a.length);
}
// Keep each browser history entry independent of fresh map and guide links.
const saved=history.state?.directory;
const defaultHint=$('query').placeholder;
const expanded=new Set(saved?.expanded||[]);
let itemsTab=!focusKey&&new URLSearchParams(location.search).get('tab')==='items';
function itemDirection(params){
 const side=params.get('side');
 return side==='buy'||side==='sell'?side:'all';
}
$('direction').value=itemDirection(new URLSearchParams(location.search));
let booksTab=!focusKey&&new URLSearchParams(location.search).get('tab')==='books';
$('query').value=saved?.query??new URLSearchParams(location.search).get('q')??'';
$('kind').value=saved?.kind||'';
$('books').prepend(item({id:'enchanted_book',count:1}).querySelector('.icon'));
function remember(){
 if(itemsTab){
  const params=new URLSearchParams({tab:'items'});
  if($('direction').value!=='all')params.set('side',$('direction').value);
  if($('query').value.trim())params.set('q',$('query').value);
  history.replaceState(history.state,'','?'+params);
 }
 history.replaceState({directory:{query:$('query').value,kind:$('kind').value,expanded:[...expanded]}},'');
}
function trackArea(area){
 for(const key of area.dataset.members.split(' '))area.open?expanded.add(key):expanded.delete(key);
}
// The native toggle event can arrive after a quick refresh.
new MutationObserver(records=>{
 for(const {target} of records)if(target.isConnected&&target.matches('details.area'))trackArea(target);
 remember();
}).observe($('results'),{subtree:true,attributes:true,attributeFilter:['open']});
function mapLink(label,map,x,y,z){
 const link=el('a',label);
 link.href='../#'+encodeURIComponent(options.maps?.[map]||map)+':'+[x,y,z].join(':')+':85:0:0:0:0:flat';
 link.target='_blank';link.rel='noopener';link.title='View on BlueMap';
 return link;
}
const statusIcons={
 'Closed':['closed','M6 10V7a6 6 0 0 1 12 0v3M4 10h16v12H4zM12 15v2'],
 'Stock unknown':['unknown','M22 12a10 10 0 1 1-20 0 10 10 0 1 1 20 0M9 9a3 3 0 1 1 4 3c-1 .4-1 1-1 2M12 17v.1'],
 'Sold out':['sold','M22 12a10 10 0 1 1-20 0 10 10 0 1 1 20 0M7 12h10']
};
const tip=el('div',null,'stock-tip');
tip.hidden=true;
tip.setAttribute('role','tooltip');
document.body.append(tip);
function hideTip(){tip.hidden=true}
document.addEventListener('keydown',event=>{if(event.key==='Escape')hideTip()});
document.addEventListener('pointerdown',event=>{if(!event.target.closest('.stock'))hideTip()});
window.addEventListener('scroll',hideTip,true);
window.addEventListener('resize',hideTip);
function stockState(e,o){
 return e.open===false?'Closed':!e.seen||typeof o.soldOut!=='boolean'?'Stock unknown':
  o.soldOut?'Sold out':null;
}
function addStock(parent,e,o){
 const state=stockState(e,o);
 if(!state)return;
 const [kind,path]=statusIcons[state];
 const button=el('button',null,'stock '+kind);
 button.type='button';
 button.setAttribute('aria-label',state);
 const ns='http://www.w3.org/2000/svg';
 const svg=document.createElementNS(ns,'svg'),shape=document.createElementNS(ns,'path');
 svg.setAttribute('viewBox','0 0 24 24');
 svg.setAttribute('aria-hidden','true');
 shape.setAttribute('d',path);
 svg.append(shape);button.append(svg);
 function show(){
  tip.textContent=state;
  tip.hidden=false;
  const r=button.getBoundingClientRect(),x=r.left+r.width/2;
  const left=Math.max(6,Math.min(x-tip.offsetWidth/2,innerWidth-tip.offsetWidth-6));
  tip.style.left=left+'px';
  tip.style.top=(r.top>tip.offsetHeight+10?r.top-tip.offsetHeight-5:r.bottom+5)+'px';
 }
 button.onfocus=button.onclick=show;
 button.onblur=hideTip;
 button.onpointerenter=event=>{if(event.pointerType==='mouse')show()};
 button.onpointerleave=event=>{if(event.pointerType==='mouse')hideTip()};
 parent.append(button);
}
function payment(offer,e){
 const pay=el('div',null,'side');
 offer.pay.forEach((i,n)=>{if(n&&!(unit(i,e)&&unit(offer.pay[n-1],e)))pay.append(el('span','+'));pay.append(item(i,e))});
 return pay;
}
function variant(i){
 return [i.id,i.name,i.info,i.model??null,i.tint??null];
}
function baseCurrency(e){
 return e.kind==='Villager'?{id:'emerald',name:'Emerald',info:[]}:data.baseCurrency;
}
function quote(e,offer,product,selling){
 const base=baseCurrency(e);
 const payment=selling?[offer.get]:offer.pay;
 const amount=payment.reduce((n,i)=>n+i.count*unit(i,e),0);
 // A unit price requires a single product and a payment entirely in one currency.
 if(!amount||!base)return {kind:'barter'};
 if(payment.some(i=>!unit(i,e))||(selling&&offer.pay.length!==1))return {kind:'mixed'};
 return {kind:'priced',base,each:amount/product.count,currency:JSON.stringify(variant(base))};
}
function orderOffers(rows,selling){
 // Keep unlike currencies together in first-seen order without comparing their values.
 const currencies=new Map();
 for(const {price} of rows){
  if(price.kind==='priced'&&!currencies.has(price.currency))currencies.set(price.currency,currencies.size);
 }
 const rank=price=>price.kind==='priced'?currencies.get(price.currency):currencies.size+(price.kind==='barter'?1:0);
 rows.sort((a,b)=>rank(a.price)-rank(b.price)||a.stock-b.stock||
  (a.price.kind==='priced'?(a.price.each-b.price.each)*(selling?-1:1):0)||a.merchant.localeCompare(b.merchant));
}
// Apply the same item IDs and numeric enchantment levels across tabs and deep links.
function searchTerms(){
 return $('query').value.toLowerCase().replaceAll('_',' ').trim().replace(/\s+/g,' ').split(/ (?![0-9]+(?: |$))/);
}
function matchesTerms(source,words){
 const text=source.toLowerCase().replaceAll('_',' ').replace(/\s+/g,' ');
 return words.every(term=>{
  if(!/[0-9]$/.test(term))return text.includes(term);
  for(let i=text.indexOf(term);i>=0;i=text.indexOf(term,i+1)){
   if(!/[0-9]/.test(text[i+term.length])&&(!/^[0-9]/.test(term)||!/[0-9]/.test(text[i-1])))return true;
  }
  return false;
 });
}
function itemList(words){
 if(!words[0])return el('div','Enter an item or enchantment to compare offers.','empty');
 const scope=JSON.stringify([$('direction').value,words]);
 const open=new Set();
 for(const card of $('results').querySelectorAll('details.comparison[open]')){
  if(card.dataset.scope===scope)open.add(card.dataset.variant);
 }
 const direction=$('direction').value,groups=new Map();
 const sides=direction==='all'?['buy','sell']:[direction];
 for(const area of [...data.areas,...data.shopAreas])for(const e of area){
  const merchant=[e.owner,e.name].filter(Boolean).join(' / ')||e.kind;
  for(const offer of e.offers)for(const side of sides){
   const selling=side==='sell',seen=new Set();
   for(const product of selling?offer.pay:[offer.get]){
    const source=[product.id.replaceAll('_',' '),product.name,...product.info].join(' ').toLowerCase();
    if(!matchesTerms(source,words))continue;
    const price=quote(e,offer,product,selling);
    const key=JSON.stringify(variant(product));
    if(seen.has(key))continue;
    seen.add(key);
    if(!groups.has(key))groups.set(key,{key,product,source,buy:[],sell:[]});
    const stock=[null,'Stock unknown','Sold out','Closed'].indexOf(stockState(e,offer));
    groups.get(key)[side].push({e,offer,merchant,place:area.home||options.labels?.[e.map]||e.map,price,stock});
   }
  }
 }
 if(!groups.size)return el('div',direction==='all'?'No matching items.':'No matching items to '+direction+'.','empty');
 const fragment=document.createDocumentFragment();
 const ordered=[...groups.values()].sort((a,b)=>a.product.name.localeCompare(b.product.name)||a.source.localeCompare(b.source));
 for(const group of ordered){
  const {key,product,buy,sell}=group,count=buy.length+sell.length;
  const card=el('details',null,'comparison'),summary=el('summary'),heading=el('h2');
  card.dataset.scope=scope;
  card.dataset.variant=key;
  card.open=open.has(key);
  heading.append(item({...product,count:1}));
  if(product.info.length)heading.append(el('span',displayInfo(product).join(', ')));
  summary.append(heading,el('small',count+(count===1?' offer':' offers')));
  card.append(summary);
  for(const side of sides){
   const rows=group[side];
   if(!rows.length)continue;
   const selling=side==='sell';
   if(direction==='all')card.append(el('h3',selling?'You sell':'You buy'));
   orderOffers(rows,selling);
   appendDeals(card,rows,selling);
  }
  fragment.append(card);
 }
 return fragment;
}
function appendDeals(card,rows,selling){
 for(const {e,offer,place,merchant,price} of rows){
  const line=el('div',null,'deal'),who=el('div'),link=el('a',merchant);
  link.href=location.pathname+'#'+encodeURIComponent(e.key);
  who.append(link);addStock(who,e,offer);
  who.append(mapLink(place+' ('+[e.x,e.y,e.z].join(', ')+')',e.map,e.x,e.y,e.z));
  const pay=payment(offer,e),get=item(offer.get,e);
  const trade=el('div',null,'exchange');
  trade.append(pay,el('span','→'),get);
  const detail=(selling?[offer.get]:offer.pay).filter(i=>i.info.length).map(i=>i.name+' '+displayInfo(i).join(', '));
  if(detail.length)trade.append(el('small',detail.join(', ')));
  const rate=el('div',null,'rate');
  if(price.kind==='priced'){
   const value=price.each.toLocaleString(undefined,{maximumFractionDigits:4});
   rate.append(item(price.base,e,value),el('small','each'));
  }
  line.append(who,trade,rate);card.append(line);
 }
}
function bookPrice(e,offer){
 const amount=offer.pay.reduce((sum,i)=>sum+i.count*unit(i,e),0);
 if(!amount)return {rank:2,group:'',each:0};
 const base=baseCurrency(e)||offer.pay.find(i=>unit(i,e)===1);
 const extras=offer.pay.filter(i=>!unit(i,e)).map(i=>[variant(i),i.count]);
 // Compare librarian prices only when the additional requirements match.
 const group=JSON.stringify([base?variant(base):null,extras,extras.length?offer.get.count:1]);
 return {rank:extras.length?1:0,group,each:amount/offer.get.count};
}
function listedBook(offer){
 return offer.get.id==='enchanted_book'&&!offer.soldOut;
}
function availableTabs(entries){
 const tabs=new Set();
 for(const e of entries){
  if(!e.offers?.length)continue;
  tabs.add(e.kind==='Villager'?'villagers':'shops');
  tabs.add('items');
  if(e.open!==false&&e.offers.some(listedBook))tabs.add('books');
 }
 return tabs;
}
function bookList(words){
 const groups=new Map();
 for(const area of [...data.areas,...data.shopAreas])for(const e of area){
  if(e.open===false)continue;
  const place=area.home||options.labels?.[e.map]||({world:'Overworld',world_nether:'Nether',world_the_end:'The End'})[e.map]||e.map;
  const shop=[e.owner,e.name].filter(Boolean).join(' / ');
  for(const offer of e.offers){
   if(!listedBook(offer))continue;
   const info=offer.get.info,price=bookPrice(e,offer);
   for(const line of info.length?info:['Unknown enchantment']){
    const match=line.match(/^(.+?) (\d+)$/);
    const name=match?match[1]:line,level=match?Number(match[2]):0;
    const source=[line,shop,place,e.map,e.x,e.y,e.z,...offer.pay.map(i=>i.name)].join(' ');
    if(!matchesTerms(source,words))continue;
    if(!groups.has(name))groups.set(name,[]);
    groups.get(name).push({e,offer,level,price,shop,place,other:info.filter(x=>x!==line)});
   }
  }
 }
 if(!groups.size)return el('div','No enchanted books match this view.','empty');
 const table=el('table',null,'book-list');
 table.setAttribute('aria-label','Enchanted book trades');
 const header=table.createTHead().insertRow();
 for(const heading of ['Enchantment','Level','Location','Cost'])header.append(el('th',heading));
 for(const [name,offers] of [...groups].sort(([a],[b])=>a.localeCompare(b))){
  const body=table.createTBody();
  offers.sort((a,b)=>b.level-a.level||a.price.rank-b.price.rank||
   a.price.group.localeCompare(b.price.group)||a.price.each-b.price.each||a.e.key.localeCompare(b.e.key));
  for(const {e,offer,level,shop,place,other} of offers){
   const tr=body.insertRow();
   if(body.rows.length===1){
    const title=el('th',name);
    title.scope='rowgroup';title.rowSpan=offers.length;tr.append(title);
   }
   const rank=tr.insertCell();
   rank.textContent=level||'—';rank.className='rank';
   const location=tr.insertCell();
   if(e.kind!=='Villager')location.append(el('small',shop));
   location.append(mapLink(place+' ('+[e.x,e.y,e.z].join(', ')+')',e.map,e.x,e.y,e.z));
   const cost=tr.insertCell();
   addStock(location,e,offer);
   cost.append(payment(offer,e));
   if(offer.get.count>1)cost.append(el('small','For '+offer.get.count+' books'));
   for(const i of offer.pay)if(i.info.length)cost.append(el('small',i.name+': '+displayInfo(i).join(', ')));
   if(other.length)cost.append(el('small','Also includes '+other.join(', ')));
  }
 }
 return table;
}
function matchesOffer(home,title,e,o,words){
 const source=[home,title,e.kind,e.map,...[...o.pay,o.get].flatMap(i=>[i.id.replaceAll('_',' '),i.name,...i.info])].join(' ');
 return matchesTerms(source,words);
}
function anyMatch(groups,words){
 return groups.some(group=>group.some(e=>e.offers.some(o=>
  matchesOffer(group.home,[e.owner,e.name].filter(Boolean).join(' / '),e,o,words))));
}
function render(){
 hideTip();
 for(const area of $('results').querySelectorAll('details.area')){
  trackArea(area);
 }
 if(!data)return;
 const tabs=data.tabs;
 $('tabs').hidden=$('filters').hidden=!tabs.size;
 for(const id of ['shops','villagers','items','books'])$(id).hidden=!tabs.has(id);
 $('sync').style.marginLeft='auto';
 $('sync').textContent=(failed?'Connection lost. Last update ':'Updated ')+age(data.updated);
 if(!tabs.size){
  $('clear').hidden=true;
  $('results').replaceChildren(el('div','No trades listed yet.','empty'));
  return;
 }
 const active=itemsTab?'items':booksTab?'books':villagers?'villagers':'shops';
 if(!tabs.has(active)){
  booksTab=itemsTab=false;
  villagers=!tabs.has('shops');
  focusKey='';
  $('kind').value='';
  const url=new URL(location.href);
  url.hash='';
  url.searchParams.delete('side');
  url.searchParams.set('tab',villagers?'villagers':'shops');
  history.replaceState(history.state,'',url);
 }

 $('shops').setAttribute('aria-pressed',String(!villagers&&!booksTab&&!itemsTab));
 $('villagers').setAttribute('aria-pressed',String(villagers));
 $('kind').hidden=villagers||booksTab||itemsTab;
 $('direction').hidden=!itemsTab;
 $('query').placeholder=itemsTab?'Find an item or enchantment':defaultHint;
 $('items').setAttribute('aria-pressed',String(itemsTab));
 $('books').setAttribute('aria-pressed',String(booksTab));
 if($('guide'))$('guide').hidden=villagers||booksTab||itemsTab;
 $('clear').hidden=!focusKey;
 const words=searchTerms();
 if(itemsTab||booksTab){
  $('results').replaceChildren(itemsTab?itemList(words):bookList(words));
  return;
 }
 const fragment=document.createDocumentFragment();
 let found=0;
 const groups=villagers?data.areas:data.shopAreas;
 for(const group of groups){
 const home=group.home||'';
 let container=fragment;
 const names=new Set();
 let caption;
 for(const e of group){
  if((e.kind==='Villager')!==villagers||focusKey&&e.key!==focusKey||!villagers&&$('kind').value&&e.kind!==$('kind').value)continue;
  const title=[e.owner,e.name].filter(Boolean).join(' / ')||'Shop '+e.key.slice(1);
  const offers=e.offers.filter(o=>matchesOffer(home,title,e,o,words));
  if(!offers.length&&(!focusKey||e.offers.length))continue;
  found++;
  const card=el('article'), top=el('div',null,'merchant'),who=el('div');
  who.append(el('b',title));
  const dimension=options.labels?.[e.map]||({world:'Overworld',world_nether:'Nether',world_the_end:'The End'})[e.map]||e.map;
  if(!focusKey&&!caption){
   const coord=axis=>Math.round(center(group,axis));
   const x=coord('x'),z=coord('z');
   const area=el('details',null,'area'),summary=el('summary');
   caption=el('span');
   const location=mapLink(dimension+' near '+x+', '+z,e.map,x,coord('y'),z);
   if(home){
    const heading=el('span',home);
    heading.style.overflowWrap='anywhere';
    caption=el('small');caption.style.display='block';
    heading.append(caption);summary.append(heading,location);
   }else summary.append(caption,location);
   area.open=group.some(v=>expanded.has(v.key));
   area.dataset.members=group.map(v=>v.key).join(' ');
   area.append(summary);fragment.append(area);container=area;
  }
  if(caption){
   names.add(villagers?e.name:home?(e.name||'Shop '+e.key.slice(1,9)):title);
   caption.textContent=[...names].join(', ');
  }
  const link=mapLink(dimension+' ('+[e.x,e.y,e.z].join(', ')+')',e.map,e.x,e.y,e.z);
  const locationInfo=el('div',null,'location');
  locationInfo.append(link);
  if(e.seen)locationInfo.append(el('small','Last Seen '+age(e.seen)));
  top.append(who,locationInfo);card.append(top);
  const hasDetails=offers.some(o=>[...o.pay,o.get].some(i=>i.info.length));
  const columns=['You pay','You get'];
  if(hasDetails){card.classList.add('enchanted');columns.push('Enchantments & Effects')}
  const head=row(...columns.map(s=>el('span',s)));
  head.classList.add('head');card.append(head);
  for(const o of offers){
   const result=el('div',null,'trade-result');
   result.append(item(o.get,e));
   addStock(result,e,o);
   const trade=row(payment(o,e),result);
   if(hasDetails){
    const details=el('div',null,'enchantments');
    for(const i of [...o.pay,o.get]){
     for(const line of displayInfo(i))details.append(el('div',i===o.get?line:'Pay with '+i.name+': '+line));
    }
    trade.append(details);
   }
   card.append(trade);
  }
  if(!offers.length)card.append(el('p','No listed trades yet.','empty'));
  container.append(card);
 }
 }
 if(!found&&!focusKey&&words[0]&&(!villagers||!$('shops').hidden)&&anyMatch(villagers?data.shopAreas:data.areas,words)){
  const switchTab=el('button',villagers?'Show matching player shops':'Show matching villagers');
  switchTab.onclick=()=>reset(!villagers);
  fragment.append(switchTab);
 }else if(!found)fragment.append(el('div',focusKey?'This merchant has no matching trades.':$('query').value||!villagers&&$('kind').value?'No matches. Try another search or filter.':villagers?'No locked villagers recorded yet. Visit a trading hall to add its villagers.':'No player trades listed yet.','empty'));
 $('results').replaceChildren(fragment);
}
function reset(tab,books=false,items=false){
 itemsTab=items;
 booksTab=books;
 villagers=tab;focusKey='';history.replaceState(null,'',location.pathname+(books?'?tab=books':tab?'?tab=villagers':''));
 $('kind').value='';
 render();remember();
}
$('shops').onclick=()=>reset(false);$('villagers').onclick=()=>reset(true);
$('clear').onclick=()=>{$('query').value='';reset(villagers)};
window.addEventListener('hashchange',()=>{
 focusKey=location.hash.slice(1);
 villagers=focusKey?focusKey.startsWith('v'):new URLSearchParams(location.search).get('tab')==='villagers';
 booksTab=!focusKey&&new URLSearchParams(location.search).get('tab')==='books';
 const params=new URLSearchParams(location.search);
 itemsTab=!focusKey&&params.get('tab')==='items';
 $('direction').value=itemDirection(params);
 $('kind').value='';
 $('query').value=itemsTab?params.get('q')||'':'';
 render();remember();
});
$('books').onclick=()=>reset(false,true);
$('items').onclick=()=>reset(false,false,true);
for(const k of ['query','kind','direction'])$(k).oninput=()=>{render();remember()};
// A stock refresh replaces offer objects, even when every location is unchanged.
function groupFeed(next,previous){
 // Recheck availability even when only the stock or offers changed.
 if(next.shopsEnabled===false)next.entries=next.entries.filter(e=>e.kind==='Villager');
 next.tabs=availableTabs(next.entries);
 const layout=JSON.stringify([next.homes,next.entries.map(e=>[e.key,e.kind,e.name,e.map,e.x,e.z])]);
 next.layout=layout;
 if(previous?.layout===layout){
  const current=new Map(next.entries.map(e=>[e.key,e]));
  const refresh=g=>Object.assign(g.map(e=>current.get(e.key)),{home:g.home});
  next.areas=previous.areas.map(refresh);
  next.shopAreas=previous.shopAreas.map(refresh);
 }else{
  next.areas=nearby(next.entries.filter(e=>e.kind==='Villager'),next.homes);
  next.shopAreas=nearby(next.entries.filter(e=>e.kind!=='Villager'),next.homes);
 }
}
async function poll(){
 if(!tradeIcons)loadIcons().catch(()=>{});
 try{
  const res=await fetch('trades.json',{cache:'no-store',signal:AbortSignal.timeout(12000)});
  if(!res.ok)throw Error();
  const next=await res.json();
  if(!Array.isArray(next.entries))throw Error();
  groupFeed(next,data);
  if(!data&&!focusKey&&!booksTab&&!saved&&!new URLSearchParams(location.search).has('tab')&&$('query').value.trim()){
   const words=searchTerms();
   if(!anyMatch(next.shopAreas,words)&&anyMatch(next.areas,words)){
    villagers=true;
    const url=new URL(location.href);url.searchParams.set('tab','villagers');
    history.replaceState(history.state,'',url);
   }
  }
  data=next;failed=false;
 }catch{failed=true;$('sync').textContent='Directory unavailable. Retrying shortly.'}
 render();setTimeout(poll,(options.poll||15)*1000);
}
render();poll();
