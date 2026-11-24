// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.frost

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.android.inputmethod.latin.BinaryDictionary
import helium314.keyboard.event.Event
import helium314.keyboard.keyboard.Keyboard
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.latin.DictionaryFacilitatorImpl
import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.Suggest
import helium314.keyboard.latin.SuggestedWords
import helium314.keyboard.latin.utils.FrostAutocorrectPolicy
import helium314.keyboard.latin.WordComposer
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.prefs
import java.io.File
import java.util.Locale
import java.util.Random
import java.util.concurrent.TimeUnit
import kotlin.math.hypot
import kotlin.math.pow

/**
 * DEBUG BUILDS ONLY (this file lives in src/debug): the autocorrect test harness (docs/PLAN.md section 5.2). It runs inside the live keyboard process on
 * the emulator, so it uses the real engine, the real keyboard geometry and the real settings, and measures how often a word typed with one slip is
 * corrected to the intended word, and how often a correct word is wrongly changed. The words come from the English dictionary itself, picked by
 * frequency with a fixed seed, so a run is repeatable. Nothing here is typed by a person; the result file holds dictionary words only.
 *
 * Start:  adb shell am broadcast -a app.frosttech.keyboard.HARNESS -n app.frosttech.keyboard.debug/helium314.keyboard.latin.frost.HarnessReceiver \
 *            --ei n 3000 --ei seed 7 --es levels 0.24,0.65,0.9
 * Result: files/harness-result.json in the app's private storage (adb exec-out run-as app.frosttech.keyboard.debug cat files/harness-result.json)
 */
class HarnessReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val n = intent.getIntExtra("n", 3000)
        val seed = intent.getIntExtra("seed", 7)
        val levels = (intent.getStringExtra("levels") ?: "0.24").split(",").mapNotNull { it.trim().toFloatOrNull() }
        val ambs = (intent.getStringExtra("amb") ?: "").split(",").mapNotNull { it.trim().toIntOrNull() } // ambiguous-rival margin per level, optional
        val slip = (intent.getStringExtra("slip") ?: "0").toFloatOrNull() ?: 0f // 0: every tap at a key centre; 0.35: a slipped tap lands that far from the wrong key towards the right one
        val margins = (intent.getStringExtra("margins") ?: "").split(",").mapNotNull { it.trim().toIntOrNull() } // one per level, optional
        Thread {
            try {
                Harness(context.applicationContext, n, seed, levels, margins, slip, ambs).run()
            } catch (t: Throwable) {
                Log.e("FrostHarness", "failed: ${t.javaClass.simpleName}: ${t.message}")
                File(context.filesDir, "harness-result.json").writeText("{\"error\":\"${t.javaClass.simpleName}: ${t.message?.replace('"', '\'')}\"}")
            }
        }.start()
        pending.finish() // a long run must not hold the broadcast (ANR after ~10 s); the IME process stays alive
    }
}

private class Harness(val ctx: Context, val n: Int, val seedValue: Int, val levels: List<Float>, val margins: List<Int>, val slip: Float, val ambs: List<Int>) {
    val rnd = Random(seedValue.toLong())
    var auKnown: List<String> = emptyList() // words of the Australian list the engine does not know (must stay empty)
    private fun known0(w: String) = false
    var known: Set<String> = emptySet() // every word of the dictionary: a typo that is itself a word is not a typo
    val locale: Locale = Locale.UK // en-GB: the base for Australian English (colour, -ise)
    lateinit var keyboard: Keyboard
    lateinit var suggest: Suggest
    val center = HashMap<Char, Pair<Int, Int>>()
    val neighbours = HashMap<Char, List<Char>>()

    class Word(val text: String, val prob: Int)
    /** For a word: the most likely word before it according to the dictionary's own word pairs (so a typo can be typed with real context). */
    val prevWord = HashMap<String, Pair<String, Int>>()

