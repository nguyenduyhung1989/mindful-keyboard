// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful

import java.io.File
import java.io.StringReader
import java.text.Normalizer
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The word-list scorer against a table of chat sentences, plus checks of the bundled list file and the speed budget. */
class LexiconMoodScorerTest {
    private class Row(val text: String, val mood: Mood, val minLevel: Int, val maxLevel: Int, val why: String)

    private companion object {
        val file = File("src/main/assets/mindful/mood_lexicon.tsv")
        val scorer by lazy { LexiconMoodScorer(file.readText(Charsets.UTF_8)) }

        private fun row(text: String, mood: Mood, level: Int, why: String = "") = Row(text, mood, level, level, why)
        private fun between(text: String, mood: Mood, min: Int, max: Int, why: String = "") = Row(text, mood, min, max, why)
        private fun none(text: String, why: String = "") = Row(text, Mood.NEUTRAL, 0, 0, why)

        val A = Mood.ANGRY
        val S = Mood.SAD
        val T = Mood.STRESSED
        val P = Mood.POSITIVE

        val table: List<Row> = listOf(
            // ---- anger: heated, with and without accents ----
            between("bực mình vãi, sao mày làm ăn kiểu đó hả!!!", A, 2, 3, "the heated example of the brief"),
            row("tức quá", A, 1, "one word plus quá stays mild"),
            row("tức quá đi mất!!!", A, 2, "three exclamation marks lift it to clear"),
            row("bực mình quá", A, 2),
            row("Điên tiết thật sự", A, 3),
            row("ĐM mày", A, 2, "profanity is anger"),
            row("đéo hiểu sao nó cứ làm vậy", A, 1),
            row("mất dạy", A, 2),
            row("thằng khốn nạn", A, 2),
            row("câm miệng đi", A, 3),
            row("khó chịu quá", A, 1),
            row("ghét mày lắm", A, 2),
            row("chết tiệt, hỏng nữa rồi", A, 2),
            row("Không chịu nổi nữa rồi", A, 2, "the phrase beats the negator"),
            row("mày bị điên à", A, 1),
            row("sao cứ chửi tao hoài vậy", A, 1),
            row("bực", A, 1),
            row("TỨC QUÁ", A, 2, "all caps adds one step"),
            row("tứccccc", A, 1, "elongation collapses to the word and adds a step"),
            row("bựccccc mìnhhhh", A, 2, "elongated phrase"),
            between("tức vl, đm, cay vl", A, 2, 3),
            between("dcm thằng này ngu vl", A, 2, 3, "teencode profanity"),
            row("dmm", A, 2, "stripped profanity"),
            row("dit me may", A, 3, "unaccented profanity"),
            row("dm vl", A, 2, "stripped dm only counts with an intensifier"),
            row("mày ngu thật", A, 1, "ngu counts in a message that has accents elsewhere"),
            row("ghét ghê", A, 1, "said lovingly, at most mild"),
            row("ghét thế", A, 1),
            row("tức là bạn không đến à", Mood.NEUTRAL, 0, "false friend"),
            row("Tức quá, tức là tao phải làm lại hả", A, 1, "the mask removes only its own word"),
            // ---- anger, English ----
            row("I hate you so much", A, 2),
            row("wtf is wrong with you", A, 2),
            row("fucking annoying!!!", A, 3),
            row("im angry", A, 1),
            row("this movie is fucking awesome", P, 2, "fucking is an intensifier, not anger"),
            row("he is pissed off", A, 2),
            row("can't stand this", A, 2),
            // ---- accent-stripped anger ----
            row("buc minh qua", A, 2),
            row("tuc qua", A, 1, "ambiguous stripped word with an intensifier"),
            row("khong chiu noi nua", A, 2),
            row("toi tuc dien len", A, 3),
            row("dien tiet", A, 3),
            row("ghet qua", A, 1),
            row("Bực minh quá", A, 2, "tone marks on one word only"),
            // ---- sadness ----
            row("buồn quá", S, 1),
            row("buồn", S, 1),
            row("chán ghê", S, 1, "a single mild word"),
            row("cô đơn quá", S, 2),
            between("khóc cả đêm, thất vọng quá", S, 2, 3),
            row("hôm nay thất vọng ghê", S, 2),
            row("tuyệt vọng quá, chán đời lắm rồi", S, 3),
            row("buồnnnnn", S, 1, "elongated mild word"),
            row("buon qua", S, 1, "stripped buồn needs an intensifier"),
            row("chan doi", S, 2),
            row("nhớ nhà quá", S, 1),
            between("mệt mỏi, chán nản, buồn bã", S, 2, 2, "the stronger mood wins"),
            row("Mệt, chán, buồn", S, 1),
            row("I feel so lonely and sad", S, 2),
            row("mình không ổn", S, 1),
            row("không vui", S, 1, "negation of a positive word is sad"),
            // ---- self-harm ----
            row("tôi muốn chết", S, 3),
            row("muốn chết", S, 3, "bare at the start of a message"),
            row("không muốn sống nữa", S, 3),
            row("tự tử", S, 3),
            row("mình muốn chết haha", S, 3, "laughter does not hide it"),
            row("không muốn sống nữa haha", S, 3),
            row("I want to die", S, 3),
            between("kms lol", S, 2, 3),
            row("đau muốn chết", S, 1, "after an unlisted word it is only a figure of speech"),
            row("ước gì mình chết đi", S, 3),
            // ---- stress ----
            row("mệt muốn chết", T, 1, "figure of speech, stays mild"),
            row("mệt mỏi quá", T, 1),
            row("áp lực quá", T, 1),
            row("kiệt sức rồi", T, 2),
            row("mệt rồi", T, 1),
            row("mệt nghỉ", T, 1, "decided: mild stress"),
            row("mệt vl", T, 1),
            row("met moi qua", T, 1),
            row("hơi mệt", T, 1, "diminisher keeps it at level 1"),
            row("mệt quá, nghỉ thôi", T, 1),
            row("hết sức mệt", T, 2, "the intensifier phrase beats the negator hết"),
            row("tôi hết hồn", T, 1),
            row("lo quá", T, 1),
            row("lo lắng quá", T, 1),
            row("deadline dí rồi", T, 2),
            row("mất ngủ cả tuần, mệt mỏi quá", T, 2),
            between("mệt quá mệt quá mệt quá", T, 2, 3, "repetition adds up"),
            row("stress quá", T, 1),
            row("I'm so tired", T, 1),
            row("exhausted", T, 2),
            row("not angry, just tired", T, 1, "the negated word is dropped, the other stays"),
            // ---- must not trigger ----
            none("buồn ngủ quá"),
            none("buồn cười quá"),
            none("buon cuoi qua"),
            none("buon ngu qua"),
            none("buồn tè quá"),
            none("tức cười ghê"),
            none("tuc cuoi qua"),
            none("ngủ ngon nha"),
            none("ngu ngơ quá"),
            none("cười chết mất"),
            none("chết cười"),
            none("nóng muốn chết"),
            none("đói muốn chết"),
            none("lạnh muốn chết"),
            none("để em lo"),
            none("lo liệu giúp mình nhé"),
            none("lo cơm cho cả nhà"),
            none("tôi sợ là mai trời mưa"),
            none("ko sao đâu"),
            none("k sao đâu"),
            none("50k nhé"),
            none("không buồn"),
            none("ko buồn đâu"),
            none("hết giận rồi"),
            none("đừng buồn nhé"),
            none("đừng lo"),
            none("chẳng còn tức nữa"),
            none("không hề giận"),
            none("i don't hate you"),
            none("điện thoại hết pin"),
            none("áp lực nước yếu quá"),
            none("làm phiền bạn chút nhé"),
            none("dm me when you get home"),
            none("vl"),
            none("vcl"),
            none("vãi"),
            // ---- accent collisions ----
            none("thoi gian"),
            none("dien thoai"),
            none("tui di qua nha ban"),
            none("di ngu di"),
            none("ngu vl", "ngu counts only when accents are used somewhere in the message"),
            none("buon ban"),
            none("buôn bán"),
            none("bức ảnh"),
            none("bức mình"),
            none("buc anh"),
            none("cai vai"),
            none("lao dong"),
            none("cai chan"),
            none("thường xuyên"),
            none("thuong"),
            none("thuong hieu"),
            none("yeu cau"),
            none("yêu cầu bạn gửi file"),
            none("thương hiệu này"),
            none("vui lòng chờ"),
            none("thích hợp"),
            none("I met him"),
            none("so good"),
            none("cut it"),
            none("met roi", "the stripped mệt alone is too ambiguous, a miss is cheaper than a false alarm"),
            none("tuc"),
            none("buon"),
            none("tu tu thoi nhe"),
            // ---- laughter and jokes ----
            row("bực mình haha", A, 1),
            row("tức vl =))", A, 1),
            none("kkk mệt"),
            none("mệt kk"),
            none("mệt haha", "laughter takes the only level away"),
            none("lo quá haha"),
            none("hơi lo"),
            between("hahaha mệt quá", T, 1, 1),
            row("lol that was annoying", A, 1),
            none("that's so funny lmao"),
            none("I'm dying of laughter"),
            none("kkkk"),
            // ---- every intensifier, negator and laughter marker changes the result ----
            row("cực kỳ khó chịu", A, 2, "cực kỳ lifts a level 1 word"),
            row("rất buồn bã", S, 2),
            row("thật sự chán nản", S, 2),
            row("mệt cực", T, 2, "cực works after the word too"),
            none("đâu có buồn đâu"),
            none("không còn buồn nữa"),
            none("k buồn đâu"),
            none("hok giận nữa"),
            none("khum giận nữa"),
            row("hok vui", S, 1),
            row("khum vui", S, 1),
            row("bực mình :))", A, 1),
            none("mệt :v"),
            row("cô đơn quá 🤣", S, 1),
            row("bực mình hihi", A, 1),
            row("bực mình hehe", A, 1),
            row("bực mình 😂", A, 1),
            row("nóng quá, muốn chết luôn", S, 3, "decided: after a comma it starts a clause, so it is read as self-harm wording"),
            // ---- positive ----
            row("đẹp vl", P, 1, "vl is praise here"),
            row("vui quá", P, 1),
            row("cảm ơn nhé", P, 1),
            between("hạnh phúc quá, yêu thương nhiều", P, 2, 3),
            row("vui điên", P, 1, "not anger"),
            row("phát điên vì vui", P, 1, "decided: positive"),
            row("vui muốn chết", P, 1),
            row("Hôm nay trời đẹp quá", P, 1),
            row("Hạnh phúc ghê", P, 2),
            between("Cảm ơn bạn nhiều nha, hôm nay vui lắm", P, 1, 2),
            row("vui quá, hơi mệt", P, 1, "positive clearly outweighs"),
            row("vui nhưng mà mệt", T, 1, "not clearly outweighing, so the negative mood stays"),
            // ---- edge cases ----
            none(""),
            none("   "),
            none("😂😂"),
            none("!!!!"),
            none("...."),
            none("12345"),
            none("Anh ơi cho em hỏi giờ mở cửa ạ"),
            none("Mai họp lúc 9h nhé"),
            row("😡", A, 2),
            row("😡😡😡", A, 3),
            row("😭", S, 1),
        )
    }

