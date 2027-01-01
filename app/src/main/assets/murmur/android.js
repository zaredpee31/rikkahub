// AC adapter · 2027-01-01. The bundled Director owns pending promises, ready/stock
// selection, point lookahead and stale-batch fences. Android owns audio and storage.
// No node, file, network or shell access. Only opaque indexes cross this bridge.
const outbox = []
const calls = new Map()
let serial = 0, generation = 0, current = null, selected = null, selecting = false
function post(kind, value = 0) { outbox.push({kind, value}) }
function ask(kind, value = 0) {
  const id = ++serial
  return new Promise(resolve => { calls.set(id, resolve); outbox.push({kind, value, id}) })
}
const desk = {
  current: () => current,
  ensure() {},
  async ready() {
    const token = generation
    const run = await ask('plan')
    if (token === generation) current = run
  },
  cue: () => current && {index: current.next, beats: current.beats, outline: current.outline},
  opened() { if (current) current.opened = true },
  pointAired() { current = null } // AC commits the corresponding persisted point on first playback progress.
}
const dir = Object.assign(new Director(), {
  deps: { programs: desk, settings: () => ({anchorsEnabled:false, musicEnabled:true}), music:{},
    host: {info(){}},
    brain: {async nextTalks(ctx, count) {
      const ids = await ask('script', count)
      if (!ids) throw Error('script')
      return ids.map(id => ({text:id}))
    }},
    // A failed paid synthesis is an explicit null, not an exception authorizing a second purchase.
    voice: {synthesize: id => ask('render', id)} },
  context() {}, gated: () => false, prefetchMusic() {}, recordBeat() {}, emitState() {},
  quit:false, talkAhead:[], talkFill:null, stockAhead:[], talkEpoch:0, codaEpoch:0,
  pointProgress:null, foldedAnchor:null, beatsAired:0, stockAired:false, liveAired:false,
  songOwed:false, pickQueue:[], coda:null
})
function offer(token, item) {
  if (token !== generation) return
  selecting = false
  selected = item
  post('clip', item?.clip ?? 0)
}
function acStep(m) {
  switch(m.kind) {
    case 'boot':
      dir.liveAired = false; dir.stockAired = false
      dir.stockAhead = m.stock.map(id => ({text:id,clip:id}))
      dir.pointProgress = m.progress
      break
    case 'resolve': {
      const resolve = calls.get(m.id); calls.delete(m.id); resolve?.(m.result); break
    }
    case 'prefetch': dir.songOwed = false; dir.prefetchTalk(); break
    case 'next': {
      if (selecting || selected) throw Error('concurrent consumer')
      selecting = true
      const token = generation
      dir.nextTalkClip().then(item => offer(token,item), () => offer(token,null))
      break
    }
    case 'ride': offer(generation, dir.takeCoda()); break
    case 'aired':
      if (!selected || selected.clip !== m.id) throw Error('not selected')
      dir.airBeat(selected.beat, selected.stock === true, selected.point)
      selected = null
      if (m.refill) { dir.songOwed = false; dir.prefetchTalk() }
      break
    case 'discard':
      generation++; dir.discardTalkAhead(); current = null; selected = null; selecting = false
      calls.clear(); dir.pointProgress = m.progress; dir.songOwed = false; break
    default: throw Error('unsupported event')
  }
  return true
}
function acDrain() { return JSON.stringify(outbox.splice(0)) }

// Persist the two entry points across separate QuickJS evaluations.
globalThis.acStep = acStep
globalThis.acDrain = acDrain
