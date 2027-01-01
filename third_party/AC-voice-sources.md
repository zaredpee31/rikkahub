# AC · Orbis live calls · 2027-01-01

Upstream: AZHi-xinxin and Orbis contributors, https://github.com/AZHi-xinxin/Orbis/tree/2700785035fc6b21e1e119e052aefb6036fd5104 (AGPL-3.0, LICENSE).

AC changes: replace LocalCall and startLive. Import VoiceSessionController, VoiceRecoveryPolicy, AndroidVoiceCallAudioRouting, VoiceCallAudioRouting, VoiceCallCleanup, ASR and tests. Use upstream tts/controller in a dedicated orbis namespace so regular chat and radio playback are not changed. Shared PlaybackState adds nextSpeed; ASRState retains AC recordingPath. Adapt BatchVoiceASRController to local PCM recognition with native AEC. Import VoiceStreamingSentenceChunker (live messages only, no Orbis private-room/recall metadata), pre-call projection from FastVoiceCallPolicy, spoken text function from VoiceMode and call preflight for AC account models, local recognition and selected MiniMax. AcCallHost wires call lifetime, audio focus, streams and app-specific transient PhoneCall/summary in place of upstream persistent call records and foreground service. Tests omit unsupported remote provider and call archive cases, use local HttpException signature. No upstream memory replacement.

Radio attribution retained for prior work, not a new port:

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
