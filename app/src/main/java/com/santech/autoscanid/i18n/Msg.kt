package com.santech.autoscanid.i18n

/** Pesan yang diterjemahkan saat ditampilkan (bukan saat dibuat), jadi ikut berubah bila bahasa diganti. */
class Msg(val key: String, vararg val args: Any?) {
    fun text(): String = text(I18n.lang)

    /** Argumen yang juga berupa [Msg] ikut diterjemahkan ke bahasa yang sama. */
    fun text(l: Lang): String =
        if (args.isEmpty()) I18n.tr(key, l)
        else I18n.trf(key, l, *args.map { if (it is Msg) it.text(l) else it }.toTypedArray())
    override fun toString(): String = text(Lang.ID)
}
