package com.franckrj.respawnirc.jvcode

/**
 * Les règles ont été relevées en comparant `text` et `renderedText` sur beaucoup de messages.
 */
object JVCodeParser {
    private val FRENCH_MONTHS = listOf(
        "janvier", "février", "mars", "avril", "mai", "juin",
        "juillet", "août", "septembre", "octobre", "novembre", "décembre"
    )
    private val datePattern = Regex("^([0-9]{2}) ([^ ]+) ([0-9]{4}) à ")
    private val lineEndPattern = Regex("\\r\\n?")
    private val spaceBeforeNewLinePattern = Regex("[$SPACE]+\\n")
    private val codePattern = Regex("<code>(?!</code>)(.*?)</code>", RegexOption.DOT_MATCHES_ALL)

    @JvmStatic
    fun parseMessage(text: String, publishedDate: String): List<Block> {
        return parse(text, isPostedAfterJVCodeIntroduction(publishedDate))
    }

    /* Une signature est celle que le compte a aujourd'hui, JVC l'affiche donc avec le JVCode
       actuel quel que soit l'âge du message. */
    @JvmStatic
    fun parseSignature(signature: String): List<Block> {
        return parse(signature, true)
    }

    /* Le JVCode est arrivé avec Respawn le 8 décembre 2014. JVC l'applique aussi aux messages
       plus anciens, mais à l'époque un « # » en début de ligne ou des apostrophes n'étaient que
       du texte. Une date illisible compte comme récente, pour qu'un changement de format côté
       JVC ne fasse pas perdre la mise en forme de tous les messages. */
    internal fun isPostedAfterJVCodeIntroduction(publishedDate: String): Boolean {
        val (day, monthName, year) = datePattern.find(publishedDate)?.destructured ?: return true
        val month = FRENCH_MONTHS.indexOf(monthName) + 1

        if (month == 0) {
            return true
        }

        return year.toInt() * 10_000 + month * 100 + day.toInt() >= 2014_12_08
    }

    internal fun parse(text: String, modern: Boolean): List<Block> {
        // « \r » est souvent remplacé par une espace plutôt que retiré, d'où « \n \n » pour une
        // ligne vide. Le caractère nul est réservé aux emplacements des blocs de code.
        val normalized = spaceBeforeNewLinePattern.replace(lineEndPattern.replace(text.replace(CODE_MARK, ""), "\n"), "\n")

        if (!modern) {
            return BlockParser(false, emptyList()).parseParagraphs(normalized.split("\n"))
        }

        // Un bloc de code s'étend souvent sur des lignes vides, il est donc sorti du texte
        // avant le découpage en lignes, et son contenu n'est pas interprété.
        val codes = mutableListOf<String>()
        val textWithoutCodes = codePattern.replace(normalized) { match ->
            codes.add(match.groupValues[1])
            CODE_MARK + (codes.size - 1) + CODE_MARK
        }

        return BlockParser(true, codes).parseQuotes(textWithoutCodes.split("\n").map(::splitQuote), 0)
    }
}

internal const val SPACE = " \\t\\u00A0"
internal const val CODE_MARK = "\u0000"
private const val MAX_QUOTE_DEPTH = 5

