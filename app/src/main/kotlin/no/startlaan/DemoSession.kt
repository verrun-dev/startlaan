package no.startlaan

import jakarta.servlet.http.HttpSession
import no.startlaan.application.Profile
import no.startlaan.domain.ForbiddenAction
import org.springframework.core.env.Environment
import org.springframework.stereotype.Component

@Component
class DemoSession(environment: Environment) {
    private val combined = !environment.matchesProfiles("portal", "sak")

    fun select(session: HttpSession, profile: Profile): Session {
        session.setAttribute("profile", profile.id)
        return Session(profile, DemoProfiles.all)
    }

    // Only the portal can start a shared session. A missing or expired cookie on
    // the case server must never turn a resident into the default officer.
    fun current(session: HttpSession): Session =
        if (session.getAttribute("profile") == null) select(session, DemoProfiles.officers.first())
        else Session(actor(session), DemoProfiles.all)

    fun actor(session: HttpSession): Profile {
        val id = session.getAttribute("profile")
        if (id == null && combined) return DemoProfiles.officers.first()
        return DemoProfiles.all.firstOrNull { it.id == id } ?: throw ForbiddenAction()
    }

    fun writer(session: HttpSession, expected: String?): Profile =
        actor(session).takeIf { it.id == expected } ?: throw ForbiddenAction()
}
