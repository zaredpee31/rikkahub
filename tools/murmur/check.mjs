// Stock handoff and program cases adapted from wine-fall/murmur test/director-{stock,programs}.test.ts (MIT).
import assert from 'node:assert/strict'
import vm from 'node:vm'
import {readFileSync} from 'node:fs'
const code = ['director','android'].map(n => readFileSync(`app/src/main/assets/murmur/${n}.js`,'utf8')).join('\n')
const ctx = vm.createContext({}, {microtaskMode:'afterEvaluate'})
vm.runInContext('(function(){\n'+code+'\n})();true',ctx)
function step(kind,fields={}) {
  vm.runInContext(`acStep(${JSON.stringify({kind,...fields})})`,ctx)
  return JSON.parse(vm.runInContext('acDrain()',ctx))
}
const resolve = (r,result) => step('resolve',{id:r.id,result})
const plan = {next:0,opened:false,id:'origin',beats:[1,3],outline:[0,1]}
const clip = i => [{kind:'clip',value:i}]
step('boot',{stock:[-1,-2,-3],progress:null})
assert.deepEqual(step('next'),clip(-1))
const [outline]=step('aired',{id:-1,refill:true}); assert.equal(outline.kind,'plan')
assert.deepEqual(step('prefetch'),[])
const [draft]=resolve(outline,plan); assert.equal(draft.kind,'script')
assert.deepEqual(step('next'),clip(-2)); assert.deepEqual(step('aired',{id:-2,refill:true}),[])
const [a,b]=resolve(draft,[1,2]);assert.equal(a.kind,'render');assert.equal(b.value,2)
assert.deepEqual(step('next'),clip(-3));step('aired',{id:-3,refill:true})
resolve(a,1); assert.deepEqual(step('next'),clip(1));assert.deepEqual(step('aired',{id:1,refill:true}),[])
assert.deepEqual(step('next'),[]);assert.deepEqual(resolve(b,2),clip(2))
const [second]=step('aired',{id:2,refill:true});assert.equal(second.kind,'plan')
const [d2]=resolve(second,{...plan,next:1});const [r2]=resolve(d2,[3]);resolve(r2,3)
assert.deepEqual(step('ride'),clip(3));assert.deepEqual(step('aired',{id:3,refill:false}),[])
const [stale]=step('prefetch');step('discard',{progress:null});assert.deepEqual(resolve(stale,plan),[])
const [cold]=step('next');const [d3]=resolve(cold,plan);const [retry]=resolve(d3,null);assert.equal(retry.kind,'script')
const [dead,good]=resolve(retry,[4,5]);assert.deepEqual(resolve(dead,null),clip(0));resolve(good,5);assert.deepEqual(step('next'),clip(5));step('aired',{id:5,refill:false})
step('discard',{progress:null});step('boot',{stock:[-5,-6],progress:null});const [warm]=step('prefetch');const [dw]=resolve(warm,plan);const [rw]=resolve(dw,[6]);resolve(rw,6);assert.deepEqual(step('next'),clip(6));step('aired',{id:6,refill:false});assert.equal(step('next')[0].kind,'plan')
console.log('OK: stock, slow draft, single-flight, slow voice, two points, coda, stale discard, failed clip, live handoff')

// Switch while awaiting synthesis, then cancel a pending script and deliver both late results.
step('discard',{progress:null})
const [outline4] = step('next'); const [draft4] = resolve(outline4,plan); const [audio4] = resolve(draft4,[10]);
step('discard',{progress:null}); assert.deepEqual(resolve(audio4,10),[])
const [outline5] = step('next'); const [draft5] = resolve(outline5,plan)
step('discard',{progress:{index:0,aired:1}}); assert.deepEqual(resolve(draft5,[11]),[])
const [finalPlan] = step('next'); const [finalDraft] = resolve(finalPlan,plan); assert.equal(finalDraft.value,2)
const [finalAudio] = resolve(finalDraft,[12]); assert.deepEqual(resolve(finalAudio,12),clip(12))
assert.deepEqual(step('aired',{id:12,refill:false}),[])
console.log('OK: switch during voice, discard during script, resume remaining beats')
