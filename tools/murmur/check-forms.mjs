import {readFileSync} from 'node:fs'
import {runInNewContext} from 'node:vm'
import assert from 'node:assert/strict'
const source=['forms','forms-android'].map(n=>readFileSync(`app/src/main/assets/murmur/${n}.js`,'utf8')).join('\n')
const runtime={}
runInNewContext('(function(){\n'+source+'\nglobalThis.buildForm=prepareForm;globalThis.endForm=finishForm;})(); true',runtime)
const plan='submit_plan', talk='emit_talk_beats'
const build=(name,ctx)=>JSON.parse(runtime.buildForm({name,ctx,language:'中文',limit:2}))
for(const id of ['origin','puzzle','poem','today','record']){
  const f=build(plan,{id,name:'节目',today:'2027-01-02',avoid:['A'],about:'',taste:'',items:[{title:'NEWS',gist:'test'}]})
  assert.ok(f.prompt.includes('calling submit_plan') && !f.prompt.includes('with a song after it'))
  assert.equal(f.prompt.includes('NEWS'),['today','puzzle'].includes(id))
  assert.deepEqual(f.schema.required,['name','subject','angle','points'])
  assert.equal(f.schema.properties.points.maxItems,10)
  assert.ok(f.suffix.includes('中文'))
}
const cue={name:'节目',subject:'题',angle:'角度',outline:['甲','乙'],index:1,point:{title:'乙',content:'本点材料'},beats:[1,2],returning:true,closing:true}
const f=build(talk,{program:cue,recent:[{role:'radio',text:'前段'},{role:'user',text:'插话'}],scene:'morning',activity:'present'})
for(const word of [talk,'本点材料','前段','插话','1-2 beats']) assert.ok(f.prompt.includes(word),word)
assert.deepEqual(f.schema.required,['beats'])
const p={name:' 栏目 ',subject:' 茶 ',angle:' 角度 ',points:[{title:'  ',content:''},{title:' 甲 ',content:' 一 '},{title:'乙',content:'二',track:{title:' T ',artist:' A '}}],leads:[' ',' 孔子 ']}
const submit=x=>runtime.endForm(plan,JSON.stringify(x),0)
assert.deepEqual(JSON.parse(submit(p)),{name:'栏目',subject:'茶',angle:'角度',points:[{title:'甲',content:'一'},{title:'乙',content:'二',track:{artist:'A',title:'T'}}],leads:['孔子']})
for(const x of [{...p,name:undefined},{...p,points:[]},{...p,points:Array(11).fill(p.points[1])},{...p,points:[{title:'bad'}]},{...p,leads:'bad'}])assert.equal(submit(x),'shape')
assert.equal(submit({...p,subject:' '}),'empty')
assert.equal(runtime.endForm(plan,'{"name":',0),'invalid')
assert.equal(runtime.endForm(plan,'```json\n'+JSON.stringify(p)+'\n```',0),'invalid')
const beats=x=>runtime.endForm(talk,JSON.stringify({beats:x}),2)
assert.equal(beats([{text:' '}]),'empty'); assert.equal(beats([{text:1}]),'shape')
assert.deepEqual(JSON.parse(beats([{text:'  一 '},{text:''},{text:'二'},{text:'三'}])),{beats:[{text:'一'},{text:'二'}]})
console.log('OK: five programs, talk context, terminal forms, source cleaning, malformed/empty/extra input')
