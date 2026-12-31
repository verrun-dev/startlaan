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
        Profile("applicant-${index + 1}", name, if (index < 10) "Trondheim" else "Bergen", Role.APPLICANT,
            "320190" + (index + 1).toString().padStart(5, '0'))
    }
    val all = officers + residents

    fun identifier(id: String) = residents.find { it.id == id }?.fodselsnummer
}
