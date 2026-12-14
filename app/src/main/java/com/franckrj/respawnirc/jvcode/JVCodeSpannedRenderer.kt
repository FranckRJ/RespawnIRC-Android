package com.franckrj.respawnirc.jvcode

import android.graphics.Color
import android.graphics.Typeface
import android.text.Html
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.ClickableSpan
import android.text.style.ImageSpan
import android.text.style.LeadingMarginSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
import com.franckrj.respawnirc.utils.AccountManager
import com.franckrj.respawnirc.utils.JVCParser
import com.franckrj.respawnirc.utils.PrefsManager
import com.franckrj.respawnirc.utils.ThemeManager
import com.franckrj.respawnirc.utils.Undeprecator
import java.util.regex.Pattern

class JVCodeSpannedRenderer(
    private val imageGetter: Html.ImageGetter,
    private val listIndent: Int,
    private val spanFactory: JVCodeSpanFactory
) {
    /* Les spoils sont numérotés dans l'ordre, ceux de la signature après ceux du message, pour
       retenir lesquels l'utilisateur a ouverts. */
    fun renderMessage(message: JVCParser.MessageInfos, settings: JVCParser.Settings): Spanned {
        val writer = SpannedWriter(
            settings, imageGetter, listIndent, spanFactory, message, -1, message.showOverlyQuote, message.showUglyImages
        )

        writer.appendBlocks(message.messageBlocks, 0)
        writer.colorPseudos()
        message.lastIdOfSpoilInMessage = writer.lastSpoilId

        if (settings.showEditDate && message.lastTimeEdit.isNotEmpty()) {
            writer.appendEditDate(message.lastTimeEdit.trim())
        }

        return writer.text
    }

    fun renderSignature(message: JVCParser.MessageInfos, settings: JVCParser.Settings): Spanned {
        val writer = SpannedWriter(
            settings, imageGetter, listIndent, spanFactory, message, message.lastIdOfSpoilInMessage, true, true
        )

        writer.appendBlocks(message.signatureBlocks, 0)
        writer.colorPseudos()
        writer.setSpans(0, RelativeSizeSpan(SMALL_TEXT_SIZE))

        return writer.text
    }
}

/** Les spans qui dépendent de l'écran : les couleurs des citations, les clics sur les liens et les spoils. */
interface JVCodeSpanFactory {
    fun createQuoteSpan(): Any

    fun createLinkSpan(url: String): Any

    fun createSpoilerButtonSpan(message: JVCParser.MessageInfos, spoilerId: Int, isShown: Boolean): Any
}

// La taille de « <small> » dans Html.fromHtml.
private const val SMALL_TEXT_SIZE = 0.8f
private const val MAX_SHORTENED_LINK_LENGTH = 50
private const val NOELSHACK_FILES = "https://image.noelshack.com/fichiers/"
private val ALMOST_DIM_GRAY = Color.rgb(102, 102, 102)