private val quoteMarkersPattern = Regex("^>(?:[$SPACE]*>){0,${MAX_QUOTE_DEPTH - 1}}")
private val listMarkersPattern = Regex("^([*#]+)[$SPACE]*")
private val blockSpoilerPattern = Regex("<spoil>(.*?)</spoil>", RegexOption.DOT_MATCHES_ALL)
private val codeOrSpoilerPattern = Regex("$CODE_MARK([0-9]+)$CODE_MARK|<spoil>([^\\n]*?)</spoil>")
private val urlPattern = Regex("https?://[^$SPACE\\n<>\"']+")
private val referencePattern = Regex("&(?:[A-Za-z][A-Za-z0-9]*|#[0-9]{1,7}|#[Xx][0-9A-Fa-f]{1,6});")
private val tagMarkerPattern = Regex("<(/?)([us])>")
// Le pack est ignoré par JVC (« p3w/1kki » donne « p/st/1kki »).
private val stickerPattern = Regex("\\[\\[[$SPACE]*sticker:[^/\\]$SPACE\\n<]*/([0-9A-Za-z-]+)\\]\\]")
private val videoLinks: Map<String, (String) -> String> = mapOf(
    "youtube" to { id -> "https://youtu.be/$id" },
    "dailymotion" to { id -> "https://dai.ly/$id" },
    "vimeo" to { id -> "https://vimeo.com/$id" },
    "vine" to { id -> "https://vine.co/v/$id" },
    "twitchvideo" to { id -> "https://www.twitch.tv/video/v/$id" }
)
// JVC ignore tout ce qui suit l'id (« ?t=1m15s », « |titre=… »). Les vidéos de JVC
// (« [[video:<id>]] ») restent du texte : leur adresse ne se déduit pas de l'id.
private val videoPattern = Regex(
    "\\[\\[[$SPACE]*(${videoLinks.keys.joinToString("|")}):([0-9A-Za-z_-]+)[^$SPACE\\n\\]|<]*(?:\\|[^\\]<\\n]*)?\\]\\]"
)
private val noelshackImagePattern = Regex("https?://image\\.noelshack\\.com/(?:fichiers|minis|fichiers-(?:xs|sm|md|lg))/([0-9]{4})/([0-9]{1,2})/(?:([0-9])/)?([^/]+)")
// Le jour (chiffre seul) n'existe que depuis mi-2017 ; le nom du fichier commence toujours par
// le timestamp de l'envoi, ce qui permet de les distinguer.
private val noelshackPagePattern = Regex("https?://(?:www\\.)?noelshack\\.com/([0-9]{4})-([0-9]{1,2})-(?:([0-9])-)?([0-9]{9,10}-[^/]+)")

private val SMILEYS = mapOf(
    ":-(" to "14.gif", ":-((" to "15.gif", ":-)" to "46.gif", ":-)))" to "23.gif", ":-d" to "40.gif", ":-p" to "31.gif",
    ":(" to "45.gif", ":)" to "1.gif", ":d)" to "4.gif", ":g)" to "3.gif", ":o))" to "12.gif", ":p)" to "7.gif",
    ":ange:" to "60.gif", ":banzai:" to "70.gif", ":bave:" to "71.gif", ":bravo:" to "69.gif", ":bye:" to "48.gif",
    ":cd:" to "5.gif", ":cimer:" to "cimer.gif", ":coeur:" to "54.gif", ":content:" to "24.gif", ":cool:" to "26.gif",
    ":cute:" to "nyu.gif", ":ddb:" to "ddb.gif", ":dehors:" to "52.gif", ":desole:" to "65.gif", ":diable:" to "61.gif",
    ":doute:" to "28.gif", ":dpdr:" to "49.gif", ":fete:" to "66.gif", ":fier:" to "53.gif", ":fish:" to "fish.png",
    ":fou:" to "50.gif", ":gba:" to "17.gif", ":globe:" to "6.gif", ":gne:" to "51.gif", ":gni:" to "62.gif",
    ":hap:" to "18.gif", ":hapoelparty:" to "hapoelparty.gif", ":hello:" to "29.gif", ":honte:" to "30.gif",
    ":hs:" to "64.gif", ":hum:" to "68.gif", ":lol:" to "32.gif", ":loveyou:" to "loveyou.gif", ":mac:" to "16.gif",
    ":malade:" to "8.gif", ":merci:" to "58.gif", ":monoeil:" to "34.gif", ":mort:" to "21.gif", ":nah:" to "19.gif",
    ":noel:" to "11.gif", ":non:" to "35.gif", ":non2:" to "33.gif", ":nonnon:" to "25.gif", ":objection:" to "objection.gif",
    ":ok:" to "36.gif", ":opps:" to "opps.gif", ":ouch:" to "22.gif", ":ouch2:" to "57.gif", ":oui:" to "37.gif",
    ":pacd:" to "10.gif", ":pacg:" to "9.gif", ":pave:" to "pave.gif", ":peur:" to "47.gif", ":pf:" to "pf.gif",
    ":play:" to "play.gif", ":question:" to "2.gif", ":rechercher:" to "38.gif", ":rire:" to "39.gif", ":rire2:" to "41.gif",
    ":rouge:" to "55.gif", ":salut:" to "42.gif", ":sarcastic:" to "43.gif", ":siffle:" to "siffle.gif", ":sleep:" to "27.gif",
    ":snif:" to "20.gif", ":snif2:" to "13.gif", ":sors:" to "56.gif", ":sournois:" to "67.gif", ":spoiler:" to "63.gif",
    ":svp:" to "59.gif", ":up:" to "44.gif"
)
// Le plus long d'abord, pour que « :-))) » ne soit pas lu comme « :-) ».
private val smileyPattern = Regex(
    SMILEYS.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) },
    RegexOption.IGNORE_CASE
)
// Ce qui peut précéder un smiley, relevé sur JVC : « hein:hap: » ou « irl?:hap: » restent du
// texte, « a>:hap: » et « [:)] » sont des smileys.
private const val SMILEY_BOUNDARIES = " \t\n <>'[]{}=|"

