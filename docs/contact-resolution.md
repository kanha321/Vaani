# Vaani: Contact Resolution, Implementation Plan

Target: Poco F5, Evolution X on Android 17, Vaani as default dialer. Kotlin.

## 0. Problem and goal

Voice commands like "call Pawan at 5 and ask about the meeting" fail when the recognizer's spelling ("Pavan", "Sujith") doesn't match how the contact is saved ("Pawan", "Sujeet"). Indian names have many spellings that sound the same, so exact or plain edit-distance matching isn't enough.

Goal: turn any spoken name into exactly one contact and one number, or ask you. Never guess silently and never auto-dial on a fuzzy match.

The fix works at four layers, in order of impact:

1. **Recognition:** bias speech recognition toward names you actually have, so the error doesn't happen.
2. **Matching:** phonetic normalization plus fuzzy scoring, so spelling variants still match.
3. **Decision:** clear rules for when to propose, when to ask, and when to give up.
4. **Learning:** remember your corrections, so the same mistake never happens twice.

## 1. Architecture

- **ContactIndex:** an in-memory cache of all contacts with precomputed normalized keys. Refreshed by a `ContentObserver`.
- **NameNormalizer:** pure function from a name to a phonetic key. No Android dependencies, fully unit-tested.
- **ContactMatcher:** scores a query against the index and returns ranked candidates.
- **AliasStore (Room):** nicknames you define ("Mom", "Bhaiya") plus learned corrections ("pavan" → contact 412).
- **ContactResolver:** applies aliases, the matcher, and decision rules, and returns one of `Resolved`, `Ambiguous`, or `NotFound`.
- **search_contacts tool:** exposes the resolver to Gemini during command parsing.
- **ConfirmationFlow:** the spoken readback before anything is scheduled.

Keep NameNormalizer, ContactMatcher and the decision rules in a plain Kotlin module with no Android imports. That lets you run hundreds of test cases on the JVM in seconds.

## 2. Phase 1: Contact index

Load once at startup and keep it in memory:

```kotlin
data class IndexedContact(
    val contactId: Long,
    val displayName: String,
    val normalizedName: String,
    val tokens: List<String>,              // normalized, split on spaces
    val numbers: List<ContactNumber>,
)

data class ContactNumber(val e164: String, val type: Int, val isPrimary: Boolean)
```

Implementation notes:

- **Query:** use one query on `ContactsContract.CommonDataKinds.Phone` grouped by contact. Normalize numbers to E.164 with libphonenumber (`com.googlecode.libphonenumber`) so duplicates like `+91 98...` and `098...` collapse.
- **Refresh:** register a `ContentObserver` on `ContactsContract.Contacts.CONTENT_URI`, debounce it (about 2 seconds), and rebuild the index off the main thread.
- **Devanagari and other scripts:** if a name isn't Latin, transliterate it with `android.icu.text.Transliterator.getInstance("Any-Latin; Latin-ASCII")` before normalizing. Keep the original for display.
- **Size:** a few thousand contacts fit easily in memory and score in milliseconds. Don't hit the content provider per command.

Exit criterion: the index builds in under 500 ms for your full contact list, and editing a contact updates the index without a restart.

## 3. Phase 2: Normalizer

The normalizer maps spelling variants to one key. Rule order matters: multi-letter rules come before single-letter ones.

```kotlin
object NameNormalizer {
    private val rules = listOf(
        "ph" to "f", "bh" to "b", "dh" to "d", "th" to "t", "kh" to "k",
        "gh" to "g", "sh" to "s", "ch" to "c", "ck" to "k",
        "w" to "v", "z" to "j", "q" to "k",
        "aa" to "a", "ee" to "i", "oo" to "u", "y" to "i"
    )

    fun normalize(name: String): String {
        var s = name.lowercase().filter { it.isLetter() || it == ' ' }
        rules.forEach { (from, to) -> s = s.replace(from, to) }
        s = s.replace(Regex("(.)\\1+"), "$1")
        return s.split(' ').filter { it.isNotEmpty() }
            .joinToString(" ") { it.trimEnd('h') }
    }
}
```

