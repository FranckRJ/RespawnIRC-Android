package com.franckrj.respawnirc.jvcode

object JVCodeStickers {
    // Certains stickers existent en plusieurs langues, l'appli n'a l'image que d'une seule.
    private val stickerIdsWithoutLanguage = mapOf(
        "1jc3" to "1jc3-fr", "1lej" to "1lej-en", "1leq" to "1leq-en", "1n1q-fr" to "1n1q", "1n1t-fr" to "1n1t", "1n1r-fr" to "1n1r",
        "1n1o-fr" to "1n1o", "1n1n-fr" to "1n1n", "1n1m-fr" to "1n1m", "1n1p-fr" to "1n1p", "zuc-fr" to "zuc"
    )

    private val smileyFilesForStickers = mapOf(
        "1jnh" to "45.gif", "1kki" to "1.gif", "1jng" to "15.gif", "1jni" to "56.gif", "1jnj" to "61.gif", "1kku" to "hapoelparty.gif",
        "1klb" to "54.gif", "1kl8" to "54.gif", "1lgg" to "45.gif", "1jnf" to "45.gif", "1jne" to "57.gif", "1kkl" to "play.gif",
        "1kkh" to "60.gif", "1lmk" to "14.gif", "1jnd" to "67.gif", "1lmh" to "nyu.gif", "1kkn" to "36.gif", "1jnc" to "41.gif",
        "1kkr" to "11.gif", "1kkq" to "11.gif", "1lgd" to "70.gif", "1kkp" to "11.gif", "1ljp" to "36.gif", "1lmn" to "62.gif",
        "1kl6" to "66.gif", "zu2" to "41.gif", "1lml" to "27.gif", "1lge" to "36.gif", "1lm9" to "36.gif", "zuc-fr" to "36.gif",
        "1jc5" to "54.gif", "1kl4" to "52.gif", "1jc3-fr" to "42.gif", "1jch" to "41.gif", "1lmc" to "14.gif", "1lmb" to "39.gif",
        "1lma" to "70.gif", "1lgc" to "2.gif", "1mqx" to "62.gif", "zua" to "27.gif", "zu9" to "15.gif", "zu8" to "57.gif",
        "1lgf" to "70.gif", "1lgb" to "15.gif", "1lgh" to "pf.gif", "1lga" to "46.gif", "1nu6" to "56.gif", "1kgu" to "61.gif",
        "1kl3" to "68.gif", "1kl5" to "27.gif", "1kl2" to "46.gif", "1li4" to "26.gif", "1kh1" to "70.gif", "1kl1" to "2.gif",
        "1lt7" to "32.gif", "1lt8" to "30.gif", "1ltb" to "51.gif", "1ptd" to "36.gif", "1kkt" to "31.gif", "1kl0" to "19.gif",
        "1kl9" to "play.gif", "1kks" to "21.gif"
    )

    fun getStickerIdWithoutLanguage(stickerId: String): String = stickerIdsWithoutLanguage[stickerId] ?: stickerId

    fun getSmileyFileForSticker(stickerId: String): String? = smileyFilesForStickers[stickerId]
}