private class QuotedLine(val depth: Int, val content: String)

/* Citations : JVC ouvre au plus cinq niveaux et laisse les « > » suivants dans le texte. Les
   marqueurs peuvent être espacés, mais le premier doit commencer la ligne. */
private fun splitQuote(line: String): QuotedLine {
    val markers = quoteMarkersPattern.find(line)?.value ?: return QuotedLine(0, line)

    return QuotedLine(markers.count { it == '>' }, line.substring(markers.length).removePrefix(" "))
}

private class BlockParser(private val modern: Boolean, private val codes: List<String>) {
    /* Les citations sont traitées un niveau à la fois, ce qui garde l'arbre juste même quand les
       niveaux se suivent dans le désordre. */
    fun parseQuotes(lines: List<QuotedLine>, level: Int): List<Block> {
        val blocks = mutableListOf<Block>()
        var i = 0

        while (i < lines.size) {
            val isQuoted = lines[i].depth > level
            var j = i

            while (j < lines.size && (lines[j].depth > level) == isQuoted) {
                j += 1
            }

            if (isQuoted) {
                blocks.add(Block.Quote(parseQuotes(lines.subList(i, j), level + 1)))
            } else {
                blocks.addAll(parseSpoilers(lines.subList(i, j).map { it.content }))
            }
            i = j
        }

        return blocks
    }

    /* Un spoil dont le contenu tient sur une ligne reste dans la phrase (voir InlineParser),
       sinon il devient un bloc qui contient ses propres paragraphes. */
    private fun parseSpoilers(lines: List<String>): List<Block> {
        val text = lines.joinToString("\n")
        val blocks = mutableListOf<Block>()
        var last = 0

        for (match in blockSpoilerPattern.findAll(text)) {
            if ('\n' !in match.groupValues[1]) {
                continue
            }

            blocks.addAll(parseParagraphs(linesOf(text.substring(last, match.range.first))))
            blocks.add(Block.Spoiler(parseSpoilers(linesOf(match.groupValues[1]))))
            last = match.range.last + 1
        }

        blocks.addAll(parseParagraphs(linesOf(text.substring(last))))
        return blocks
    }

    private fun linesOf(text: String): List<String> = text.trim('\n').split("\n")