What it covers: w/v (Pawan/Pavan), th/t (Sujith/Sujeet, Ajith/Ajit), long vowels (Kumaar/Kumar, Preeti/Preethi), doubled letters (Siddharth/Sidharth), sh/s (Shyam/Syam), trailing h (Mahesh/Mahes).

What it deliberately doesn't do: merge vowels in the middle of names (Ravi vs Rova) or merge d/t. Rules that aggressive create false matches between different people. Every new rule must pass the full test suite in Phase 7, not just fix the name that prompted it.

## 4. Phase 3: Matcher

Use `me.xdrop:fuzzywuzzy` (a Java port of fuzzywuzzy, which thefuzz grew out of). Check Maven Central for the latest version.

```kotlin
class ContactMatcher(private val index: () -> List<IndexedContact>) {

    fun rank(query: String, limit: Int = 5): List<Candidate> {
        val rawQ = query.lowercase()
        val normQ = NameNormalizer.normalize(query)
        return index()
            .map { c ->
                val raw = FuzzySearch.tokenSetRatio(rawQ, c.displayName.lowercase())
                val phonetic = FuzzySearch.tokenSetRatio(normQ, c.normalizedName)
                Candidate(c, maxOf(raw, phonetic))
            }
            .filter { it.score >= 60 }
            .sortedByDescending { it.score }
            .take(limit)
    }
}

data class Candidate(val contact: IndexedContact, val score: Int)
```

Why `tokenSetRatio`: "Pawan" scores 100 against "Pawan Kumar Sharma" and "Pawan Office", so first names alone work and surname or label words help when you say them.

Why the max of the raw and phonetic scores: exact spellings keep winning normally, and phonetic matching only rescues the variants.

Tie-breaker: when two candidates are within 5 points of each other, prefer the contact you call more often. Use your own call history (count of outgoing calls in the last 90 days from `CallLog.Calls`), not the deprecated `TIMES_CONTACTED` column.

## 5. Phase 4: Resolver and decision rules

```kotlin
sealed interface Resolution {
    data class Resolved(val contact: IndexedContact, val number: ContactNumber) : Resolution
    data class Ambiguous(val candidates: List<Candidate>) : Resolution
    data class NeedsNumber(val contact: IndexedContact) : Resolution
    data object NotFound : Resolution
}
```

The resolver works in this order:

1. **Alias lookup:** check AliasStore for an exact match on the normalized query. If it hits, that contact wins outright.
2. **Matcher:** rank candidates.
3. **Rules:**
   - Best score ≥ 90 and at least 10 points ahead of the second → `Resolved`.
   - Two or more candidates ≥ 85 → `Ambiguous` with the top three.
   - Best score between 70 and 89 → `Ambiguous` with that candidate alone. Vaani asks "Did you mean Pawan Kumar?" instead of assuming.
   - Best score < 70 → `NotFound`.
4. **Number selection:** if the resolved contact has one number, use it. If one number is marked primary, use it. If several mobile numbers exist and none is primary, return `NeedsNumber` and ask "mobile ending 4821 or 7730?"

Keep the thresholds in one config object. You'll tune them after Phase 8 shows real data.

## 6. Phase 5: Recognition biasing

This prevents the error instead of repairing it, so it's the highest-value phase.

**If you use Android SpeechRecognizer:** on Android 13+, pass your contact display names (plus aliases) with `RecognizerIntent.EXTRA_BIASING_STRINGS`. Check whether the recognizer on your ROM honors it (`SpeechRecognizer.createOnDeviceSpeechRecognizer` is the one documented to support it). Cap the list to your most-called few hundred names if the full list is too long.

**If Gemini parses the command:** never let it output a final contact name or number. Give it a tool:

```text
search_contacts(name: string) -> [{ id, displayName, numberHint, score }]
```

Gemini calls it with whatever it heard, gets back the ranked candidates from the resolver, and either picks the clear match or asks you. Telling it in the system instruction that it must use only ids returned by this tool removes the hallucinated-contact failure completely.

