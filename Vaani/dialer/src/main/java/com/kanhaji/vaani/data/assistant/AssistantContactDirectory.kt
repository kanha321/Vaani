package com.kanhaji.vaani.data.assistant

import android.icu.text.Transliterator
import com.kanhaji.vaani.domain.CallLogRepository
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.assistant.*
import com.kanhaji.vaani.model.CallDirection
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest

internal class AssistantContactDirectory(
    private val dao: ResolutionDao, private val contacts: ContactsRepository, private val calls: CallLogRepository
) {
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val latin by lazy { Transliterator.getInstance("Any-Latin; Latin-ASCII") }
    private val matcher = ContactMatcher { name -> if (name.all { it.code < 128 }) name else latin.transliterate(name) }
    @Volatile private var aliases: Map<String, String> = emptyMap()
    @Volatile private var frequency: Map<String, Int> = emptyMap()
    init {
        background.launch { dao.aliases().collect { rows -> aliases = rows.associate { it.key to it.contactKey } } }
        background.launch {
            contacts.contacts.collectLatest { list ->
                val start = android.os.SystemClock.elapsedRealtime()
                matcher.rebuild(list)
                android.util.Log.d("VaaniContactIndex", "Indexed ${list.size} contacts in ${android.os.SystemClock.elapsedRealtime() - start} ms")
            }
        }
        background.launch {
            calls.calls.collectLatest { rows ->
                val cutoff = System.currentTimeMillis() - 90 * DAY
                frequency = rows.filter { it.direction == CallDirection.OUTGOING && it.timestampMs >= cutoff }
                    .groupBy { it.number.filter(Char::isDigit) }.mapValues { (_, group) -> group.sumOf { it.rowIds.size } }
            }
        }
        background.launch { while (isActive) { dao.expire(System.currentTimeMillis() - 30 * DAY); delay(DAY) } }
    }

    fun newSession() = ContactCandidates(matcher).apply {
        aliasLookup = { aliases }
        frequencies = { frequency }
        onResolution = { query, ranked, decision ->
            val safe = AssistantPrivacy.contactLabel(query)
            val candidates = ranked.joinToString { "${AssistantPrivacy.contactLabel(it.contact.displayName)} ${it.score}" }
            background.launch { dao.log(ResolutionRecord(at = System.currentTimeMillis(), heard = safe,
                normalized = NameNormalizer.key(safe), ranked = candidates, decision = decision, selected = null)) }
        }
        onConfirmed = { query, correction, contact ->
            val heard = AssistantPrivacy.contactLabel(query)
            background.launch {
                if (correction != null) dao.learn(NameNormalizer.key(correction), contact, System.currentTimeMillis())
                dao.log(ResolutionRecord(at = System.currentTimeMillis(), heard = heard, normalized = NameNormalizer.key(heard),
                    ranked = "", decision = "confirmed", selected = contact))
            }
        }
    }

    fun hints(): List<String> = (aliases.keys + contacts.contacts.value.sortedByDescending { c ->
        c.phones.sumOf { frequency[it.number.filter(Char::isDigit)] ?: 0 }
    }.map { it.displayName }).distinct().take(300)

    private companion object { const val DAY = 86_400_000L }
}