    /* Une ligne vide sépare deux paragraphes, et termine une liste. */
    fun parseParagraphs(lines: List<String>): List<Block> {
        val blocks = mutableListOf<Block>()
        val paragraph = mutableListOf<String>()

        fun flush() {
            if (paragraph.any { it.isNotBlank() }) {
                blocks.add(Block.Paragraph(parseInlines(paragraph.joinToString("\n"))))
            }
            paragraph.clear()
        }

        var i = 0
        while (i < lines.size) {
            if (listMarkersOf(lines[i]) != null) {
                flush()
                i = parseList(lines, i, blocks)
                continue
            }

            if (lines[i].isEmpty()) {
                flush()
            } else {
                // Une ligne qui commence encore par « > » dépasse les cinq niveaux de citation,
                // et JVC en fait un paragraphe à part.
                if (modern && lines[i].startsWith(">")) {
                    flush()
                }
                paragraph.add(lines[i])
            }
            i += 1
        }

        flush()
        return blocks
    }

    /* Listes à puces (« * ») et numérotées (« # »). Le nombre de marqueurs en début de ligne
       donne le niveau : « ** » ouvre une sous-liste dans la puce précédente, et une ligne qui a
       moins de marqueurs revient à ce niveau. Au même niveau, passer de « * » à « # » commence
       une autre liste. Retourne l'indice de la première ligne qui ne fait pas partie de la
       liste. */
    private fun parseList(lines: List<String>, start: Int, blocks: MutableList<Block>): Int {
        val openLists = mutableListOf<OpenList>()
        var i = start

        while (i < lines.size) {
            val markers = listMarkersOf(lines[i]) ?: break
            val prefix = markers.groupValues[1]
            val inlines = parseInlines(lines[i].substring(markers.range.last + 1))
            var common = 0

            while (common < openLists.size && common < prefix.length && openLists[common].marker == prefix[common]) {
                common += 1
            }
            while (openLists.size > common) {
                openLists.removeAt(openLists.lastIndex)
            }

            if (prefix.length == common) {
                openLists.last().addItem(inlines)
            } else {
                for (k in common until prefix.length) {
                    val list = OpenList(prefix[k])

                    if (openLists.isEmpty()) {
                        blocks.add(list.block)
                    } else {
                        openLists.last().lastItemSubLists.add(list.block)
                    }
                    openLists.add(list)
                    list.addItem(if (k == prefix.lastIndex) inlines else emptyList())
                }
            }
            i += 1
        }

        return i
    }

    /* Marqueurs de liste : une ligne qui n'a que « * » ou « # », sans texte après, reste du texte. */
    private fun listMarkersOf(line: String): MatchResult? {
        if (!modern) {
            return null
        }

        val markers = listMarkersPattern.find(line) ?: return null
        return if (markers.range.last + 1 < line.length) markers else null
    }

    private fun parseInlines(text: String): List<Inline> = InlineParser(modern, codes).parse(text)
}

private class OpenList(val marker: Char) {
    private val items = mutableListOf<Block.ListItem>()
    val block = Block.ItemList(marker == '#', items)
    var lastItemSubLists = mutableListOf<Block.ItemList>()
        private set

    fun addItem(inlines: List<Inline>) {
        lastItemSubLists = mutableListOf()
        items.add(Block.ListItem(inlines, lastItemSubLists))
    }
}

/* Texte d'un paragraphe ou d'une puce : il est lu de gauche à droite, en éléments (liens,
   smileys…) et en marques de style (gras, italique, balises). Une marque ouvre un style qui
   reçoit la suite du texte jusqu'à ce qu'il soit fermé. Une seule pile sert à tous les styles :
   les balises ne peuvent pas se croiser, et un style jamais fermé redevient le texte tapé. */
private class InlineParser(private val modern: Boolean, private val codes: List<String>) {
    private val root = mutableListOf<Inline>()
    private val openStyles = mutableListOf<OpenStyle>()
    private val pendingText = StringBuilder()
    private var isAtSmileyBoundary = true

    fun parse(text: String): List<Inline> {
        if (modern) {
            splitAtCodesAndSpoilers(text)
        } else {
            splitAtUrls(text)
        }
        flushText()
        while (openStyles.isNotEmpty()) {
            abandonLastStyle()
        }
        return root
    }

