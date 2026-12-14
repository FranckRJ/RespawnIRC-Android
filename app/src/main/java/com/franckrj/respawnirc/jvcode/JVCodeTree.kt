@file:JvmName("JVCodeTrees") // Au pluriel comme les classes utilitaires de Java (Collections, Arrays, Objects).

package com.franckrj.respawnirc.jvcode

sealed interface Block {
    class Paragraph(val inlines: List<Inline>) : Block

    class Quote(val blocks: List<Block>) : Block

    class Spoiler(val blocks: List<Block>) : Block

    /* Une puce peut porter des sous-listes : « ** » en ouvre une dans la puce précédente. */
    class ItemList(val isOrdered: Boolean, val items: List<ListItem>) : Block

    class ListItem(val inlines: List<Inline>, val subLists: List<ItemList>)
}

sealed interface Inline {
    class Text(val text: String) : Inline

    data object LineBreak : Inline

    /* Une référence tapée par l'auteur (« &mdash; »), à décoder à l'affichage. */
    class CharacterReference(val source: String) : Inline

    class Styled(val styles: List<Style>, val inlines: List<Inline>) : Inline

    class Link(val url: String) : Inline

    class NoelshackImage(val fullSizeUrl: String) : Inline

    class Sticker(val code: String) : Inline

    class Smiley(val file: String) : Inline

    class Spoiler(val inlines: List<Inline>) : Inline

    class Code(val text: String) : Inline

    enum class Style { EMPHASIS, STRONG, UNDERLINE, STRIKETHROUGH }
}

fun maxQuoteDepth(blocks: List<Block>): Int {
    return blocks.maxOfOrNull { if (it is Block.Quote) 1 + maxQuoteDepth(it.blocks) else 0 } ?: 0
}

fun containsSpoiler(blocks: List<Block>): Boolean {
    return allBlocks(blocks).any { it is Block.Spoiler } || allInlines(blocks).any { it is Inline.Spoiler }
}

fun containsUglyImage(blocks: List<Block>): Boolean {
    return allInlines(blocks).any { it is Inline.NoelshackImage && isUgly(it) }
}

private val uglyImageNamePattern = Regex("issou|risi|rizi|jesus|picsart|chancla|larry|sermion")

/* Les images que l'utilisateur peut choisir de masquer, reconnues à leur nom. */
internal fun isUgly(image: Inline.NoelshackImage): Boolean = uglyImageNamePattern.containsMatchIn(image.fullSizeUrl)

private fun allBlocks(blocks: List<Block>): Sequence<Block> {
    return blocks.asSequence().flatMap { block ->
        sequenceOf(block) + when (block) {
            is Block.Quote -> allBlocks(block.blocks)
            is Block.Spoiler -> allBlocks(block.blocks)
            else -> emptySequence()
        }
    }
}

private fun allInlines(blocks: List<Block>): Sequence<Inline> {
    return allBlocks(blocks).flatMap { block ->
        when (block) {
            is Block.Paragraph -> inlinesWithin(block.inlines)
            is Block.ItemList -> itemsWithin(block).flatMap { inlinesWithin(it.inlines) }
            else -> emptySequence()
        }
    }
}

private fun itemsWithin(list: Block.ItemList): Sequence<Block.ListItem> {
    return list.items.asSequence().flatMap { item -> sequenceOf(item) + item.subLists.asSequence().flatMap(::itemsWithin) }
}

private fun inlinesWithin(inlines: List<Inline>): Sequence<Inline> {
    return inlines.asSequence().flatMap { inline ->
        sequenceOf(inline) + when (inline) {
            is Inline.Styled -> inlinesWithin(inline.inlines)
            is Inline.Spoiler -> inlinesWithin(inline.inlines)
            else -> emptySequence()
        }
    }
}