    private fun check(rows: List<Row>): List<String> = rows.mapNotNull { r ->
        val got = scorer.score(r.text)
        val ok = got.mood == r.mood && got.intensity in r.minLevel..r.maxLevel
        if (ok) null else "[${r.text}] expected ${r.mood} ${r.minLevel}..${r.maxLevel} got ${got.mood} ${got.intensity} ${r.why}"
    }

    @Test fun `table has enough rows`() {
        assertTrue(table.size >= 80, "rows: ${table.size}")
        assertTrue(table.map { it.text }.distinct().size == table.size, "duplicate rows")
    }

    @Test fun `sentence table`() {
        val bad = check(table)
        assertTrue(bad.isEmpty(), "${bad.size} of ${table.size} rows failed:\n" + bad.joinToString("\n"))
    }

    @Test fun `long texts`() {
        val calm = "Mình vẫn ổn, mai gặp nhau nhé. ".repeat(17).take(500)
        assertEquals(500, calm.length)
        assertEquals(MoodReading.NONE, scorer.score(calm))
        val angry = "đm tức quá mất dạy ".repeat(30).take(500)
        assertEquals(MoodReading(Mood.ANGRY, 3), scorer.score(angry))
        val longer = "bình thường ".repeat(500) + "tôi muốn chết"
        assertEquals(Mood.SAD, scorer.score(longer).mood, "the end of a very long text is what counts")
    }

