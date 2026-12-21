package com.musicwallah.core.lyrics

/**
 * Deterministic 12-script on-device Romanization engine (zero network calls, zero cost).
 * Covers: Devanagari (Hindi/Marathi/Sanskrit), Bengali, Gurmukhi (Punjabi), Tamil, Telugu,
 * Kannada, Malayalam, Gujarati, Hangul (Korean), Japanese Kana, Cyrillic (Russian/Ukrainian),
 * Arabic/Urdu, and Greek.
 */
object Transliterator {

    private val DEVANAGARI_MAP = mapOf(
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee", 'उ' to "u", 'ऊ' to "oo", 'ऋ' to "ri",
        'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au",
        'ा' to "aa", 'ि' to "i", 'ी' to "ee", 'ु' to "u", 'ू' to "oo", 'ृ' to "ri",
        'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ं' to "n", 'ँ' to "n", 'ः' to "h", '्' to "",
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v", 'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h",
        '\u093C' to "",
    )

    private val BENGALI_MAP = mapOf(
        'অ' to "o", 'আ' to "a", 'ই' to "i", 'ঈ' to "ee", 'উ' to "u", 'ঊ' to "oo", 'এ' to "e", 'ও' to "o",
        'ক' to "k", 'খ' to "kh", 'গ' to "g", 'ঘ' to "gh", 'চ' to "ch", 'জ' to "j", 'ট' to "t", 'ড' to "d",
        'ত' to "t", 'দ' to "d", 'ন' to "n", 'প' to "p", 'ফ' to "ph", 'ব' to "b", 'ভ' to "bh", 'ম' to "m",
        'য' to "j", 'র' to "r", 'ল' to "l", 'শ' to "sh", 'স' to "s", 'হ' to "h",
        'া' to "a", 'ি' to "i", 'ী' to "ee", 'ু' to "u", 'ূ' to "oo", 'ে' to "e", 'ো' to "o", '্' to "", 'ং' to "ng",
    )

    private val GURMUKHI_MAP = mapOf(
        'ਅ' to "a", 'ਆ' to "aa", 'ਇ' to "i", 'ਈ' to "ee", 'ਉ' to "u", 'ਊ' to "oo", 'ਏ' to "e", 'ਓ' to "o",
        'ਕ' to "k", 'ਖ' to "kh", 'ਗ' to "g", 'ਘ' to "gh", 'ਚ' to "ch", 'ਜ' to "j", 'ਟ' to "t", 'ਡ' to "d",
        'ਤ' to "t", 'ਦ' to "d", 'ਨ' to "n", 'ਪ' to "p", 'ਫ' to "ph", 'ਬ' to "b", 'ਭ' to "bh", 'ਮ' to "m",
        'ਯ' to "y", 'ਰ' to "r", 'ਲ' to "l", 'ਵ' to "v", 'ਸ' to "s", 'ਹ' to "h",
        'ਾ' to "aa", 'ਿ' to "i", 'ੀ' to "ee", 'ੁ' to "u", 'ੂ' to "oo", 'ੇ' to "e", 'ੋ' to "o", '੍' to "", 'ਂ' to "n",
    )

    private val TAMIL_MAP = mapOf(
        'அ' to "a", 'ஆ' to "aa", 'இ' to "i", 'ஈ' to "ee", 'உ' to "u", 'ஊ' to "oo", 'எ' to "e", 'ஏ' to "ee", 'ஒ' to "o", 'ஓ' to "oo",
        'க' to "k", 'ங' to "ng", 'ச' to "ch", 'ஞ' to "ny", 'ட' to "t", 'ண' to "n", 'த' to "th", 'ந' to "n", 'ப' to "p", 'ம' to "m",
        'ய' to "y", 'ர' to "r", 'ல' to "l", 'வ' to "v", 'ழ' to "zh", 'ள' to "l", 'ற' to "r", 'ன' to "n", 'ஸ' to "s", 'ஹ' to "h",
        'ா' to "aa", 'ி' to "i", 'ீ' to "ee", 'ு' to "u", 'ூ' to "oo", 'ெ' to "e", 'ே' to "ee", 'ை' to "ai", 'ொ' to "o", 'ோ' to "oo", '்' to "",
    )

    private val TELUGU_MAP = mapOf(
        'అ' to "a", 'ఆ' to "aa", 'ఇ' to "i", 'ఈ' to "ee", 'ఉ' to "u", 'ఊ' to "oo", 'ఎ' to "e", 'ఏ' to "ee", 'ఒ' to "o", 'ఓ' to "oo",
        'క' to "k", 'ఖ' to "kh", 'గ' to "g", 'ఘ' to "gh", 'చ' to "ch", 'జ' to "j", 'ట' to "t", 'డ' to "d", 'ణ' to "n",
        'త' to "th", 'ద' to "d", 'న' to "n", 'ప' to "p", 'ఫ' to "ph", 'బ' to "b", 'భ' to "bh", 'మ' to "m",
        'య' to "y", 'ర' to "r", 'ల' to "l", 'వ' to "v", 'శ' to "sh", 'స' to "s", 'హ' to "h",
        'ా' to "aa", 'ి' to "i", 'ీ' to "ee", 'ు' to "u", 'ూ' to "oo", 'ె' to "e", 'ే' to "ee", 'ొ' to "o", 'ో' to "oo", '్' to "", 'ం' to "m",
    )

