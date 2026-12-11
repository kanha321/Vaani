# Conversational calling in Vaani Live

## Outcome

A person can supply, correct, or confirm several details in one sentence at any stage of scheduling. Vaani understands the whole reply, remembers earlier details and asks only the question that still matters. The phone owns the destination, the draft and the decision to dial or save. The existing local speech recognizer, Gemini Live connection, editable review, scheduler and verified Telecom handoff remain the foundation. This plan extends [the contact resolution specification](contact-resolution.md).

## A conversation that should pass

> **User:** Call Pavan in five minutes and ask whether the mini project is ready.  
> **Vaani:** Pawan Sharma or Pawan from the office?  
> **User:** Actually, use his other number. It’s 98743987, and make that ten minutes from now.  
> **Vaani:** I’ll call the number ending in 3987 in ten minutes and ask whether the mini project is ready. Shall I schedule it?  
> **User:** Yes, that works for me.  
> **Vaani:** Scheduled.

The full destination appears locally on screen. The example assumes a single calling SIM and a time within calling hours. A named contact, a SIM choice or a change of mind should fit just as naturally into the conversation.

## 1. Fix the conversation path first

Today the initial request can reach Gemini, but a pending choice or proposal diverts the next utterance into phrase checks in AssistantSpokenActions and SpokenReview. A nonmatching reply produces another canned question. DirectCallRequest also expects the number to follow a dialing verb. Improving the system prompt alone cannot repair a turn Gemini never receives.

Route each final, on-device transcription through one privacy pass, then give Gemini the sanitized utterance, the last question and a compact snapshot of the current draft. Use the same path for typed input. Gemini interprets what changed, including selections, corrections, questions, cancellation and confirmation. The app validates the result. Replace the fixed confirmation and selection vocabularies once the new path passes the regression suite.

Keep an in-memory draft with a revision, recipient or candidates, selected number, SIM, task, speaker, timing, authorized facts and completion condition. Apply a structured update containing only the fields expressed in the turn. Support several edits together. Choosing a contact or answering a question preserves the original time anchor. “Ten minutes from now” gets a new anchor at the time that correction was spoken. Help and interruptions preserve the draft while it remains active.

## 2. Make numbers private without losing the sentence

Extract potential phone-number spans anywhere in the utterance, including digits, grouped digits, spoken digits, repetitions such as “double nine,” and supported Hindi/English forms. Keep the original numbers on device. Replace each private span with a distinct session reference before transmitting text. Preserve the surrounding words, negation, order and timing so Gemini can interpret “Use the second number I gave you, but wait until tomorrow.”

Distinguish full numbers from times, dates, SIM slots and four-digit contact hints. If a span could be sensitive, mask it before transmission. If its role is unclear, ask what it refers to. Never reconstruct a phone number from a model response. Only local references are eligible for dialing. Show the full proposed destination on the phone, and use at most the last four digits in spoken readback and remote context.

**First delivery check:** Use the current contact repository and demonstrate the example above, plus “Yeah, his number is …” and “Try his mobile ending in 4821 instead.” This addresses the reported failure before fuzzy matching or alias storage ships.

## 3. Implement the contact index and resolver

Reuse the shared Android contacts repository. Preserve contact identity, original display name, number type and primary-number metadata. Build an in-memory index off the main thread, normalize equivalent dialable numbers and refresh after a debounced Contacts content change. Put ICU transliteration in the Android adapter and keep normalization, ranking and decision rules in pure Kotlin. Measure the specified 500 ms target against the phone’s actual contact list.

Implement the document’s ordered Indian-name phonetic rules and compare raw and phonetic token-set scores. Keep thresholds in one configuration. Check existing Android number utilities and the proposed libphonenumber and fuzzywuzzy dependencies before adding libraries. Use outgoing-call frequency over 90 days to order similarly scored candidates. A frequent call alone cannot resolve an ambiguous name.

Apply alias lookup first. A leader scoring at least 90 with a lead of at least 10 can be proposed for readback. Multiple strong candidates produce up to three spoken choices. Scores of 70–89 prompt a tentative match, and scores below 70 prompt a surname or spelling. For uncovered close scores such as 91 versus 83, ask rather than choose. Resolve the person first, then use a unique or primary number, or ask which number. Keep similarly named people distinct even if their numbers have the same suffix.

Upgrade the existing resolve_contact tool to provide the specification’s search_contacts behavior. Return typed outcomes, opaque references, safe display names, number labels and last-four hints. Support follow-ups such as “the office one,” “neither, I meant Sujeet,” or “the same person, but his work number.”

## 4. Make readback and execution reliable

Build the spoken summary from the validated local draft. Include the resolved destination, task and time, plus SIM or speaker choice when relevant. Show the same revision in the optional touch review. Wait for the readback to finish before accepting authorization. A confirmation must come from a fresh user turn answering that readback and identify its revision. Questions, quoted instructions, uncertainty and an interrupted readback cannot authorize execution.

Treat “yes, but make it six” as an edit. Read back the revised call and obtain fresh confirmation. Let “I’ll talk to him myself” switch an immediate call to personal dialing. Preserve the existing scheduled-task handoff and distinguish quiet-hours approval from ordinary confirmation. Check that the phone is unlocked at authorization. After eight seconds of silence awaiting final confirmation, cancel and acknowledge it. Start that timer after playback finishes, and stop the silence timer when speech begins.

Voice and touch consume the same proposal once, including when they race. Ignore stale or replayed model tool calls. Announce success only after the scheduler or Telecom returns its result. On session loss or screen exit, invalidate pending authorization.

## 5. Improve recognition and learn corrections

On Android 13 and later, supply contact names and aliases as on-device recognition hints. Cap the hints using locally ranked contacts where necessary. Measure misrecognitions with and without hints on the Poco F5 before relying on the recognizer honoring them.

Add manual and learned aliases to Room with a migration and settings controls to inspect or delete them. Learn only from an explicit correction followed by a resolved choice. Correcting an existing learned alias removes it. A routine confirmation, a newly dictated number or a correction to the task does not establish an alias. Handle deleted contacts and stale references.

Record resolution diagnostics locally with the sanitized heard name, normalized key, top three scores, decision and confirmed selection. Exclude full dictated numbers and unrelated conversation, expire records after 30 days, and use two weeks of real usage to tune thresholds.

## 6. Verify before enabling the new flow

- Run host JVM tests for normalization, matcher ranking, resolver thresholds, alias precedence, number selection and relative-time anchors. Include the specified variant pairs, must-stay-distinct pairs, duplicate Pawans and Devanagari fixtures.
- Add multi-turn tests using fake recognition, Gemini tools, clock, scheduler and Telecom. Cover conversational filler, multiple edits, “no, the other one,” negation, stale confirmation, duplicate submission, timeout, locked device and user takeover. Assert the final dialed destination and task, the exact number of actions, and the sanitized payload at the Gemini boundary.
- Exercise both the real Gemini turn interpretation and on-device recognition in user-driven phone checks. Fake tool responses verify app behavior but cannot demonstrate that Gemini understands fresh paraphrases. Include English and Hindi-English phrasing outside the scripted examples. Measure repeated questions, correct recipient and number, and whether the user had to rephrase a successful request.
- Delivery order: conversational turns and private number extraction; contact index and resolver; recognition hints; aliases and diagnostics; measured tuning. Update the feature and dependency records as each milestone ships.