    private fun splitAtCodesAndSpoilers(text: String) {
        var last = 0

        for (match in codeOrSpoilerPattern.findAll(text)) {
            splitAtUrls(text.substring(last, match.range.first))

            val (codeIndex, spoilerContent) = match.destructured
            if (codeIndex.isNotEmpty()) {
                addElement(Inline.Code(codes[codeIndex.toInt()]))
            } else {
                addElement(Inline.Spoiler(InlineParser(true, codes).parse(spoilerContent)))
            }
            last = match.range.last + 1
        }

        splitAtUrls(text.substring(last))
    }

    private fun splitAtUrls(text: String) {
        var last = 0

        for (match in urlPattern.findAll(text)) {
            val url = withoutTrailingPunctuation(match.value)

            scan(text.substring(last, match.range.first))
            addElement(noelshackImageOf(url) ?: Inline.Link(url))
            scan(match.value.substring(url.length))
            last = match.range.last + 1
        }

        scan(text.substring(last))
    }

    /* Liens : la ponctuation finale appartient plus souvent à la phrase qu'à l'adresse. Une
       parenthèse fermante aussi, sauf si l'adresse en a ouvert une, comme c'est fréquent sur
       Wikipédia (« …/wiki/Paris_(France) »). */
    private fun withoutTrailingPunctuation(url: String): String {
        var result = url

        while (result.isNotEmpty()) {
            val lastChar = result.last()
            val partner = when (lastChar) {
                ')' -> '('
                ']' -> '['
                '[' -> ']'
                else -> null
            }
            val isUnbalanced = partner != null && result.count { it == lastChar } > result.count { it == partner }

            if (lastChar !in ".,;:!?" && !isUnbalanced) {
                break
            }
            result = result.dropLast(1)
        }

        return result
    }

    private fun scan(text: String) {
        var i = 0

        while (i < text.length) {
            i = scanAt(text, i)
        }
    }

    private fun scanAt(text: String, i: Int): Int {
        val char = text[i]

        if (char == '\n') {
            addElement(Inline.LineBreak)
            return i + 1
        }

        if (modern) {
            val end = when (char) {
                '[' -> scanVideoOrSticker(text, i)
                '&' -> referencePattern.matchAt(text, i)?.let { match ->
                    addElement(Inline.CharacterReference(match.value))
                    match.range.last + 1
                }
                '\'' -> scanApostrophes(text, i)
                '<' -> tagMarkerPattern.matchAt(text, i)?.let { match ->
                    addTagMarker(match)
                    match.range.last + 1
                }
                else -> null
            }

            if (end != null) {
                return end
            }
        }

        if (char == ':' && isAtSmileyBoundary) {
            val match = smileyPattern.matchAt(text, i)
            val file = match?.let { SMILEYS[it.value.lowercase()] }

            if (match != null && file != null) {
                addElement(Inline.Smiley(file))
                return match.range.last + 1
            }
        }

        pendingText.append(char)
        isAtSmileyBoundary = char in SMILEY_BOUNDARIES
        return i + 1
    }

    private fun scanVideoOrSticker(text: String, i: Int): Int? {
        val video = videoPattern.matchAt(text, i)
        if (video != null) {
            val (site, id) = video.destructured
            addElement(Inline.Link(videoLinks.getValue(site)(id)))
            return video.range.last + 1
        }

        val sticker = stickerPattern.matchAt(text, i)
        if (sticker != null) {
            addElement(Inline.Sticker(sticker.groupValues[1]))
            return sticker.range.last + 1
        }

        return null
    }

    private fun scanApostrophes(text: String, i: Int): Int? {
        var end = i
        while (end < text.length && text[end] == '\'') {
            end += 1
        }

        if (end - i < 2) {
            return null
        }

        addApostrophes(end - i)
        return end
    }

