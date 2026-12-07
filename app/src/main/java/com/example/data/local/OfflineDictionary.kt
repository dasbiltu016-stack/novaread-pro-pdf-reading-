package com.example.data.local

data class DictionaryEntry(
    val word: String,
    val phonetic: String,
    val partOfSpeech: String,
    val definition: String,
    val synonyms: List<String> = emptyList()
)

object OfflineDictionary {

    private val entries: Map<String, DictionaryEntry> = listOf(
        DictionaryEntry("equanimity", "/ˌiːkwəˈnɪmɪti/", "noun", "Mental calmness, composure, and evenness of temper, especially in a difficult situation.", listOf("composure", "serenity", "poise")),
        DictionaryEntry("stoic", "/ˈstəʊɪk/", "adjective", "Enduring pain and hardship without showing one's feelings or complaining; relating to Stoicism.", listOf("resolute", "unflinching", "steadfast")),
        DictionaryEntry("virtue", "/ˈvɜːtʃuː/", "noun", "Behavior showing high moral standards; a quality considered morally good or desirable.", listOf("integrity", "rectitude", "excellence")),
        DictionaryEntry("providence", "/ˈprɒvɪdəns/", "noun", "The protective care of God or of nature as a spiritual power; timely preparation for future eventualities.", listOf("foresight", "prudence", "destiny")),
        DictionaryEntry("tranquility", "/træŋˈkwɪlɪti/", "noun", "The quality or state of being tranquil; calm and peaceful stillness.", listOf("serenity", "peace", "calmness")),
        DictionaryEntry("ephemeral", "/ɪˈfɛmərəl/", "adjective", "Lasting for a very short time; transitory and fleeting.", listOf("fleeting", "transient", "brief")),
        DictionaryEntry("magnanimous", "/mæɡˈnænɪməs/", "adjective", "Generous or forgiving, especially toward a rival or less powerful person.", listOf("generous", "chivalrous", "noble")),
        DictionaryEntry("prudence", "/ˈpruːdəns/", "noun", "The quality of being prudent; cautiousness and sound practical judgment.", listOf("wisdom", "discretion", "sagacity")),
        DictionaryEntry("temperance", "/ˈtɛmpərəns/", "noun", "Moderation or voluntary self-restraint in action, thought, or appetite.", listOf("restraint", "moderation", "sobriety")),
        DictionaryEntry("fortitude", "/ˈfɔːtɪtjuːd/", "noun", "Courage in pain or adversity.", listOf("courage", "grit", "resilience")),
        DictionaryEntry("stratagem", "/ˈstrætədʒəm/", "noun", "A plan or scheme, especially one used to outwit an opponent or achieve an end.", listOf("tactic", "maneuver", "ruse")),
        DictionaryEntry("deception", "/dɪˈsɛpʃən/", "noun", "The act of deceiving or misleading someone; a trick or illusion.", listOf("subterfuge", "artifice", "guile")),
        DictionaryEntry("subdue", "/səbˈdjuː/", "verb", "Overcome, quiet, or bring under control by force or persuasion.", listOf("conquer", "quell", "pacify")),
        DictionaryEntry("sagacious", "/səˈɡeɪʃəs/", "adjective", "Having or showing keen mental discernment and good judgment; wise.", listOf("wise", "shrewd", "perspicacious")),
        DictionaryEntry("adversary", "/ˈædvəsəri/", "noun", "One's opponent in a contest, conflict, or dispute.", listOf("opponent", "rival", "foe")),
        DictionaryEntry("discipline", "/ˈdɪsɪplɪn/", "noun", "Controlled, orderly behavior resulting from training or self-regulation.", listOf("self-control", "order", "regimen")),
        DictionaryEntry("terrain", "/təˈreɪn/", "noun", "A stretch of land, especially with regard to its physical features.", listOf("topography", "ground", "landscape")),
        DictionaryEntry("momentum", "/məʊˈmɛntəm/", "noun", "The impetus and driving force gained by the development of a process or course of events.", listOf("impetus", "drive", "velocity")),
        DictionaryEntry("bohemia", "/bəʊˈhiːmiə/", "noun", "A historic region in central Europe (modern Czech Republic), or an unconventional artistic community.", listOf("artistic enclave", "counterculture")),
        DictionaryEntry("monarch", "/ˈmɒnək/", "noun", "A sovereign head of state, especially a king, queen, or emperor.", listOf("sovereign", "ruler", "potentate")),
        DictionaryEntry("deduction", "/dɪˈdʌkʃən/", "noun", "The inference of particular instances by reference to a general law or principle.", listOf("inference", "reasoning", "conclusion")),
        DictionaryEntry("peculiar", "/pɪˈkjuːliə/", "adjective", "Strange or unusual; belonging exclusively to a particular person, place, or thing.", listOf("unusual", "singular", "distinctive")),
        DictionaryEntry("cipher", "/ˈsaɪfə/", "noun", "A secret or disguised way of writing; a code.", listOf("code", "cryptogram", "encryption")),
        DictionaryEntry("countenance", "/ˈkaʊntɪnəns/", "noun", "A person's face or facial expression; support or approval.", listOf("visage", "expression", "demeanor")),
        DictionaryEntry("incognito", "/ˌɪnkɒɡˈniːtəʊ/", "adverb", "Having one's true identity concealed.", listOf("disguised", "anonymous", "undercover")),
        DictionaryEntry("scandal", "/ˈskændəl/", "noun", "An action or event regarded as morally or legally wrong and causing general public outrage.", listOf("disgrace", "outrage", "infamy")),
        DictionaryEntry("conjecture", "/kənˈdʒɛktʃə/", "noun", "An opinion or conclusion formed on the basis of incomplete information.", listOf("speculation", "surmise", "hypothesis")),
        DictionaryEntry("perseverance", "/ˌpɜːsɪˈvɪərəns/", "noun", "Persistence in doing something despite difficulty or delay in achieving success.", listOf("tenacity", "persistence", "resolve")),
        DictionaryEntry("reverie", "/ˈrɛvəri/", "noun", "A state of being pleasantly lost in one's thoughts; a daydream.", listOf("daydream", "musing", "contemplation")),
        DictionaryEntry("solitude", "/ˈsɒlɪtjuːd/", "noun", "The state or situation of being alone, often peacefully or reflectively.", listOf("seclusion", "isolation", "privacy")),
        DictionaryEntry("eloquence", "/ˈɛləkwəns/", "noun", "Fluent or persuasive speaking or writing.", listOf("articulateness", "fluency", "rhetoric")),
        DictionaryEntry("luminosity", "/ˌluːmɪˈnɒsɪti/", "noun", "The quality of emitting or reflecting steady, glowing light.", listOf("radiance", "brilliance", "luster")),
        DictionaryEntry("palimpsest", "/ˈpælɪmpsɛst/", "noun", "A manuscript on which earlier writing has been effaced to make room for later text.", listOf("manuscript", "parchment")),
        DictionaryEntry("lexicon", "/ˈlɛksɪkɒn/", "noun", "The vocabulary of a person, language, or branch of knowledge; a dictionary.", listOf("vocabulary", "glossary", "dictionary")),
        DictionaryEntry("verisimilitude", "/ˌvɛrɪsɪˈmɪlɪtjuːd/", "noun", "The appearance of being true or real.", listOf("realism", "authenticity", "plausibility")),
        DictionaryEntry("catharsis", "/kəˈθɑːsɪs/", "noun", "The process of releasing, and thereby providing relief from, strong or repressed emotions.", listOf("purgation", "release", "relief")),
        DictionaryEntry("melancholy", "/ˈmɛlənkɒli/", "noun", "A feeling of pensive sadness, typically with no obvious cause.", listOf("wistfulness", "sorrow", "pensiveness")),
        DictionaryEntry("paradox", "/ˈpærədɒks/", "noun", "A seemingly absurd or self-contradictory statement that when investigated may prove to be true.", listOf("contradiction", "enigma", "anomaly")),
        DictionaryEntry("empathy", "/ˈɛmpəθi/", "noun", "The ability to understand and share the feelings of another.", listOf("compassion", "sympathy", "understanding")),
        DictionaryEntry("resilience", "/rɪˈzɪliəns/", "noun", "The capacity to withstand or to recover quickly from difficulties; toughness.", listOf("toughness", "adaptability", "stamina")),
        DictionaryEntry("contemplation", "/ˌkɒntəmˈpleɪʃən/", "noun", "The action of looking thoughtfully at something for a long time; deep reflective thought.", listOf("reflection", "meditation", "pondering")),
        DictionaryEntry("reason", "/ˈriːzən/", "noun", "The power of the mind to think, understand, and form judgments logically.", listOf("intellect", "logic", "rationality")),
        DictionaryEntry("nature", "/ˈneɪtʃə/", "noun", "The phenomena of the physical world collectively, or the inherent character of a thing.", listOf("essence", "character", "cosmos")),
        DictionaryEntry("wisdom", "/ˈwɪzdəm/", "noun", "The quality of having experience, knowledge, and sound judgment.", listOf("sagacity", "insight", "discernment")),
        DictionaryEntry("victory", "/ˈvɪktəri/", "noun", "An act of defeating an enemy or opponent in a battle, game, or other competition.", listOf("triumph", "conquest", "success")),
        DictionaryEntry("strategy", "/ˈstrætɪdʒi/", "noun", "A plan of action designed to achieve a long-term or overall aim.", listOf("plan", "blueprint", "campaign")),
        DictionaryEntry("harmony", "/ˈhɑːməni/", "noun", "The quality of forming a pleasing and consistent whole; agreement in feeling or action.", listOf("concord", "balance", "accord")),
        DictionaryEntry("clarity", "/ˈklærɪti/", "noun", "The quality of being coherent, intelligible, and sharply clear.", listOf("lucidity", "precision", "clearness")),
        DictionaryEntry("perception", "/pəˈsɛpʃən/", "noun", "The ability to see, hear, or become aware of something through the senses or mind.", listOf("awareness", "insight", "observation")),
        DictionaryEntry("observe", "/əbˈzɜːv/", "verb", "To notice or perceive something and register it as being significant.", listOf("watch", "note", "perceive"))
    ).associateBy { it.word.lowercase() }

