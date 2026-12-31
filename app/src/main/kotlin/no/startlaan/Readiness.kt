package no.startlaan

import org.springframework.boot.availability.ApplicationAvailability
import org.springframework.boot.availability.ReadinessState
import org.springframework.context.annotation.Profile
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@Profile("portal", "sak")
class Readiness(private val availability: ApplicationAvailability) {
    @GetMapping("/api/ready")
    fun ready(): ResponseEntity<Void> =
        if (availability.readinessState == ReadinessState.ACCEPTING_TRAFFIC) ResponseEntity.ok().build()
        else ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build()
}
