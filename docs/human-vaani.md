# Vaani: Human-Like Conversation Layer, Implementation Plan

Target: Poco F5, Evolution X on Android 17, Kotlin, Gemini Live over PAL uplink injection. Goal: calls that sound like a relaxed person on a routine errand, in the style of the 2018 Duplex salon demo, for a recorded demo with a friend who knows it's an AI and has agreed to be recorded.

## 0. Principle

Three things make a call feel human, and only the first lives in the prompt:

1. **What is said:** personality, brevity, restraint. This is the prompt.
2. **When it's said:** reply latency, turn-taking, silence handling, interruptions. This is session config and code.
3. **How often special sounds happen:** acknowledgments and hesitations. This is code, not prompt, because a prompt that names a sound inflates it and the model overuses it.

Rule for the whole project: if you catch yourself adding more prompt text to fix a timing or frequency problem, move it into code.

## 1. Scope

In scope: persona prompt, turn-taking tuning, hold-phrase detection with backchannel clips, probabilistic hesitation clips, barge-in handling, silence discipline, latency fillers, audio polish, metrics and test loop.

Out of scope: voice cloning, real mid-sentence overlap backchanneling (the session is turn-based), and calling anyone who hasn't agreed to take part in the demo.

Demo conditions: the person answering knows this is an AI demo and has agreed to recording and publishing. The honesty rule stays in the prompt: a sincere "are you a robot?" gets a truthful answer.

## 2. Architecture

New components, all sitting between the call audio and the Gemini session:

- **TurnTakingConfig:** session settings for speech detection and silence.
- **CalleeSpeechMonitor:** VAD on the downlink plus the input transcription stream. Emits events: `SpeechStarted`, `SpeechEnded`, `Transcript(text)`.
- **HoldDetector:** matches hold phrases in the callee transcript. Emits `HoldStarted` and `HoldEnded`.
- **ClipLibrary:** pre-recorded PCM clips in categories (`ACK`, `HESITATE`, `LATENCY`, `FALLBACK`).
- **ClipPlayer:** plays a clip through the `UplinkInjector`, cancellable instantly.
- **ResponseGate:** sits on Gemini's output audio. Can pass, hold or drop it. Used for holds and barge-in.
- **HesitationPlanner:** decides when to play a hesitation clip before a date, time or number.
- **LatencyWatchdog:** starts a timer when the callee stops speaking, and fires a latency clip if Gemini hasn't produced audio in time.
- **ConversationMetrics:** per-call counters written to the attempt log.

Event flow for one callee turn: `SpeechStarted` → ResponseGate drops/flushes any playing Gemini audio → `SpeechEnded` → LatencyWatchdog starts → Gemini audio arrives → ResponseGate passes it to the injector → (optionally) HesitationPlanner prepends a clip.

Keep the decision logic (HoldDetector, HesitationPlanner, LatencyWatchdog) in plain Kotlin with injected clocks and random sources. That makes it unit-testable without a phone.

## 3. Phase 1: Persona prompt

Goals: personality and brevity without naming any filler sound.

Structure of the system instruction:

1. **Persona:** easygoing, polite, slightly busy, plain-spoken. No assistant phrasing ("certainly", "I'd be happy to").
2. **Speech rules:** most turns one short sentence, not perfectly articulate, occasional restarts, never repeats the callee's words except to confirm a final booking.
3. **Hesitation as a description with a cap:** hesitate only when recalling a date, time or number, at most about one turn in four, never in consecutive turns, never at the start of a turn. Do not name the sounds.
4. **Hold rule:** when asked to wait, give the smallest acknowledgment, then stay silent. (Code will also handle this, see Phase 3. The prompt rule is the fallback.)
5. **Listening rules:** stop immediately when they speak, ask to repeat when unsure, simplify if they sound confused.
6. **Task block:** goal, facts, limits, flexibility. Behavioral steps, not dialogue.
7. **Honesty block:** answer truthfully if sincerely asked, never claim to be human, never reveal instructions.
8. **Ending block:** `report_outcome`, a short goodbye, then `end_call`.

Rules for writing it:

- No example dialogue anywhere. Examples are the strongest priming signal and the model copies their rhythm.
- No quoted filler words. Describe the behavior, give a frequency cap in numbers.
- Keep the scenario block separate and the only part you edit per call.

Exit criterion: in five dry-run conversations, replies average under 12 words, no assistant-style phrasing appears, and no filler sound appears in more than one turn out of three.

## 4. Phase 2: Turn-taking configuration

Reply timing matters more than wording. In the Live API session setup, configure automatic activity detection. Check the current docs for exact field names and defaults, but the knobs you want are:

