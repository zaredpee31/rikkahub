# AC · Orbis live calls · 2027-01-01

Upstream: AZHi-xinxin and Orbis contributors, https://github.com/AZHi-xinxin/Orbis/tree/2700785035fc6b21e1e119e052aefb6036fd5104 (AGPL-3.0, LICENSE).

AC changes: replace LocalCall and startLive. Import VoiceSessionController, VoiceRecoveryPolicy, AndroidVoiceCallAudioRouting, VoiceCallAudioRouting, VoiceCallCleanup, ASR and tests. Use upstream tts/controller in a dedicated orbis namespace so regular chat and radio playback are not changed. Shared PlaybackState adds nextSpeed; ASRState retains AC recordingPath. Adapt BatchVoiceASRController to local PCM recognition with native AEC. Import VoiceStreamingSentenceChunker (live messages only, no Orbis private-room/recall metadata), pre-call projection from FastVoiceCallPolicy, spoken text function from VoiceMode and call preflight for AC account models, local recognition and selected MiniMax. AcCallHost wires call lifetime, audio focus, streams and app-specific transient PhoneCall/summary in place of upstream persistent call records and foreground service. Tests omit unsupported remote provider and call archive cases, use local HttpException signature. No upstream memory replacement.

## Radio · 2027-01-01

`app/src/main/assets/murmur/director.js` is generated directly from pinned director.ts via `node tools/murmur/extract.mjs <director.ts>` (Node 22.23.5). The extractor verifies the source, selects 12 Director methods and their promise/beat helpers, and erases TS types. `node tools/murmur/check.mjs` exercises these bundled methods and the adapter, adapting cases from test/director-stock.test.ts and test/director-programs.test.ts. Full MIT notice also packaged in assets/murmur-license.txt.

Android uses the existing QuickJS dependency. android.js and MurmurTalk.kt replace desktop host, Node and IPC with numeric handles to local Kotlin jobs. AC keeps its persisted desk, model and audio providers, separate song/bed settings and playback boundary controls. No Node process, downloads of JS at runtime, shell or network APIs in the JS runtime. Confirm airing on Android player progress. A failed paid clip is not automatically purchased again. This is the spoken-program scheduling portion, not the entire desktop app.

Murmur by wine-fall (MIT): https://github.com/wine-fall/murmur/blob/22d1df724748eefa380d3853d1240e226ff91952/src/director/director.ts — adapted beat scheduling, independent rendering and cancellation for the AC player.

MIT License

Copyright (c) 2026 wine-fall

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.

### Murmur terminal program tools (MIT, same pin and notice above)
`node tools/murmur/forms.mjs /path/to/murmur [/path/to/deps]` (Node 22.23.5, Zod 4.4.3) reads pinned git objects. `forms.js` contains the upstream catalogue shapes, prompt builders from prompts/{program,talk,persona,profile}, cleanPlan (programs/plan.ts) and cleanBeats (brain/talk-tools.ts). Both tool descriptions and input schemas come from the original tool definitions. Run `node tools/murmur/check-forms.mjs` alongside `node tools/murmur/check.mjs`.

Android has no Claude Agent SDK/Node process. forms-android.js validates the generated schemas' string/array/object subset in QuickJS; RadioForm.kt maps local AC state and uses the selected provider's single terminal tool input. No scanning chat, generic tool execution, SDK retry loop or secondary paid text fallback. Use existing AC names, language, privacy, public-domain/FreePD constraints and independent music controls (remove fixed song per point). Preserve the selected model and streaming settings. Other radio tasks are not converted here.