private class SpannedWriter(
    private val settings: JVCParser.Settings,
    private val imageGetter: Html.ImageGetter,
    private val listIndent: Int,
    private val spanFactory: JVCodeSpanFactory,
    private val message: JVCParser.MessageInfos,
    var lastSpoilId: Int,
    private val showOverlyQuotes: Boolean,
    private val showUglyImages: Boolean
) {
    val text = SpannableStringBuilder()
    private val isDarkTheme = ThemeManager.currentThemeUseDarkColors()

    fun appendBlocks(blocks: List<Block>, quoteDepth: Int) {
        for ((index, block) in blocks.withIndex()) {
            if (index > 0) {
                text.append("\n\n")
            }

            when (block) {
                is Block.Paragraph -> appendInlines(block.inlines)
                is Block.Quote -> appendQuote(block, quoteDepth + 1)
                is Block.Spoiler -> appendBlockSpoiler(block, quoteDepth)
                is Block.ItemList -> appendList(block, 0)
            }
        }
    }

    private fun appendQuote(quote: Block.Quote, depth: Int) {
        val start = text.length

        if (!showOverlyQuotes && depth > settings.maxNumberOfOverlyQuotes) {
            text.append("[...]")
        } else {
            appendBlocks(quote.blocks, depth)
        }

        setSpans(start, spanFactory.createQuoteSpan())
    }

    /* Une puce vide qui ne sert qu'à porter une sous-liste (« ** » sans « * » avant) n'est pas affichée. */
    private fun appendList(list: Block.ItemList, depth: Int) {
        for ((index, item) in list.items.withIndex()) {
            if (item.inlines.isNotEmpty() || item.subLists.isEmpty()) {
                startLine()
                val start = text.length

                text.append(if (list.isOrdered) "${index + 1}. " else "• ")
                appendInlines(item.inlines)

                if (depth > 0) {
                    setSpans(start, LeadingMarginSpan.Standard(depth * listIndent))
                }
            }

            item.subLists.forEach { appendList(it, depth + 1) }
        }
    }

    private fun startLine() {
        if (text.isNotEmpty() && text.last() != '\n') {
            text.append('\n')
        }
    }

    private fun appendBlockSpoiler(spoiler: Block.Spoiler, quoteDepth: Int) {
        if (appendSpoilerButton()) {
            val start = text.length

            text.append('\n')
            appendBlocks(spoiler.blocks, quoteDepth)
            setSpoilerContentSpans(start)
        }
    }

    private fun appendInlineSpoiler(spoiler: Inline.Spoiler) {
        if (appendSpoilerButton()) {
            val start = text.length

            text.append(' ')
            appendInlines(spoiler.inlines)
            setSpoilerContentSpans(start)
        }

        // JVC met une espace après chaque spoil dans le texte.
        text.append(' ')
    }

    /* Retourne vrai si le spoil est ouvert. */
    private fun appendSpoilerButton(): Boolean {
        lastSpoilId += 1
        val isShown = message.listOfSpoilIdToShow.contains(-1) || message.listOfSpoilIdToShow.contains(lastSpoilId)
        val start = text.length

        text.append(" SPOIL ")
        setSpans(
            start,
            BackgroundColorSpan(if (isDarkTheme) Color.WHITE else Color.BLACK),
            ForegroundColorSpan(if (isDarkTheme) Color.BLACK else Color.WHITE),
            spanFactory.createSpoilerButtonSpan(message, lastSpoilId, isShown)
        )

        return isShown
    }

    private fun setSpoilerContentSpans(start: Int) {
        setSpans(
            start,
            BackgroundColorSpan(if (isDarkTheme) ALMOST_DIM_GRAY else Color.LTGRAY),
            ForegroundColorSpan(if (isDarkTheme) Color.WHITE else Color.BLACK)
        )
    }

    private fun appendInlines(inlines: List<Inline>) {
        for (inline in inlines) {
            when (inline) {
                is Inline.Text -> appendCollapsingSpaces(inline.text)
                Inline.LineBreak -> text.append('\n')
                is Inline.CharacterReference -> appendCollapsingSpaces(Undeprecator.htmlFromHtml(inline.source).toString())
                is Inline.Styled -> appendStyled(inline)
                is Inline.Link -> appendLink(inline.url)
                is Inline.NoelshackImage -> appendNoelshackImage(inline)
                is Inline.Sticker -> appendSticker(inline)
                is Inline.Smiley -> appendImage("smiley_" + inline.file)
                is Inline.Spoiler -> appendInlineSpoiler(inline)
                is Inline.Code -> appendCode(inline.text)
            }
        }
    }

    /* Comme sur une page web, des espaces qui se suivent n'en font qu'une, et une ligne ne
       commence pas par une espace. */
    private fun appendCollapsingSpaces(value: String) {
        val result = StringBuilder(value.length)
        var previous = text.lastOrNull() ?: '\n'

        for (char in value) {
            if (char == ' ' && (previous == ' ' || previous == '\n')) {
                continue
            }
            result.append(char)
            previous = char
        }

        text.append(result)
    }

    private fun appendStyled(styled: Inline.Styled) {
        val start = text.length

        appendInlines(styled.inlines)

        for (style in styled.styles) {
            setSpans(
                start,
                when (style) {
                    Inline.Style.EMPHASIS -> StyleSpan(Typeface.ITALIC)
                    Inline.Style.STRONG -> StyleSpan(Typeface.BOLD)
                    Inline.Style.UNDERLINE -> UnderlineSpan()
                    Inline.Style.STRIKETHROUGH -> StrikethroughSpan()
                }
            )
        }
    }

    private fun appendLink(url: String) {
        val start = text.length

        text.append(shortenedIfAsked(url))
        setSpans(start, spanFactory.createLinkSpan(url))
    }

    private fun shortenedIfAsked(url: String): String {
        if (!settings.shortenLongLink || url.length <= MAX_SHORTENED_LINK_LENGTH + 3) {
            return url
        }

        return url.take(MAX_SHORTENED_LINK_LENGTH / 2) + "[…]" + url.takeLast(MAX_SHORTENED_LINK_LENGTH / 2)
    }

    private fun appendNoelshackImage(image: Inline.NoelshackImage) {
        if (settings.hideUglyImages && !showUglyImages && isUgly(image)) {
            return
        }

        if (!settings.showNoelshackImages) {
            appendLink(image.fullSizeUrl)
            return
        }

        val start = text.length
        appendImage(miniatureOf(image.fullSizeUrl))
        setSpans(start, spanFactory.createLinkSpan(image.fullSizeUrl))
    }

    /* Miniatures NoelShack, toutes en PNG : celles de « minis » sont opaques, celles de
       « fichiers-xs » gardent la transparence. Comme avant, ces dernières ne servent qu'aux
       images PNG, quand l'option de transparence est activée. */
    private fun miniatureOf(fullSizeUrl: String): String {
        val path = fullSizeUrl.removePrefix(NOELSHACK_FILES)

        if (settings.enableAlphaInNoelshackMini && path.endsWith(".png")) {
            return "https://image.noelshack.com/fichiers-xs/$path"
        }

        return "https://image.noelshack.com/minis/" + path.substringBeforeLast('.') + ".png"
    }

    private fun appendSticker(sticker: Inline.Sticker) {
        val stickerId = JVCodeStickers.getStickerIdWithoutLanguage(sticker.code)
        val smileyFile = if (settings.transformStickerToSmiley) JVCodeStickers.getSmileyFileForSticker(stickerId) else null

        appendImage(if (smileyFile != null) "smiley_$smileyFile" else "sticker_" + stickerId.replace('-', '_') + ".png")
    }

    /* Images : la source est celle que comprend CustomImageGetter, un nom de drawable ou une adresse. */
    private fun appendImage(source: String) {
        val drawable = imageGetter.getDrawable(source) ?: return
        val start = text.length

        text.append('￼')
        setSpans(start, ImageSpan(drawable, source))
    }

    /* Les espaces du code sont gardées telles quelles. */
    private fun appendCode(code: String) {
        if (text.isNotEmpty() && text.last() != ' ' && text.last() != '\n') {
            text.append(' ')
        }

        val start = text.length
        text.append(code.trim('\n'))
        setSpans(start, TypefaceSpan("monospace"))
        text.append(' ')
    }

    fun appendEditDate(editDate: String) {
        if (text.isNotEmpty()) {
            text.append("\n\n")
        }

        val start = text.length
        text.append(editDate)
        setSpans(start, RelativeSizeSpan(SMALL_TEXT_SIZE), StyleSpan(Typeface.ITALIC))
    }

    /* Le pseudo de l'utilisateur (ou de ses comptes) est mis en couleur, sauf dans un lien. */
    fun colorPseudos() {
        val pattern = pseudoPattern() ?: return
        val color = try {
            Color.parseColor(settings.colorPseudoUser)
        } catch (e: Exception) {
            return
        }
        val matcher = pattern.matcher(text)

        while (matcher.find()) {
            if (text.getSpans(matcher.start(), matcher.end(), ClickableSpan::class.java).isEmpty()) {
                text.setSpan(ForegroundColorSpan(color), matcher.start(), matcher.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }

    private fun pseudoPattern(): Pattern? {
        val pseudos = when (settings.typeOfPseudoToColorInMessage.type) {
            PrefsManager.PseudoColorType.CURRENT_ONLY -> settings.pseudoOfUser.replace("[", "\\[").replace("]", "\\]")
            PrefsManager.PseudoColorType.ALL_ACCOUNTS -> AccountManager.getAllAccountsPseudoRegex()
            else -> ""
        }

        return if (pseudos.isEmpty()) null else Pattern.compile("(?i)(?<!\\w)$pseudos(?!\\w)")
    }

    /* Pose les spans sur ce qui a été écrit depuis start. Si rien ne l'a été, elle n'en pose
       pas : SpannableStringBuilder ignorerait un span vide, avec une erreur dans les logs. */
    fun setSpans(start: Int, vararg spans: Any) {
        if (start == text.length) {
            return
        }

        for (span in spans) {
            text.setSpan(span, start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
}
