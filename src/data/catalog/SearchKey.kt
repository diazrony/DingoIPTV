package com.dingoiptv.tv.data.catalog

import java.text.Normalizer
import java.util.Locale

private val MARKS = Regex("\\p{M}+")
private val SPACES = Regex("\\s+")

/** Minúsculas, sin acentos y con espacios simples: "Película  ÁCCIÓN" → "pelicula accion". */
fun searchKey(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(MARKS, "").lowercase(Locale.ROOT).replace(SPACES, " ").trim()

/** Lo que se busca, listo para la consulta: igual que [searchKey] y sin los comodines de SQL. */
fun searchTerm(text: String): String = searchKey(text.replace('%', ' ').replace('_', ' '))