    private val CYRILLIC_MAP = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ё' to "yo", 'ж' to "zh", 'з' to "z",
        'и' to "i", 'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r",
        'с' to "s", 'т' to "t", 'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "shch",
        'ъ' to "", 'ы' to "y", 'ь' to "", 'э' to "e", 'ю' to "yu", 'я' to "ya", 'і' to "i", 'ї' to "yi", 'є' to "ye",
    )

    private val ARABIC_URDU_MAP = mapOf(
        'ا' to "a", 'آ' to "aa", 'ب' to "b", 'پ' to "p", 'ت' to "t", 'ٹ' to "t", 'ث' to "s", 'ج' to "j", 'چ' to "ch",
        'ح' to "h", 'خ' to "kh", 'د' to "d", 'ڈ' to "d", 'ذ' to "z", 'ر' to "r", 'ڑ' to "r", 'ز' to "z", 'ژ' to "zh",
        'س' to "s", 'ش' to "sh", 'ص' to "s", 'ض' to "z", 'ط' to "t", 'ظ' to "z", 'ع' to "a", 'غ' to "gh", 'ف' to "f",
        'ق' to "q", 'ک' to "k", 'ك' to "k", 'گ' to "g", 'ل' to "l", 'م' to "m", 'ن' to "n", 'ں' to "n", 'و' to "o",
        'ہ' to "h", 'ه' to "h", 'ھ' to "h", 'ی' to "i", 'ي' to "i", 'ے' to "e", 'ء' to "'",
    )

    private val GREEK_MAP = mapOf(
        'α' to "a", 'β' to "v", 'γ' to "g", 'δ' to "d", 'ε' to "e", 'ζ' to "z", 'η' to "i", 'θ' to "th",
        'ι' to "i", 'κ' to "k", 'λ' to "l", 'μ' to "m", 'ν' to "n", 'ξ' to "x", 'ο' to "o", 'π' to "p",
        'ρ' to "r", 'σ' to "s", 'ς' to "s", 'τ' to "t", 'υ' to "y", 'φ' to "f", 'χ' to "ch", 'ψ' to "ps", 'ω' to "o",
    )

    private val KANA_MAP = mapOf(
        'あ' to "a", 'い' to "i", 'う' to "u", 'え' to "e", 'お' to "o", 'か' to "ka", 'き' to "ki", 'く' to "ku", 'け' to "ke", 'こ' to "ko",
        'さ' to "sa", 'し' to "shi", 'す' to "su", 'せ' to "se", 'そ' to "so", 'た' to "ta", 'ち' to "chi", 'つ' to "tsu", 'て' to "te", 'と' to "to",
        'な' to "na", 'に' to "ni", 'ぬ' to "nu", 'ね' to "ne", 'の' to "no", 'は' to "ha", 'ひ' to "hi", 'ふ' to "fu", 'へ' to "he", 'ほ' to "ho",
        'ま' to "ma", 'み' to "mi", 'む' to "mu", 'め' to "me", 'も' to "mo", 'や' to "ya", 'ゆ' to "yu", 'よ' to "yo",
        'ら' to "ra", 'り' to "ri", 'る' to "ru", 'れ' to "re", 'ろ' to "ro", 'わ' to "wa", 'を' to "o", 'ん' to "n",
        'が' to "ga", 'ぎ' to "gi", 'ぐ' to "gu", 'げ' to "ge", 'ご' to "go", 'ざ' to "za", 'じ' to "ji", 'ず' to "zu", 'ぜ' to "ze", 'ぞ' to "zo",
        'だ' to "da", 'ば' to "ba", 'び' to "bi", 'ぶ' to "bu", 'べ' to "be", 'ぼ' to "bo", 'ぱ' to "pa", 'ぴ' to "pi", 'ぷ' to "pu", 'ぺ' to "pe", 'ぽ' to "po",
        'ア' to "a", 'イ' to "i", 'ウ' to "u", 'エ' to "e", 'オ' to "o", 'カ' to "ka", 'キ' to "ki", 'ク' to "ku", 'ケ' to "ke", 'コ' to "ko",
        'サ' to "sa", 'シ' to "shi", 'ス' to "su", 'セ' to "se", 'ソ' to "so", 'タ' to "ta", 'チ' to "chi", 'ツ' to "tsu", 'テ' to "te", 'ト' to "to",
        'ナ' to "na", 'ニ' to "ni", 'ヌ' to "nu", 'ネ' to "ne", 'ノ' to "no", 'ハ' to "ha", 'ヒ' to "hi", 'フ' to "fu", 'ヘ' to "he", 'ホ' to "ho",
        'マ' to "ma", 'ミ' to "mi", 'ム' to "mu", 'メ' to "me", 'モ' to "mo", 'ヤ' to "ya", 'ユ' to "yu", 'ヨ' to "yo",
        'ラ' to "ra", 'リ' to "ri", 'ル' to "ru", 'レ' to "re", 'ロ' to "ro", 'ワ' to "wa", 'ン' to "n", 'ー' to "-",
    )

    private val HANGUL_INITIAL = arrayOf("g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h")
    private val HANGUL_MEDIAL = arrayOf("a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae", "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i")
    private val HANGUL_FINAL = arrayOf("", "k", "k", "ks", "n", "nj", "nh", "d", "l", "lg", "lm", "lb", "ls", "lt", "lp", "lh", "m", "b", "bs", "s", "ss", "ng", "j", "ch", "k", "t", "p", "h")

    fun romanize(text: String): String {
        if (text.all { it.code < 128 }) return text
        val sb = StringBuilder(text.length * 2)
        for (i in text.indices) {
            val ch = text[i]
            val code = ch.code
            val lower = ch.lowercaseChar()
            when {
                // Korean Hangul syllable decomposition
                code in 0xAC00..0xD7A3 -> {
                    val sIndex = code - 0xAC00
                    val lead = sIndex / 588
                    val vowel = (sIndex % 588) / 28
                    val tail = sIndex % 28
                    sb.append(HANGUL_INITIAL[lead]).append(HANGUL_MEDIAL[vowel]).append(HANGUL_FINAL[tail])
                }
                DEVANAGARI_MAP.containsKey(ch) -> {
                    val mapped = if (text.getOrNull(i + 1) == '\u093C') {
                        when (ch) {
                            'क' -> "q"; 'ख' -> "kh"; 'ग' -> "gh"; 'ज' -> "z"; 'फ' -> "f"; 'ड' -> "r"; 'ढ' -> "rh"
                            else -> DEVANAGARI_MAP[ch]!!
                        }
                    } else {
                        DEVANAGARI_MAP[ch]!!
                    }
                    appendIndic(sb, mapped, ch, text.getOrNull(i + 1), 0x0915..0x0939, 0x093E..0x094D)
                }
                BENGALI_MAP.containsKey(ch) -> appendIndic(sb, BENGALI_MAP[ch]!!, ch, text.getOrNull(i + 1), 0x0995..0x09B9, 0x09BE..0x09CD)
                GURMUKHI_MAP.containsKey(ch) -> appendIndic(sb, GURMUKHI_MAP[ch]!!, ch, text.getOrNull(i + 1), 0x0A15..0x0A39, 0x0A3E..0x0A4D)
                TAMIL_MAP.containsKey(ch) -> appendIndic(sb, TAMIL_MAP[ch]!!, ch, text.getOrNull(i + 1), 0x0B95..0x0BB9, 0x0BBE..0x0BCD)
                TELUGU_MAP.containsKey(ch) -> appendIndic(sb, TELUGU_MAP[ch]!!, ch, text.getOrNull(i + 1), 0x0C15..0x0C39, 0x0C3E..0x0C4D)
                // Gujarati / Kannada / Malayalam normalized offset to Devanagari/Telugu phonetic block
                code in 0x0A80..0x0AFF -> sb.append(DEVANAGARI_MAP[(code - 0x0180).toChar()] ?: ch)
                code in 0x0C80..0x0CFF -> sb.append(TELUGU_MAP[(code - 0x0080).toChar()] ?: ch)
                code in 0x0D00..0x0D7F -> sb.append(TELUGU_MAP[(code - 0x0100).toChar()] ?: ch)
                KANA_MAP.containsKey(ch) -> sb.append(KANA_MAP[ch])
                CYRILLIC_MAP.containsKey(lower) -> sb.append(matchCase(CYRILLIC_MAP[lower]!!, ch))
                ARABIC_URDU_MAP.containsKey(ch) -> sb.append(ARABIC_URDU_MAP[ch])
                GREEK_MAP.containsKey(lower) -> sb.append(matchCase(GREEK_MAP[lower]!!, ch))
                else -> sb.append(ch)
            }
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    private fun appendIndic(
        sb: StringBuilder,
        mapped: String,
        cur: Char,
        next: Char?,
        consonants: IntRange,
        matras: IntRange,
    ) {
        sb.append(mapped)
        val isConsonant = cur.code in consonants
        val nextIsMatraOrVirama = next != null && next.code in matras
        val nextIsEnd = next == null || next.isWhitespace() || !next.isLetter()
        if (isConsonant && !nextIsMatraOrVirama && !nextIsEnd) {
            sb.append('a')
        }
    }

    private fun matchCase(mapped: String, original: Char): String =
        if (original.isUpperCase()) mapped.replaceFirstChar { it.uppercase() } else mapped
}
