package no.startlaan

import no.startlaan.application.Profile
import no.startlaan.application.Role

// Synthetic identities for the local simulator. Day 32 never identifies a real person.
object DemoProfiles {
    val officers = listOf(
        Profile("officer-trondheim", "Kari Lie", "Trondheim", Role.OFFICER),
        Profile("officer-bergen", "Henrik Lunde", "Bergen", Role.OFFICER)
    )
    val residents = listOf(
        "Nora Berg", "Jonas Holm", "Sara Nilsen", "Marius Dahl", "Amina Ali", "Thea Strand",
        "Erik Moen", "Ingrid Lund", "Oliver Vik", "Vilde Hansen", "Ida Solberg", "Ivar Bakke"
    ).mapIndexed { index, name ->
        Profile("applicant-${index + 1}", name, if (index < 10) "Trondheim" else "Bergen", Role.APPLICANT)
    }
    val all = officers + residents

    fun identifier(id: String): String? = residents.indexOfFirst { it.id == id }
        .takeIf { it >= 0 }?.let { "320190" + (it + 1).toString().padStart(5, '0') }
}
