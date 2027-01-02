// Pure data adapter. No model-generated text is evaluated as code.
function prepareForm(order) {
  const form = forms[order.name]
  let prompt
  if (order.name === 'submit_plan') {
    // The AC song setting is independent of the program, not one track per point.
    prompt = buildPlanPrompt(order.ctx).replace(', with a song after it.\nWrite your angle', '.\nWrite your angle')
    if (order.notes) prompt += '\n' + order.notes
  } else {
    prompt = buildNextTalksPrompt(order.ctx, order.limit)
  }
  return JSON.stringify({...form, prompt, suffix:hostSystemPrompt(withLanguage('', order.language))})
}
// Only the original Zod input shapes (object, bounded array, string) are used.
// AC providers return an argument string, not SDK-validated values.
function accepts(s, x) {
  if (s.type === 'string') return typeof x === 'string'
  if (s.type === 'array') return Array.isArray(x) && x.length >= (s.minItems || 0) &&
    (s.maxItems === undefined || x.length <= s.maxItems) && x.every(i => accepts(s.items, i))
  return s.type === 'object' && x !== null && typeof x === 'object' && !Array.isArray(x) &&
    (s.required || []).every(k => Object.prototype.hasOwnProperty.call(x,k)) &&
    Object.keys(s.properties).every(k => x[k] === undefined || accepts(s.properties[k],x[k]))
}
function finishForm(name, input, limit) {
  let args
  try { args = JSON.parse(input) } catch { return 'invalid' }
  if (!accepts(forms[name].schema, args)) return 'shape'
  if (name === 'submit_plan') {
    const plan = cleanPlan(args)
    return plan ? JSON.stringify(plan) : 'empty'
  }
  const beats = cleanBeats(args.beats, limit)
  return beats.length ? JSON.stringify({beats}) : 'empty'
}