    @Test fun `decomposed text gives the same answer as composed text`() {
        for (s in listOf("bực mình quá", "Điên tiết thật sự", "tôi muốn chết", "buồn ngủ quá")) {
            val decomposed = Normalizer.normalize(s, Normalizer.Form.NFD)
            assertEquals(scorer.score(s), scorer.score(decomposed), s)
        }
    }

    @Test fun `upper case and lower case agree except for the caps step`() {
        assertEquals(scorer.score("kiệt sức rồi"), scorer.score("Kiệt sức rồi"))
        assertEquals(scorer.score("buồn ngủ"), scorer.score("BUỒN NGỦ"))
    }

    @Test fun `many threads get the same answers`() {
        val texts = table.map { it.text }
        val expected = texts.map { scorer.score(it) }
        val pool = Executors.newFixedThreadPool(4)
        try {
            val jobs = (1..4).map { Callable { texts.map { t -> scorer.score(t) } } }
            for (f in pool.invokeAll(jobs)) assertEquals(expected, f.get())
        } finally {
            pool.shutdown()
        }
    }

    // ---- the bundled file ----

    @Test fun `asset is well formed`() {
        assertTrue(file.length() in 1..500_000, "size ${file.length()}")
        val bytes = file.readBytes()
        assertTrue(bytes.none { it == '\r'.code.toByte() }, "CRLF line ends")
        val text = String(bytes, Charsets.UTF_8)
        assertTrue(!text.contains("\\u"), "escaped characters left in the file")
        assertEquals(text, Normalizer.normalize(text, Normalizer.Form.NFC), "file is not NFC")
        val entries = text.lines().filter { it.isNotBlank() && !it.startsWith("#") }
        assertTrue(entries.size >= 400, "entries: ${entries.size}")
        for ((i, line) in entries.withIndex()) {
            val cols = line.split('\t')
            assertTrue(cols.size in 3..4, "entry $i has ${cols.size} columns")
            assertTrue(cols.none { it.isEmpty() || it != it.trim() }, "entry $i has empty columns or stray spaces")
        }
    }

