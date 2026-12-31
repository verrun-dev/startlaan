package no.startlaan.domain

data class Contact(val telefon: String, val epost: String)

fun interface ContactPort {
    fun lookup(fodselsnummer: String): Contact?
}