    fun lookup(rawWord: String): DictionaryEntry? {
        val clean = rawWord.trim().lowercase().replace(Regex("[^a-z]"), "")
        if (clean.isEmpty()) return null
        entries[clean]?.let { return it }

        // Basic English morphological stemming fallback
        val candidates = buildList {
            if (clean.endsWith("ies") && clean.length > 4) add(clean.dropLast(3) + "y")
            if (clean.endsWith("es") && clean.length > 3) add(clean.dropLast(2))
            if (clean.endsWith("s") && clean.length > 3) add(clean.dropLast(1))
            if (clean.endsWith("ed") && clean.length > 3) {
                add(clean.dropLast(2))
                add(clean.dropLast(1))
            }
            if (clean.endsWith("ing") && clean.length > 4) {
                add(clean.dropLast(3))
                add(clean.dropLast(3) + "e")
            }
            if (clean.endsWith("ly") && clean.length > 4) add(clean.dropLast(2))
        }
        return candidates.firstNotNullOfOrNull { entries[it] }
    }

    fun searchPrefix(query: String): List<DictionaryEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return entries.values.take(15)
        return entries.values.filter {
            it.word.contains(q) || it.definition.lowercase().contains(q)
        }.take(25)
    }

    fun allWords(): List<DictionaryEntry> = entries.values.sortedBy { it.word }
}