Spoken spelling as a fallback: if resolution returns `NotFound`, Vaani asks you to spell the name or say the surname, and re-runs resolution with that.

## 7. Phase 6: Aliases and learning from corrections

Two kinds of entries, one Room table:

```kotlin
@Entity(primaryKeys = ["normalizedKey"])
data class Alias(
    val normalizedKey: String,      // NameNormalizer.normalize(spoken)
    val contactId: Long,
    val source: AliasSource,        // MANUAL or LEARNED
    val createdAt: Long,
)
```

- **Manual aliases:** a settings screen where you map "Mom", "Papa", "Bhaiya", or "office Pawan" to contacts. No fuzzy algorithm can map "Mom" to your mother's saved name.
- **Learned aliases:** when Vaani proposes a contact and you correct it ("no, Pawan Sharma"), store the heard name pointing to the contact you actually chose. Next time that exact heard name resolves instantly.

Guard learned aliases: only learn from explicit corrections, never from a "yes" to the first proposal. If a learned alias gets corrected again, delete it instead of overwriting. Show learned aliases in the settings screen so you can delete bad ones.

## 8. Phase 7: Confirmation flow

Nothing is scheduled without a readback that uses the resolved contact, not the recognized text:

"Calling Pawan Kumar, mobile ending 4821, today at 5 PM, to ask whether the meeting is still on. Confirm?"

Responses to handle:

- **Yes:** schedule.
- **No / a different name:** re-resolve with the correction and record a learned alias if it resolves.
- **A correction to time or task:** update only that field and read back again.
- **Silence for 8 seconds:** cancel and say so. Never schedule on a timeout.

Require the phone to be unlocked for the confirmation step, so nobody can schedule calls from your lock screen.

## 9. Phase 8: Test suite

Three test files, all JVM-only:

- **NormalizerTest:** pairs that must produce the same key (Pawan/Pavan, Sujeet/Sujith, Ajit/Ajith, Preeti/Preethi, Siddharth/Sidharth, Shyam/Syam, Kumar/Kumaar) and pairs that must not (Ravi/Rovi, Amit/Amita, Raj/Ravi). Seed it with 30 to 40 names from your own contacts.
- **MatcherTest:** a fake index of about 50 contacts, including deliberate traps: three Pawans, a Rahul and a Rahil, a contact saved only in Devanagari. Assert the ranking for each query.
- **ResolverTest:** each decision rule with exact threshold boundaries (89 vs 90, a gap of 9 vs 10), alias precedence, and number selection.

The rule: every time recognition picks a wrong name in real use, add that case to the tests before changing any code.

## 10. Phase 9: Logging

Log every resolution locally: heard text, normalized query, top three candidates with scores, the decision, and what you finally confirmed. After two weeks this tells you exactly where the thresholds should be, which normalizer rules are missing, and whether biasing is working. Keep this log on-device and auto-delete after 30 days. It contains your contacts.

## 11. Milestones

1. **M1:** ContactIndex with ContentObserver refresh and transliteration. NormalizerTest passing.
2. **M2:** ContactMatcher and ContactResolver with decision rules. MatcherTest and ResolverTest passing.
3. **M3:** search_contacts tool wired into Gemini command parsing, plus the confirmation flow.
4. **M4:** Recognition biasing, measured: compare the wrong-name rate in the log before and after.
5. **M5:** Manual and learned aliases, with the settings screen.
6. **M6:** Two weeks of real use, then tune thresholds from the log.

## 12. Risks

- **Over-aggressive normalization:** merging names that are actually different people. Mitigated by the must-not-match tests and the readback.
- **Bad learned aliases:** one mistaken correction poisoning future resolutions. Mitigated by learning only from explicit corrections, deleting on re-correction, and showing them in settings.
- **Biasing not honored on your ROM:** verify early in M4 before depending on it. The matcher and the tool still work without it.
- **Readback fatigue:** if confirmations feel slow you'll be tempted to remove them. Don't. Shorten the wording instead, and keep the confirmation itself.