    fun run() {
        var kb: Keyboard? = null
        for (i in 0 until 60) { kb = KeyboardSwitcher.getInstance().keyboard; if (kb != null) break; Thread.sleep(500) } // the keyboard is built a moment after it is shown
        keyboard = kb ?: error("the keyboard is not showing: start the test field first")
        buildGeometry()
        val facilitator = DictionaryFacilitatorImpl()
        facilitator.resetDictionaries(ctx, locale, false, false, false, true, "harness-", null) // own file names: never touches the live keyboard's dictionaries
        facilitator.waitForLoadingMainDictionaries(60, TimeUnit.SECONDS)
        check(facilitator.hasAtLeastOneInitializedMainDictionary()) { "the main dictionary did not load" }
        // the Australian word list loads on its own thread: wait until its words are known
        var waited = 0
        while (!facilitator.isValidSuggestionWord("smoko") && waited < 100) { Thread.sleep(100); waited++ }
        auKnown = auWords().filter { !facilitator.isValidSuggestionWord(it) && !known0(it) }
        suggest = Suggest(facilitator)
        val words = loadWords()
        known = words.mapTo(HashSet()) { it.text.lowercase(locale) }
        buildPairs(words)
        val typoWords = sample(words.filter { it.text.length >= 4 && it.text.all { c -> c in 'a'..'z' } }, n)
        val hard = hardWords()
        val out = StringBuilder("{\n")
        out.append("\"auWordsUnknownToEngine\":[${auKnown.joinToString(",") { "\"$it\"" }}],\"seed\":$seedValue,\"n\":$n,\"dictionaryWords\":${words.size},\"levels\":[\n")
        val ctxJson = ArrayList<String>()
        val mc = mustCorrect().map { (typed, want) -> val r = evaluate(typed); Triple(typed, want, if (r.corrected) r.raw else typed) }
        val mcMisses = mc.filter { it.second != it.third }.map { "${it.first}>${it.third} want ${it.second}" }
        val mcJson = "\"mustCorrect\":{\"total\":${mc.size},\"right\":${mc.size - mcMisses.size},\"misses\":[${mcMisses.joinToString(",") { "\"${it.replace("\"", "'")}\"" }}]},"
        levels.forEachIndexed { li, confidence ->
            FrostAutocorrectPolicy.marginPercent = margins.getOrNull(li) ?: FrostAutocorrectPolicy.marginPercent
            FrostAutocorrectPolicy.ambiguousMarginPercent = ambs.getOrNull(li) ?: FrostAutocorrectPolicy.ambiguousMarginPercent
            suggestNanos.clear()
            val amb = IntArray(4); val clear = IntArray(4) // total, right, wrong, left alone: typos with and without another real word one slip away
            val threshold = setConfidence(confidence)
            val typoSet = makeTypos(typoWords) // same seed per level: the typos are the same set at every level
            val res = Result()
            for (t in typoSet) {
                val r = evaluate(t.typed, null, t.slipAt, t.intended)
                val right = r.corrected && r.result == t.gold
                val wrong = r.corrected && r.result != t.gold
                res.count(t.cls, right, wrong, !r.corrected, r.top3.contains(t.gold))
                val a = if (hasOtherWordOneSlipAway(t.typed, t.gold)) amb else clear
                a[0]++; if (right) a[1]++; if (wrong) a[2]++; if (!r.corrected) a[3]++
                if (!right && res.misses.size < 30) res.misses.add("${t.typed}>${if (r.corrected) r.result else "(left)"} want ${t.gold} [${t.cls}]")
            }
            // the same typos again, those whose intended word has a known word before it: without and with that word as context
            val ctxSet = typoSet.filter { prevWord.containsKey(it.gold) }.take(700) // a capped sample: each typo is typed twice more
            val noCtx = IntArray(3); val withCtx = IntArray(3) // right, wrong, left alone
            for (t in ctxSet) {
                for ((arr, prev) in listOf(noCtx to null, withCtx to prevWord[t.gold]!!.first)) {
                    val r = evaluate(t.typed, prev, t.slipAt, t.intended)
                    if (!r.corrected) arr[2]++ else if (r.result == t.gold) arr[0]++ else arr[1]++
                }
            }
            ctxJson.add("{\"typos\":${ctxSet.size},\"noContext\":{\"right\":${noCtx[0]},\"wrong\":${noCtx[1]},\"left\":${noCtx[2]}},\"withContext\":{\"right\":${withCtx[0]},\"wrong\":${withCtx[1]},\"left\":${withCtx[2]}}}")
            val clean = typoWords.map { it.text } + hard
            var changed = 0
            val falseSamples = ArrayList<String>()
            for (w in clean) {
                val r = evaluate(w)
                if (r.corrected && r.result != w) {
                    changed++
                    if (falseSamples.size < 30) falseSamples.add("$w>${r.result}")
                }
            }
            val sorted = suggestNanos.sorted(); fun q(p: Int) = if (sorted.isEmpty()) 0.0 else Math.round(sorted[minOf(sorted.size - 1, (p / 100.0 * sorted.size).toInt())] / 1000.0) / 1000.0
            val timing = "{\"queries\":${sorted.size},\"p50\":${q(50)},\"p95\":${q(95)},\"max\":${q(100)}}"
            fun grp(a: IntArray) = "{\"total\":${a[0]},\"right\":${a[1]},\"wrong\":${a[2]},\"left\":${a[3]}}"
            out.append(res.json(confidence, threshold, clean.size, changed, falseSamples).removeSuffix("}") + ",\"ambiguousTypos\":${grp(amb)},\"unambiguousTypos\":${grp(clear)},\"suggestMs\":$timing}")
            if (li < levels.size - 1) out.append(",")
            out.append("\n")
        }
        out.append("],${mcJson}\"contextPerLevel\":[${ctxJson.joinToString(",")}],\"marginPercentPerLevel\":[${levels.indices.joinToString(",") { (margins.getOrNull(it) ?: FrostAutocorrectPolicy.marginPercent).toString() }}],\"ambMarginPerLevel\":[${levels.indices.joinToString(",") { (ambs.getOrNull(it) ?: FrostAutocorrectPolicy.ambiguousMarginPercent).toString() }}]}\n")
        File(ctx.filesDir, "harness-result.json").writeText(out.toString())
        Log.e("FrostHarness", "done: ${levels.size} levels, $n typo words")
    }

    // ---- geometry: the centre of every letter key, and which keys sit next to each other ----
    fun keyAt(c: Char) = keyboard.getKey(c.code) ?: keyboard.getKey(c.uppercaseChar().code)

    fun buildGeometry() {
        for (c in 'a'..'z') {
            val k = keyAt(c) ?: error("no key for $c on this keyboard")
            center[c] = (k.x + k.width / 2) to (k.y + k.height / 2)
        }
        val keyWidth = keyAt('a')!!.width.toDouble()
        for (c in 'a'..'z') {
            val (cx, cy) = center[c]!!
            neighbours[c] = ('a'..'z').filter { o ->
                o != c && center[o]!!.let { (ox, oy) -> hypot((ox - cx).toDouble(), (oy - cy).toDouble()) < keyWidth * 1.45 }
            }
        }
    }

    // ---- the word list: every word of the English dictionary with its probability ----
    fun loadWords(): List<Word> {
        val file = File(ctx.cacheDir, "harness-main.dict")
        ctx.assets.open("dicts/main_en-GB.dict").use { i -> file.outputStream().use { o -> i.copyTo(o) } }
        val dict = BinaryDictionary(file.absolutePath, 0, file.length(), false, locale, "main", false)
        val words = ArrayList<Word>()
        var token = 0
        do {
            val r = dict.getNextWordProperty(token)
            val wp = r.mWordProperty ?: break
            if (!wp.mIsNotAWord && !wp.mIsPossiblyOffensive && !wp.mIsBeginningOfSentence && wp.mWord.isNotEmpty()) {
                words.add(Word(wp.mWord, wp.mProbabilityInfo.mProbability))
                if (wp.mWord.all { it in 'a'..'z' }) for (ng in (wp.mNgrams ?: emptyList<helium314.keyboard.latin.makedict.NgramProperty>())) {
                    val target = ng.mTargetWord.mWord
                    val prob = ng.mTargetWord.mProbabilityInfo.mProbability
                    if (target.all { it in 'a'..'z' } && prob > (prevWord[target]?.second ?: -1)) prevWord[target] = wp.mWord to prob
                }
            }
            token = r.mNextToken
        } while (token != 0)
        dict.close()
        file.delete()
        return words
    }

    /** Word pairs from the engine itself: for each of the 400 most common words, the words it predicts next. A typo of a predicted word is typed after that word. */
    fun buildPairs(words: List<Word>) {
        val settings = Settings.getValues().mSettingsValuesForSuggestion
        for (p in words.filter { w -> w.text.all { it in 'a'..'z' } }.sortedByDescending { it.prob }.take(400)) {
            val predicted = suggest.getSuggestedWords(WordComposer(), NgramContext(NgramContext.WordInfo(p.text)), keyboard, settings, true, SuggestedWords.INPUT_STYLE_PREDICTION, 0)
            for (i in 0 until predicted.size()) {
                val w = predicted.getWord(i)
                if (w != null && w.length >= 4 && w.all { it in 'a'..'z' } && !prevWord.containsKey(w)) prevWord[w] = p.text to 0
            }
        }
        Log.e("FrostHarness", "word pairs: ${prevWord.size}")
    }

    /** n words picked by frequency (weight grows with the dictionary probability), without repeats, with the fixed seed. */
    fun sample(pool: List<Word>, count: Int): List<Word> {
        val weights = pool.map { (it.prob + 1.0).pow(3.0) }
        val total = weights.sum()
        val chosen = LinkedHashSet<Int>()
        var guard = 0
        while (chosen.size < minOf(count, pool.size) && guard++ < count * 50) {
            var x = rnd.nextDouble() * total
            var i = 0
            while (i < pool.size - 1 && x > weights[i]) { x -= weights[i]; i++ }
            chosen.add(i)
        }
        return chosen.map { pool[it] }
    }

    // ---- typos made from the keyboard's own geometry ----
    class Typo(val typed: String, val gold: String, val cls: String, val slipAt: Int = -1, val intended: Char = ' ')

    fun makeTypos(words: List<Word>): List<Typo> {
        val r = Random(99)
        val out = ArrayList<Typo>()
        for (w in words) {
            val s = w.text
            val kind = r.nextInt(100)
            val i = 1 + r.nextInt(s.length - 1) // never the first letter: people rarely miss it, and iOS leans on it
            val typed: String
            val cls: String
            var slipAt = -1
            when {
                kind < 40 -> { // a neighbouring key instead of the right one
                    val nb = neighbours[s[i]] ?: continue
                    if (nb.isEmpty()) continue
                    typed = s.substring(0, i) + nb[r.nextInt(nb.size)] + s.substring(i + 1); cls = "neighbour-key"; slipAt = i
                }
                kind < 60 -> { typed = s.removeRange(i, i + 1); cls = "missing-letter" }
                kind < 75 -> { // an extra neighbouring key
                    val nb = neighbours[s[i]] ?: continue
                    if (nb.isEmpty()) continue
                    typed = s.substring(0, i) + nb[r.nextInt(nb.size)] + s.substring(i); cls = "extra-letter"; slipAt = -1
                }
                kind < 90 -> { // two letters swapped
                    if (i + 1 >= s.length || s[i] == s[i + 1]) continue
                    typed = s.substring(0, i) + s[i + 1] + s[i] + s.substring(i + 2); cls = "swapped-letters"
                }
                else -> { // a doubled letter typed once
                    val d = (1 until s.length).firstOrNull { s[it] == s[it - 1] } ?: continue
                    typed = s.removeRange(d, d + 1); cls = "lost-double"
                }
            }
            if (typed == s || typed.isEmpty() || typed in known) continue // a typo that is a real word cannot be told from the word meant
            out.add(Typo(typed, s, cls, slipAt, s[i]))
        }
        return out
    }

    /** Is there a dictionary word other than the intended one that is a single slip (insert, delete, replace, swap) away from what was typed? Then no policy can know which was meant. */
    fun hasOtherWordOneSlipAway(typed: String, gold: String): Boolean {
        val alphabet = "abcdefghijklmnopqrstuvwxyz"
        fun hit(w: String) = w != typed && w != gold && w in known
        for (i in typed.indices) {
            if (hit(typed.removeRange(i, i + 1))) return true
            for (c in alphabet) if (c != typed[i] && hit(typed.substring(0, i) + c + typed.substring(i + 1))) return true
            if (i + 1 < typed.length && hit(typed.substring(0, i) + typed[i + 1] + typed[i] + typed.substring(i + 2))) return true
        }
        for (i in 0..typed.length) for (c in alphabet) if (hit(typed.substring(0, i) + c + typed.substring(i))) return true
        return false
    }

    /** The Australian word list that ships with the app: every word on it is typed as a clean word and must not be changed. */
    fun auWords(): List<String> = ctx.assets.open("frost/au-words.txt").bufferedReader().readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }

    /** Typed without the apostrophe or capital: the keyboard must fix these (the iPhone does). typed to expected, exact case. */
    fun mustCorrect() = listOf(
        "dont" to "don't", "cant" to "can't", "wont" to "won't", "didnt" to "didn't", "doesnt" to "doesn't", "isnt" to "isn't", "wasnt" to "wasn't",
        "couldnt" to "couldn't", "wouldnt" to "wouldn't", "shouldnt" to "shouldn't", "arent" to "aren't", "hasnt" to "hasn't", "havent" to "haven't",
        "im" to "I'm", "ive" to "I've", "ill" to "I'll", "youre" to "you're", "theyre" to "they're", "thats" to "that's", "whats" to "what's", "lets" to "let's",
        "i" to "I", "teh" to "the", "recieve" to "receive", "definately" to "definitely", "seperate" to "separate", "occured" to "occurred", "tommorow" to "tomorrow",
    )

    fun hardWords() = auWords() + listOf(
        // slang and short forms people really type, and words a small dictionary may not hold
        "gonna", "wanna", "gotta", "lol", "omg", "ok", "okay", "yeah", "nope", "yep", "thx", "pls", "bday", "txt",
        // Australian
        "arvo", "servo", "brekky", "mate", "ute", "bogan", "thongs", "esky", "footy", "maccas", "bottlo", "smoko", "tradie",
        // places and names
        "sydney", "melbourne", "brisbane", "perth", "adelaide", "darwin", "hobart", "canberra", "kayla", "jackson", "nguyen", "oliver", "charlotte",
        // tech and brands
        "wifi", "bluetooth", "iphone", "android", "youtube", "google", "facebook", "instagram", "tiktok", "whatsapp", "emoji", "podcast", "email", "website",
        // spelling variants
        "colour", "favourite", "realise", "centre", "organise", "mum", "grey", "metre", "licence", "programme",
    )

    // ---- the engine ----
    class Eval(val corrected: Boolean, val result: String, val top3: List<String>, val raw: String = result)

    val suggestNanos = ArrayList<Long>() // how long each suggestion query took (engine only, key events excluded)

    fun evaluate(typed: String, prev: String? = null, slipAt: Int = -1, intended: Char = ' '): Eval {
        val composer = WordComposer()
        for (c in typed) {
            var (x, y) = center[c] ?: return Eval(false, typed, emptyList(), typed)
            if (slip > 0f && composer.size() == slipAt) { val (ix, iy) = center[intended] ?: (x to y); x = (x + (ix - x) * slip).toInt(); y = (y + (iy - y) * slip).toInt() }
            composer.applyProcessedEvent(Event.createSoftwareKeypressEvent(c.code, 0, x, y, false))
        }
        val t0 = System.nanoTime()
        val words: SuggestedWords = suggest.getSuggestedWords(
            composer, if (prev == null) NgramContext.getEmptyPrevWordsContext(0) else NgramContext(NgramContext.WordInfo(prev)), keyboard,
            Settings.getValues().mSettingsValuesForSuggestion, true, SuggestedWords.INPUT_STYLE_TYPING, 0
        )
        suggestNanos.add(System.nanoTime() - t0)
        val list = (0 until words.size()).map { words.getWord(it) }
        val corrected = words.mWillAutoCorrect && list.size > SuggestedWords.INDEX_OF_AUTO_CORRECTION
        val result = if (corrected) list[SuggestedWords.INDEX_OF_AUTO_CORRECTION] else typed
        return Eval(corrected, result.lowercase(locale), list.take(3).map { it.lowercase(locale) }, result)
    }

    /** Sets the auto-correction level the way the settings screen does and checks the live settings really changed; returns the threshold in force. */
    fun setConfidence(confidence: Float): Float {
        ctx.prefs().edit().putFloat(Settings.PREF_AUTO_CORRECT_CONFIDENCE, confidence).commit()
        val v = Settings.getValues()
        Settings.getInstance().loadSettings(ctx, v.mLocale, v.mInputAttributes)
        val expected = 0.5f - 0.5f * confidence.toDouble().pow(0.33).toFloat()
        val got = Settings.getValues().mAutoCorrectionThreshold
        check(Math.abs(got - expected) < 0.001f) { "settings did not take confidence $confidence (threshold $got, expected $expected): auto-correction may be off in this field" }
        suggest.setAutoCorrectionThreshold(got) // the harness owns its Suggest: LatinIME only feeds its own
        return got
    }

    class Result {
        val byClass = HashMap<String, IntArray>() // total, right, wrong, left alone, barHit
        val misses = ArrayList<String>()
        fun count(cls: String, right: Boolean, wrong: Boolean, left: Boolean, barHit: Boolean) {
            val a = byClass.getOrPut(cls) { IntArray(5) }
            a[0]++; if (right) a[1]++; if (wrong) a[2]++; if (left) a[3]++; if (barHit) a[4]++
        }

        fun json(confidence: Float, threshold: Float, cleanTotal: Int, cleanChanged: Int, falseSamples: List<String>): String {
            val sum = IntArray(5)
            byClass.values.forEach { a -> for (i in 0..4) sum[i] += a[i] }
            fun pct(a: Int, b: Int) = if (b == 0) 0.0 else Math.round(a * 10000.0 / b) / 100.0
            val classes = byClass.entries.sortedBy { it.key }.joinToString(",") { (k, a) ->
                "\"$k\":{\"total\":${a[0]},\"correctedRight\":${a[1]},\"correctedWrong\":${a[2]},\"leftAlone\":${a[3]},\"inBar\":${a[4]},\"correctionRate\":${pct(a[1], a[0])}}"
            }
            return "{\"confidence\":$confidence,\"threshold\":$threshold," +
                "\"typoWords\":${sum[0]},\"correctionRatePct\":${pct(sum[1], sum[0])},\"miscorrectionRatePct\":${pct(sum[2], sum[0])},\"leftAlonePct\":${pct(sum[3], sum[0])},\"barHitPct\":${pct(sum[4], sum[0])}," +
                "\"cleanWords\":$cleanTotal,\"falseCorrections\":$cleanChanged,\"falseCorrectionRatePct\":${pct(cleanChanged, cleanTotal)}," +
                "\"byClass\":{$classes},\"missSamples\":[${misses.joinToString(",") { "\"${it.replace("\"", "'")}\"" }}],\"falseCorrectionSamples\":[${falseSamples.joinToString(",") { "\"$it\"" }}]}"
        }
    }
}
