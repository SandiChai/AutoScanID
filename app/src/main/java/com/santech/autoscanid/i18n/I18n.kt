package com.santech.autoscanid.i18n

import java.util.Locale

/** Bahasa aplikasi. Bahasa Indonesia adalah bahasa sumber (kunci terjemahan). */
enum class Lang(val code: String, val nativeName: String, val englishName: String) {
    ID("id", "Bahasa Indonesia", "Indonesian"),
    EN("en", "English", "English"),
    JA("ja", "日本語", "Japanese");

    companion object {
        fun fromCode(code: String?): Lang? = entries.firstOrNull { it.code == code }
    }
}

/** Satu entri terjemahan: teks sumber Indonesia → Inggris & Jepang. */
data class T(val id: String, val en: String, val ja: String)

/**
 * Terjemahan gaya gettext: teks Indonesia di kode menjadi kunci.
 * - [tr] untuk teks tetap.
 * - [trf] untuk teks berparameter (%s, %d, %.1f) — format sama di semua bahasa.
 * Bila terjemahan tidak ada, teks Indonesia ditampilkan (tidak pernah kosong/crash).
 */
object I18n {
    @Volatile
    var lang: Lang = Lang.ID

    val table: List<T> by lazy { Translations.all() }

    private val en: Map<String, String> by lazy { table.associate { it.id to it.en } }
    private val ja: Map<String, String> by lazy { table.associate { it.id to it.ja } }

    fun has(id: String): Boolean = en.containsKey(id)

    fun tr(id: String, l: Lang = lang): String = when (l) {
        Lang.ID -> id
        Lang.EN -> en[id] ?: id
        Lang.JA -> ja[id] ?: id
    }

    fun trf(id: String, l: Lang, vararg args: Any?): String = try {
        String.format(Locale.US, tr(id, l), *args)
    } catch (e: java.util.IllegalFormatException) {
        try { String.format(Locale.US, id, *args) } catch (e2: java.util.IllegalFormatException) { id + " " + args.joinToString(" ") }
    }
}

fun tr(id: String): String = I18n.tr(id)

fun trf(id: String, vararg args: Any?): String = I18n.trf(id, I18n.lang, *args)