    /* Une suite d'apostrophes ferme d'abord les styles qu'elle peut fermer, du plus récent au
       plus ancien. Ce qui reste ouvre l'italique (deux), le gras (trois) ou les deux (cinq), avec
       au plus une apostrophe de plus qui reste du texte (« qu''''il''' ») ; sinon tout reste du
       texte. */
    private fun addApostrophes(count: Int) {
        flushText()
        var rest = count

        while (rest >= 2) {
            val top = openStyles.lastOrNull()

            if (top == null || top.isTag || top.source.length > rest) {
                break
            }

            rest -= top.source.length
            closeLastStyle()
        }

        val length = if (rest in apostropheStyles) rest else rest - 1
        val styles = apostropheStyles[length]
        if (styles != null) {
            openStyles.add(OpenStyle(styles, "'".repeat(length), false))
            rest -= length
        }
        pendingText.append("'".repeat(rest))
        isAtSmileyBoundary = true
    }

    private fun addTagMarker(match: MatchResult) {
        flushText()
        isAtSmileyBoundary = true
        val (slash, tag) = match.destructured
        val style = tagStyles.getValue(tag)

        if (slash.isEmpty()) {
            openStyles.add(OpenStyle(listOf(style), match.value, true))
            return
        }

        // Fermer une balise abandonne les styles ouverts après elle.
        val depth = openStyles.indexOfLast { it.isTag && it.styles[0] == style }
        if (depth == -1) {
            pendingText.append(match.value)
            return
        }

        while (openStyles.size > depth + 1) {
            abandonLastStyle()
        }
        closeLastStyle()
    }

    private fun closeLastStyle() {
        val style = openStyles.removeAt(openStyles.lastIndex)
        add(Inline.Styled(style.styles, style.inlines))
    }

    private fun abandonLastStyle() {
        val style = openStyles.removeAt(openStyles.lastIndex)
        add(Inline.Text(style.source))
        style.inlines.forEach(::add)
    }

    private fun addElement(inline: Inline) {
        flushText()
        add(inline)
        // Un smiley peut suivre un autre élément (« :bave::bave: » donne deux images), mais pas
        // une référence, qui se termine par « ; ».
        isAtSmileyBoundary = inline !is Inline.CharacterReference
    }

    private fun flushText() {
        if (pendingText.isNotEmpty()) {
            add(Inline.Text(pendingText.toString()))
            pendingText.clear()
        }
    }

    private fun add(inline: Inline) {
        val inlines = openStyles.lastOrNull()?.inlines ?: root
        val previous = inlines.lastOrNull()

        if (inline is Inline.Text && previous is Inline.Text) {
            inlines[inlines.lastIndex] = Inline.Text(previous.text + inline.text)
        } else {
            inlines.add(inline)
        }
    }
}

private class OpenStyle(val styles: List<Inline.Style>, val source: String, val isTag: Boolean) {
    val inlines = mutableListOf<Inline>()
}

private val apostropheStyles = mapOf(
    2 to listOf(Inline.Style.EMPHASIS),
    3 to listOf(Inline.Style.STRONG),
    5 to listOf(Inline.Style.EMPHASIS, Inline.Style.STRONG)
)

private val tagStyles = mapOf("u" to Inline.Style.UNDERLINE, "s" to Inline.Style.STRIKETHROUGH)

/* Seules les adresses NoelShack récentes deviennent des miniatures sur JVC. Les fragments
   « #sticker » et « #large » y changent la taille de l'image, ce que l'appli ne fait pas encore :
   elle en affiche la miniature habituelle. Tout autre fragment laisse un lien. */
private fun noelshackImageOf(url: String): Inline.NoelshackImage? {
    val urlWithoutFragment = url.substringBefore('#')

    if (url.substring(urlWithoutFragment.length).lowercase() !in listOf("", "#", "#sticker", "#large")) {
        return null
    }

    val (year, month, day, fileName) = (noelshackImagePattern.matchEntire(urlWithoutFragment) ?: noelshackPagePattern.matchEntire(urlWithoutFragment))
        ?.destructured ?: return null
    val dayFolder = if (day.isEmpty()) "" else "$day/"

    return Inline.NoelshackImage("https://image.noelshack.com/fichiers/$year/$month/$dayFolder$fileName")
}