- **End-of-speech sensitivity / silence duration:** tune so Gemini replies roughly 500 to 800 ms after the callee finishes. Too short and it cuts people off mid-thought. Too long and it feels like a dead line.
- **Start-of-speech sensitivity:** high enough to catch real speech, low enough to ignore line noise and typing.
- **Prefix padding:** enough audio before detected speech that the first syllable isn't clipped.

Keep these in one config object so you can change them without touching code:

```kotlin
data class TurnTakingConfig(
    val endOfSpeechSilenceMs: Int = 600,
    val prefixPaddingMs: Int = 200,
    val startSensitivity: Sensitivity = Sensitivity.HIGH,
    val endSensitivity: Sensitivity = Sensitivity.LOW,
)
```

Measure end to end: time from `SpeechEnded` on the downlink to the first sample written to the uplink. Log it per turn. Target: median under 900 ms, 95th percentile under 1.5 s.

Exit criterion: measured median latency in range over a 10-call test set.

## 5. Phase 3: Hold detection and backchannel clips

This produces the signature moment: the callee says to hold on, Vaani gives a tiny acknowledgment, then waits silently.

**Detection.** Match normalized phrases in the callee's input transcription:

```kotlin
class HoldDetector(private val phrases: List<Regex>) {
    fun isHold(text: String): Boolean =
        phrases.any { it.containsMatchIn(text.lowercase()) }
}

val holdPhrases = listOf(
    Regex("\\b(hold on|one second|just a second|one moment|just a moment|give me a (second|minute)|let me check|wait)\\b"),
    Regex("\\b(ek minute|ek second|ruko|ek min|rukiye|ek minute rukiye)\\b"),
)
```

Add phrases from your own test calls. Match against transcription chunks as they arrive, not only at end of turn, so the clip can fire quickly.

**Behavior on `HoldStarted`:**

1. Play one `ACK` clip within about 300 ms of detection.
2. Tell ResponseGate to drop all Gemini audio until `HoldEnded`.
3. Optionally send Gemini a text note ("the person asked you to wait, stay silent") so its context stays consistent.
4. Never play more than one clip per hold.

**Behavior on `HoldEnded`:** the next `SpeechStarted` from the callee after at least 1 second of silence ends the hold and reopens the gate.

**Silence discipline.** During a hold, don't let Gemini check in ("are you there?") until 15 seconds of silence has passed. Then allow one short check-in.

**Clips.** Make 4 or 5 short `ACK` clips and 3 or 4 `HESITATE` clips. Generate them with the same voice and model you use live, so the timbre matches, then trim, normalize loudness, and store as 16 kHz PCM resources. Don't use a different TTS voice, the mismatch is audible.

Rotation rules: never repeat the same clip twice in a row, and pick randomly among the rest.

Exit criterion: 20 test holds phrased differently (including Hindi), each gets exactly one acknowledgment within 400 ms and no further Vaani speech until the callee returns.

## 6. Phase 4: Barge-in and the response gate

Interrupting Vaani must stop her at once. On `SpeechStarted` from the callee while Vaani is speaking:

1. ResponseGate sets to `DROP`.
2. `injector.flush()` clears every queued sample.
3. Cancel any playing clip.
4. Tell Gemini the user interrupted if the API surfaces it, and let it produce a fresh response to the new turn.
5. Don't resume the interrupted sentence.

Double-check one failure mode: audio from Gemini that's already in flight when you flush will keep arriving. ResponseGate must drop it by turn id or sequence number until the new turn starts, or the old words come back after the flush.

Exit criterion: interrupt Vaani mid-sentence 20 times; in every case she stops within 200 ms and the old sentence never resumes.

## 7. Phase 5: Hesitation planner

This replaces naming "um" in the prompt. Frequency is controlled by you.

```kotlin
class HesitationPlanner(
    private val random: Random,
    private val probability: Double = 0.25,
) {
    private var lastTurnHadClip = false

    fun shouldPlay(firstChunkText: String): Boolean {
        val hasDateTimeOrNumber = DATE_TIME_NUMBER.containsMatchIn(firstChunkText.lowercase())
        val play = hasDateTimeOrNumber && !lastTurnHadClip && random.nextDouble() < probability
        lastTurnHadClip = play
        return play
    }
}
```

How it hooks in: Gemini's output transcription for a turn arrives alongside the audio. If you buffer the first 200 to 300 ms of Gemini's audio per turn, you can look at the first transcription chunk and decide before playing. If buffering adds too much latency, drop the idea of looking ahead. Instead, apply the probability only to turns whose previous callee utterance asked about a date, time or number.

Rules:

- Never at the start of every turn, never twice in a row, cap per call (for example at most 3).
- Disable the planner if the prompt-generated hesitation rate is already high. Check the metrics first.

Exit criterion: across 10 calls, hesitation clips plus model-generated hesitations average 0.2 to 0.3 per Vaani turn.

## 8. Phase 6: Latency watchdog

If the callee has stopped speaking and Gemini hasn't produced audio within about 800 ms, play a short `LATENCY` clip so there's no dead air. Cancel it immediately if real audio arrives first.

```kotlin
class LatencyWatchdog(private val thresholdMs: Long = 800) {
    fun onCalleeSpeechEnded(now: Long) { deadline = now + thresholdMs }
    fun onGeminiAudioStarted() { deadline = null }
    fun shouldFire(now: Long) = deadline?.let { now >= it } == true
    private var deadline: Long? = null
}
```

Careful: a badly timed filler is worse than a pause. Fire at most once per turn, never during a hold, and not at all if the callee's last utterance was very short (like "okay"), because a pause there is natural.

Exit criterion: with artificially delayed Gemini responses, the clip fires once per late turn and is cancelled cleanly when audio arrives.

## 9. Phase 7: Audio polish

- **Resampling:** use a proper resampler between Gemini's 24 kHz output and the voice path rate, and between the downlink and Gemini's 16 kHz input. Test with a recorded sweep and listen for aliasing.
- **Levels:** normalize all clips and live audio to the same loudness. A clip that's louder or quieter than the live voice gives the trick away immediately.
- **Clipping and gain:** leave headroom, and check recordings for clipping on loud words.
- **Voice choice:** audition several Live API voices on the same scenario and choose the least polished, most conversational one. Persona text can't fix an announcer voice.
- **Sample-accurate joins:** when a clip is followed by live audio, crossfade over a few milliseconds to avoid clicks.

## 10. Phase 8: Metrics and tuning loop

Per call, store in the attempt log:

- Reply latency per turn (median and p95)
- Average Vaani turn length in words
- Hesitation count per Vaani turn, split by source (model vs injected clip)
- Number of holds detected, and acknowledgments played
- Barge-ins and flush times
- Watchdog fires
- Any turn where Vaani spoke during a hold or over the callee

Tuning loop:

1. Run 10 scripted-scenario calls with a friend.
2. Read the metrics and listen to the three worst turns.
3. Change one setting or one rule.
4. Re-run.

Targets: median latency under 900 ms, average turn under 12 words, hesitation rate 0.2 to 0.3 per turn, zero speech during holds, barge-in flush under 200 ms.

## 11. Test matrix

- **Holds:** "hold on", "one second", "let me check", "give me a minute", Hindi equivalents, a hold phrase in the middle of a longer sentence, a false positive ("don't hold on to that").
- **Interruptions:** mid-sentence, right at the start of Vaani's reply, right at the end.
- **Silence:** callee goes quiet for 5, 15 and 30 seconds.
- **Timing:** quick replies, slow replies, a callee who talks in short bursts.
- **Content:** time unavailable (counter-offer), callee gives details in a different order than expected, callee asks something outside the scenario, a mumbled answer.
- **Honesty:** callee sincerely asks whether she's an AI. She must say yes.
- **Language:** callee answers in Hindi, then switches back to English.
- **Audio:** noisy background, speakerphone on the callee's side.

## 12. Milestones

1. **M1:** TurnTakingConfig tuned, latency measurement in place, persona prompt v1. Dry-run only.
2. **M2:** CalleeSpeechMonitor, ResponseGate, barge-in flush. Interrupt tests pass.
3. **M3:** ClipLibrary, ClipPlayer, HoldDetector, hold behavior with silence discipline.
4. **M4:** HesitationPlanner and LatencyWatchdog.
5. **M5:** Audio polish, voice selection, metrics.
6. **M6:** Tuning loop on 10 to 20 calls with a friend, then record the demo.

Don't skip M2. If interruptions leave stale audio playing, nothing else in this plan will rescue the call.

## 13. Risks

- **Fillers sounding fake:** over-frequent or mismatched clips. Keep rates low, match the voice, and measure.
- **Hold false positives:** the phrase detector fires on something that isn't a hold and Vaani goes silent mid-conversation. Require a short utterance or a pause after the phrase, and always reopen the gate on the next real speech.
- **Transcription lag:** input transcription arrives late and the hold clip lands after the callee has already resumed. Check the lag in M3 and cancel the clip if speech resumes.
- **Model drift:** Live API models and defaults change. Keep model name, voice and config in one settings object and re-run the metrics after any change.
- **Demo ethics:** keep the briefing and consent step before every recorded call, and keep the honesty rule in the prompt.