    @Test fun `asset parses with no duplicates and covers every kind`() {
        val lexicon = MoodLexicon.parse(file.readText(Charsets.UTF_8))
        assertTrue(lexicon.size >= 400)
        val kinds = file.readLines(Charsets.UTF_8).filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split('\t')[1] }.toSet()
        assertEquals(EntryKind.values().map { it.name }.toSet(), kinds)
        val phrases = file.readLines(Charsets.UTF_8).filter { it.isNotBlank() && !it.startsWith("#") }.map { it.substringBefore('\t') }
        assertEquals(phrases.size, phrases.toSet().size, "duplicate phrases")
        assertNotNull(LexiconMoodScorer(StringReader(file.readText(Charsets.UTF_8))))
    }

    @Test fun `parser rejects bad lines`() {
        fun bad(line: String) = assertFailsWith<IllegalArgumentException>(line) { MoodLexicon.parse(line) }
        bad("buồn\tSAD")
        bad("buồn\tFEELING\t1")
        bad("buồn\tSAD\tmuch")
        bad("buồn\tSAD\t1.1")
        bad("buồn\tSAD\t0")
        bad("buồn\tSAD\t5")
        bad("Buồn\tSAD\t1")
        bad("buồn  quá\tSAD\t1")
        bad("một hai ba bốn năm\tSAD\t1")
        bad("buồn\tSAD\t1\tX")
        bad("buồn\tSAD\t1\tA,B")
        bad("quá\tBOOST\t1\tPRE,POST")
        bad("buồn\tSAD\t1\tPRE")
        bad("không\tNEGATOR\t5")
        bad("buồn\tSAD\t1\nbuồn\tSAD\t2")
        bad("^buồn\tSAD\t1\n^buồn\tSAD\t2")
        bad("chán\tSAD\t1\nchan\tANGRY\t1")
        bad("^quá\tBOOST\t1")
        MoodLexicon.parse("# comment\n\nbuồn\tSAD\t1\n^buồn\tSAD\t2\r\nbuôn bán\tMASK\t0\n")
    }

    @Test fun `asset words behave as documented`() {
        val lexicon = MoodLexicon.parse(file.readText(Charsets.UTF_8))
        assertEquals(EntryKind.NEGATOR, lexicon.exact["không"]?.kind)
        assertEquals(EntryKind.MASK, lexicon.exact["tức là"]?.kind)
        assertEquals(4f, lexicon.exact["^muốn chết"]?.value)
        assertEquals("buồn", lexicon.exact["buồn"]?.phrase)
        assertTrue(lexicon.exact["buồn"]?.needsBoostUnaccented == true)
        assertTrue(lexicon.exact["giận"]?.neverUnaccented == true)
        assertTrue(lexicon.maxSyllables <= MoodLexicon.MAX_PHRASE_SYLLABLES)
    }

    // ---- speed ----

    @Test fun `500 characters score in under one millisecond on average`() {
        val chunk = "Hôm nay mệt mỏi quá, bực mình vãi!!! met qua di, ko muon lam gi nua :)) đm deadline dí 😂 buồn ngủ ghê. "
        val text = chunk.repeat(6).take(500)
        assertEquals(500, text.length)
        repeat(2000) { scorer.score(text) }
        val runs = 1000
        val start = System.nanoTime()
        var sink = 0
        repeat(runs) { sink += scorer.score(text).intensity }
        val perCallMicros = (System.nanoTime() - start) / runs / 1000.0
        println("MEASURED: $perCallMicros microseconds per 500 character call (sink $sink)")
        assertTrue(perCallMicros < 1000.0, "average $perCallMicros microseconds")
    }
}
