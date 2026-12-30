const {chromium}=require('playwright'),assert=require('node:assert/strict'),path=require('node:path'),fs=require('node:fs');
(async()=>{
const root='tradedirectory';
const browser=await chromium.launch({channel:'chrome',headless:true});
try {
const page=await browser.newPage({hasTouch:true});
let serveIcons=true;
const errors=[];page.on('pageerror',err=>errors.push(err.message));
const now=Date.now();
const item=(id,name,count,info=[])=>({id,name,count,info});
const gem={...item('emerald','Emerald',18),value:1}, dia=item('diamond','Diamond',1);
const make=(key,kind,pay,get,seen=now)=>({key,kind,name:'<b>Merchant</b>',owner:'Steve',map:'world',x:-32,y:69,z:201,open:true,seen,offers:[{pay:[pay],get,soldOut:false}]});
const data={updated:now,entries:[make('s1','Buying',dia,gem),make('s2','Selling',gem,item('potion','Potion',1,['Night Vision 1 8:14']),now-80000),make('v2','Villager',gem,item('enchanted_book','Enchanted Book',1,['Mending 1']))]};
await page.route('**/*',r=>{
 const u=new URL(r.request().url());
 if(u.hostname!=='test.local')return r.abort();
 const file=path.basename(u.pathname);
 if(file==='trades.json')return r.fulfill({json:data});
 if(file==='items.json'&&!serveIcons)return r.fulfill({status:404});
 if(file==='items.json')return r.fulfill({json:['emerald','emerald_block','diamond','gold_ingot','potion','enchanted_book','book','gold_block','brick']});
 if(file==='atlas.png'||file.startsWith('layer-'))return r.fulfill({contentType:'image/svg+xml',body:'<svg xmlns="http://www.w3.org/2000/svg" width="128" height="96"><rect width="128" height="96" fill="green"/></svg>'});
 if(!['trades.html','directory.css','directory.js','map.js'].includes(file))return r.abort();
 return r.fulfill({path:path.join(__dirname,'../src/main/resources/web',file)});
});
const base='http://test.local/'+root+'/trades.html';
await page.goto(base+'?q=mending');await page.waitForSelector('summary');
assert.equal(await page.getAttribute('#villagers','aria-pressed'),'true');
await page.click('#shops');
assert.equal(await page.inputValue('#query'),'mending');
await page.getByRole('button',{name:'Show matching villagers'}).click();
assert.match(await page.locator('article').textContent(),/Mending/);
await page.click('#books');
assert.equal(await page.inputValue('#query'),'mending');
assert.match(await page.locator('tbody').textContent(),/Mending/);
console.log('PASS direct searches find villager-only offers and retain the query across tabs');
await page.goto(base+'?q=night+vision');await page.waitForSelector('summary');
assert.equal(await page.inputValue('#query'),'night vision');
assert.equal(await page.locator('article').count(),1);
await page.goto(base);await page.waitForSelector('summary',{timeout:5000});
assert.equal(await page.locator('details').count(),1);
assert.equal(await page.locator('details[open]').count(),0);
assert.match(await page.locator('summary').innerText(),/Steve/);
await page.click('summary span');
assert.deepEqual(await page.evaluate(()=>{
 const groups=(points,homes=[])=>nearby(points.map(([x,z=0,map='world'],i)=>({key:String(i),x,z,map,name:'Farmer',kind:'Villager'})),homes).map(g=>g.length);
 const h={map:'world',x:0,z:0,radius:64,label:'Home'};
 return [
  groups([[0],[128],[0,0,'world_nether']]),groups([[0],[129]]),
  groups([[0],[50],[100],[150]]),groups([[-64],[64],[65]],[h]),
  groups([[0],[40],[60]],[h,{...h,x:160}]),
  groups([[48,104],[49,106],[53,100],[53,110],[68,85],[77,90],[85,101],[123,277],[178,315],[207,327]])
 ];
}),[[2,1],[1,1],[2,2],[2,1],[3],[7,3]]);
await page.evaluate(()=>{
 const entries=Array.from({length:1000},(_,n)=>({key:'v'+n,kind:'Villager',map:'world',name:'Farmer',x:n%40,z:Math.floor(n/40)}));
 const first={entries},next={entries:entries.map(e=>({...e,seen:100}))};
 groupFeed(first);
 if(first.areas.flat().length!==1000||new Set(first.areas.flat()).size!==1000)throw Error('Lost or repeated merchant');
 const original=nearby;
 try{
  nearby=()=>{throw Error('Regrouped unchanged locations')};
  groupFeed(next,first);
  if(!next.areas.flat().every(e=>e.seen===100))throw Error('Stale data');
 }finally{nearby=original}
 next.entries[0].x=500;
 groupFeed(next,first);
 if(next.areas.length!==2)throw Error('Moved merchant was not regrouped');
});
console.log('PASS 64-block radius, chains, dimensions, home boundaries, disjoint Homes and current settlements');
assert.equal(await page.locator('article').count(),2);
assert.equal(await page.locator('#guide').count(),0);
await page.waitForFunction(()=>!!tradeIcons);
assert.equal(await page.locator('article .icon:visible').count(),4);
assert(await page.evaluate(()=>Object.keys(tradeIcons.ids).length===9));
assert(await page.evaluate(async()=>{const img=new Image();img.src='atlas.png';await img.decode();return img.width===tradeIcons.cols*32&&img.height===tradeIcons.rows*32;}));
assert.equal(await page.locator('.merchant b b').count(),0);
assert.equal(await page.locator('.row:not(.head)').first().textContent(),'Diamond18');
assert.equal(await page.locator('article .item:not(.currency)').first().evaluate(n=>getComputedStyle(n).gap),'7px');
assert.equal(await page.locator('.row:not(.head)').first().locator('.stock').count(),0);
assert.equal(await page.evaluate(()=>item({id:'cooked_porkchop',name:'Cooked Porkchop',count:5,info:[]}).textContent),'Cooked Porkchop (5)');
assert.match(await page.locator('.merchant .location a + small').first().textContent(),/^Last Seen/);
assert.equal(await page.locator('#count,.state,article:not(.enchanted) .row > :nth-child(3)').count(),0);
assert.equal(await page.locator('.row > .enchantments').innerText(),'Night Vision 1 (8:14)');
assert.deepEqual(await page.evaluate(()=>displayInfo({id:'potion',info:['Instant Health 2 0:00','Fire Resistance 1 8:14','Speed 1 0:05']})),['Instant Health 2','Fire Resistance 1 (8:14)','Speed 1 (0:05)']);
assert.equal(await page.locator('.head span').last().innerText(),'ENCHANTMENTS & EFFECTS');
assert.equal(await page.locator('#stock').count(),0);assert.equal(await page.locator('#kind:visible').count(),1);
await page.fill('#query','Night Vision');assert.match(await page.locator('article').textContent(),/8:14/);
assert.deepEqual(await page.evaluate(()=>['Fire Resistance 1 8:14','Night Vision 1 8:14','Instant Health 2 0:00'].map(line=>potionTint({id:'potion',info:[line]}))),['#ff9900','#c2ff66','#f82423']);
assert.equal(await page.locator('.brewed.potion').count(),1);
assert.equal(await page.locator('.currency').first().getAttribute('aria-label'),'18 Emerald');
await page.click('#villagers');
assert.equal(await page.inputValue('#query'),'Night Vision');
await page.fill('#query','');
assert.equal(await page.locator('details[open]').count(),0);
assert.match(await page.locator('summary a').getAttribute('href'),/#world:-32:69:201:/);
await page.click('summary span');
await page.waitForSelector('article:visible');
await page.fill('#query','mending');assert.equal(await page.locator('article:visible').count(),1);
assert(await page.locator('#guide').isHidden());
assert.equal(await page.locator('#hint').count(),0);
assert(await page.locator('#count').isHidden());
assert(await page.locator('#sync').isVisible());
assert.equal(await page.locator('.item').last().innerText(),'Enchanted Book');
assert.equal(await page.locator('.row > .enchantments').innerText(),'Mending 1');
assert.equal(await page.locator('.head span').last().innerText(),'ENCHANTMENTS & EFFECTS');
assert.equal(await page.locator('.item small').count(),0);
await page.fill('#query','');
await page.evaluate(()=>{
 const plain=document.querySelector('article').cloneNode(true);
 plain.classList.remove('enchanted');
 plain.querySelectorAll('.enchantments,.head span:last-child').forEach(n=>n.remove());
 document.querySelector('#results').append(plain);
});
for(const width of [1200,650,360]){
 await page.setViewportSize({width,height:800});
 const starts=await page.locator('.row > :nth-child(2)').evaluateAll(nodes=>nodes.map(n=>n.getBoundingClientRect().left));
 assert.equal(starts.length,4);
 assert.equal(new Set(starts).size,1);
}
await page.fill('#query','mending');
assert.match(await page.locator('.merchant a').getAttribute('href'),/#world:-32:69:201:/);
await page.setViewportSize({width:360,height:800});
assert.equal(await page.locator('.head span:visible').count(),2);
assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));
await page.goto(base+'?test#s1');await page.waitForSelector('article',{timeout:5000});
assert.equal(await page.locator('article').count(),1);
await page.click('#clear');assert.equal(await page.locator('article').count(),2);
await page.addScriptTag({url:'map.js'});await page.addScriptTag({url:'map.js'});
assert.equal(await page.locator('#'+root+'-link').count(),1);
assert.equal(await page.locator('#signmarkers-link').count(),0);
assert.deepEqual(await page.evaluate(()=>{
 const home=(x,label)=>({map:'world',x,y:90,z:0,radius:64,label});
 const a=home(0,'A'),b=home(160,'B');
 const group=(xs,homes)=>nearby(xs.map(x=>({x,z:0,y:-60,key:String(x),map:'world',name:'Trader'})),homes)
  .map(g=>[g.home||'',g.map(v=>v.x)]);
 return [group([0,64,100,210],[b,a]),group([210,100,64,0],[a,b]),group([65],[a]),group([0],[{...a,map:'world_nether'}])];
}),[[['A',[0,64]],['B',[100,210]]],[['A',[0,64]],['B',[100,210]]],[['',[65]]],[['',[0]]]]);
console.log('PASS disjoint Homes, boundary, order, vertical distance and dimension');
data.homes=[{map:'world',x:-32,z:201,radius:64,label:'Manor (Steve)'},{map:'world',x:128,z:201,radius:64,label:'Other'}];
await page.goto(base+'?home');await page.click('#villagers');await page.fill('#query','Manor');
await page.waitForSelector('summary');
assert.match(await page.locator('summary').innerText(),/Manor \(Steve\)/);
assert.equal(await page.locator('details[open]').count(),0);
assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));
console.log('PASS home search, label, radius, dimensions, collapsed mobile layout');
await page.goto(base+'?tab=villagers');
await page.waitForSelector('summary');
assert.equal(await page.locator('#villagers').getAttribute('aria-pressed'),'true');
await page.click('#shops');
await page.fill('#query','Manor');
assert.equal(await page.locator('summary small').textContent(),'<b>Merchant</b>');
assert.match(await page.locator('.merchant b').first().textContent(),/^Steve \/ /);
assert.match(await page.locator('summary').innerText(),/Manor \(Steve\)/);
assert.equal(await page.locator('details[open]').count(),0);
await page.selectOption('#kind','Selling');
await page.click('summary span');
assert.equal(await page.locator('article').count(),1);
assert.match(await page.locator('article').textContent(),/Night Vision/);
console.log('PASS grouped shops, named home, shop filter and direct Villagers link');
await page.reload();await page.waitForSelector('article:visible',{timeout:5000});
assert.equal(await page.inputValue('#kind'),'Selling');
assert.equal(await page.inputValue('#query'),'Manor');
assert.equal(await page.locator('article').count(),1);
data.entries[2].offers.push({pay:[item('enchanted_book','Enchanted Book',1)],get:gem},{pay:[gem],get:item('diamond_sword','Diamond Sword',1,['Mending 1'])});
data.entries.push(make('s3','Selling',{...item('emerald','Emerald',12),value:1},item('enchanted_book','Enchanted Book',1,['Smite 2'])));
data.entries[2].offers.push({pay:[gem,item('book','Book',1)],get:item('enchanted_book','Enchanted Book',1,['Smite 4'])},
 {pay:[gem],get:item('enchanted_book','Enchanted Book',1,['Smite 2'])},
 {pay:[gem],get:item('enchanted_book','Enchanted Book',1,['Looting 1']),soldOut:true});
await page.goto(base+'?tab=villagers');await page.waitForSelector('summary');
await page.click('nav #books');
assert.equal(await page.locator('#filters button').count(),0);
assert.equal(await page.locator('.book-list tbody').count(),2);
assert.deepEqual(await page.locator('tbody th').allTextContents(),['Mending','Smite']);
assert.deepEqual(await page.locator('tbody:last-child .rank').allTextContents(),['4','2','2']);
assert.equal(await page.locator('thead th').last().textContent(),'Cost');
assert.equal(await page.locator('tbody:last-child tr').first().locator('td:last-child').textContent(),'18+Book');
assert.equal(await page.locator('.rank').first().evaluate(e=>getComputedStyle(e).textAlign),'center');
assert.match(await page.locator('tbody:last-child tr').nth(1).innerText(),/12/);
assert.equal(await page.locator('tbody a').count(),4);
await page.fill('#query','Mending');
await page.reload();await page.waitForSelector('tbody',{timeout:5000});
assert.equal(await page.locator('#villagers').getAttribute('aria-pressed'),'false');
assert.equal(await page.locator('#books').getAttribute('aria-pressed'),'true');
assert.equal(await page.inputValue('#query'),'Mending');
assert.equal(await page.locator('tbody tr').count(),1);
await page.fill('#query','');
assert.equal(await page.locator('tbody tr').count(),4);
for(const width of [320,360,412,768,1024,1280]){
 await page.setViewportSize({width,height:800});
 assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth&&document.querySelector('#books').scrollWidth<=document.querySelector('#books').clientWidth));
}
await page.click('#shops');await page.waitForSelector('summary');
await page.goto(base+'#s2');await page.waitForSelector('article:visible',{timeout:5000});
assert.equal(await page.locator('#books').getAttribute('aria-pressed'),'false');
console.log('PASS enchanted book groups, costs, levels, tab, mobile sizing, refresh, expansion and fresh map links');
assert.deepEqual(await page.evaluate(()=>{
 const base={id:'gold_ingot',name:'Gold Ingot',count:4,value:1,info:[]};
 const high={id:'gold_block',name:'Gold Block',count:3,value:9,info:[]};
 const plain={id:'book',name:'Book',count:1,info:[]};
 const combo=payment({pay:[base,high]},{kind:'Selling'});
 return [combo.textContent,combo.lastChild.title,payment({pay:[base,plain]},{kind:'Selling'}).textContent,
   payment({pay:[{...base,id:'emerald'},{...high,id:'emerald_block'}]},{kind:'Selling'}).textContent,
   item({...base,value:0,id:'emerald',name:'Emerald'},{kind:'Villager'}).textContent,
   item({...base,value:0,id:'emerald',name:'Emerald'},{kind:'Trading'}).textContent];
}),['43','3 Gold Block','4+Book','43','4','Emerald (4)']);
const dual=make('s5','Selling',{...gem,count:64},item('diamond_pickaxe','Diamond Pickaxe',1));
dual.offers[0].pay.push({...item('emerald_block','Emerald Block',64),value:9});
data.entries=[dual];
await page.goto(base+'?test=spacing');await page.waitForSelector('summary');await page.click('summary');
await page.waitForSelector('.currency');
for(const width of [320,360,412,600]){
 await page.setViewportSize({width,height:800});
 const metrics=await page.locator('.row:not(.head)').first().evaluate(row=>{
  const [pay,result]=row.children;
  const [first,last]=pay.querySelectorAll('.currency');
  if(getComputedStyle(result.querySelector('.item')).gap!=='6px')throw Error('Item gap');
  return [result.offsetWidth>pay.offsetWidth*1.7,first.offsetTop===last.offsetTop,
   last.lastChild.getBoundingClientRect().left-last.firstChild.getBoundingClientRect().right>=4,
   document.documentElement.scrollWidth<=innerWidth];
 });
 assert.deepEqual(metrics,[true,true,true,true],String(width));
}
console.log('PASS mobile two-denomination spacing and wider result column');
assert.deepEqual(await page.evaluate(()=>{
 const brick={id:'brick',name:'Custom item',count:1,info:[]};
 const icon=overrides=>item({...brick,...overrides}).querySelector('.icon');
 const bottle=icon({model:'potion',tint:0x0077ff});
 return [bottle.classList.contains('potion'),bottle.style.getPropertyValue('--tint'),
  icon({model:'potion',tint:0}).style.getPropertyValue('--tint'),
  icon({}).classList.contains('brewed'),icon({model:'unknown'}).style.backgroundPosition===icon({}).style.backgroundPosition];
}),[true,'#0077ff','#000000',false,true]);
console.log('PASS custom item models and tint, real bricks and unknown-model fallback');
assert.deepEqual(await page.evaluate(()=>{
 const icon=props=>item({id:'diamond',count:1,name:'Sample',info:[],...props}).querySelector('.icon');
 const normal=icon({glint:true}),shine=normal.querySelector('.glint');
 const potion=icon({id:'brick',model:'potion',tint:0x4488ff,glint:true});
 return [shine.style.maskPosition===normal.style.backgroundPosition,
  shine.style.maskSize===normal.style.backgroundSize,!!potion.querySelector('.glint'),
  !!icon({glint:false,info:['Sharpness 3']}).querySelector('.glint'),
  !!icon({id:'enchanted_book',glint:false}).querySelector('.glint'),
  !!icon({id:'enchanted_book'}).querySelector('.glint'),
  !!icon({info:['Power 4']}).querySelector('.glint'),
  !!icon({info:['Speed 1 8:00']}).querySelector('.glint'),
  !!icon({id:'missing',glint:true}).querySelector('.glint')];
}),[true,true,true,false,false,true,true,false,false]);
await page.emulateMedia({reducedMotion:'reduce'});
assert.equal(await page.locator('#books .glint').evaluate(e=>getComputedStyle(e).animationName),'none');
await page.emulateMedia({reducedMotion:'no-preference'});
assert.equal(await page.locator('#books .glint').evaluate(e=>getComputedStyle(e).animationName),'item-glint');
console.log('PASS glint masks, forced on and off, missing artwork and reduced motion');
const closed=make('s9','Selling',gem,item('enchanted_book','Book',1,['Sharpness 1']));
closed.open=false;
const unknown=make('s8','Selling',gem,item('enchanted_book','Book',1,['Mending 1']),0);
delete unknown.offers[0].soldOut;
const sold=make('s7','Selling',gem,item('enchanted_book','Book',1,['Power 1']));
sold.offers[0].soldOut=true;
data.entries=[closed,unknown,sold];
await page.goto(base+'?test=availability');await page.waitForSelector('summary');
assert.deepEqual((await page.locator('.stock').evaluateAll(nodes=>nodes.map(n=>n.getAttribute('aria-label')))).sort(),['Closed','Sold out','Stock unknown']);
await page.click('summary');
const badge=page.getByRole('button',{name:'Sold out',exact:true});
await badge.hover();
assert.equal(await page.getByRole('tooltip').innerText(),'Sold out');
await page.keyboard.press('Escape');
assert(await page.locator('.stock-tip').isHidden());
await badge.focus();
assert(await page.locator('.stock-tip').isVisible());
await page.getByRole('button',{name:'Stock unknown',exact:true}).tap();
assert.equal(await page.getByRole('tooltip').innerText(),'Stock unknown');
await page.click('#books');
assert.deepEqual(await page.locator('.stock').evaluateAll(nodes=>nodes.map(n=>n.getAttribute('aria-label'))),['Stock unknown']);
assert.equal(await page.locator('tbody tr').count(),1);
sold.seen=now-90000;
data.entries=[sold,make('s6','Selling',gem,dia,now-90000)];
await page.goto(base+'?test=cached');await page.waitForSelector('summary');
assert.deepEqual((await page.locator('.stock').evaluateAll(nodes=>nodes.map(n=>n.getAttribute('aria-label')))).sort(),['Sold out']);
assert.equal(await page.locator('.merchant .location a + small').count(),2);
serveIcons=false;
data.shopsEnabled=false;data.entries=[make('v1','Villager',gem,dia)];
await page.goto(base+'?test=standalone');await page.waitForSelector('summary');
assert(await page.locator('#shops').isHidden());
assert.equal(await page.locator('article .item').first().textContent(),'Emerald (18)');
assert.equal(await page.locator('#villagers').getAttribute('aria-pressed'),'true');
console.log('PASS configured currencies, mixed payments, closed, sold out, unknown stock and standalone villagers');
assert.deepEqual(errors,[]);console.log('PASS desktop, mobile, trade direction, filters, effects, enchantments, map links, deep links, escaping');
}finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
