package no.startlaan

import no.startlaan.domain.ForbiddenAction
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.mock.env.MockEnvironment
import org.springframework.mock.web.MockHttpSession

class DemoSessionTest {
    @Test
    fun onlyTheCombinedAppCanAssumeTheDefaultOfficerOnACaseRequest() {
        val session = MockHttpSession()
        val officer = DemoProfiles.officers.first()
        assertEquals(officer, DemoSession(MockEnvironment()).actor(session))
        val cases = DemoSession(MockEnvironment().apply { setActiveProfiles("sak") })
        assertThrows(ForbiddenAction::class.java) { cases.writer(session, officer.id) }
        session.setAttribute("profile", "unknown")
        assertThrows(ForbiddenAction::class.java) { cases.actor(session) }
    }

    @Test
    fun onlyTheProfileIdIsStoredAndAStaleHeaderCannotChangeIt() {
        val session = MockHttpSession()
        val portal = DemoSession(MockEnvironment().apply { setActiveProfiles("portal") })
        val cases = DemoSession(MockEnvironment().apply { setActiveProfiles("sak") })
        val officer = portal.current(session).active
        assertEquals(officer, cases.actor(session))
        val applicant = DemoProfiles.residents.first()
        portal.select(session, applicant)
        assertEquals(listOf("profile"), session.attributeNames.toList())
        assertEquals(applicant.id, session.getAttribute("profile"))
        assertThrows(ForbiddenAction::class.java) { cases.writer(session, officer.id) }
        assertEquals(applicant, cases.actor(session))
    }
}
