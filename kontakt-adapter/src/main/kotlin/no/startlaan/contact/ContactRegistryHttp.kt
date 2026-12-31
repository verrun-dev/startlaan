package no.startlaan.contact

import com.fasterxml.jackson.databind.ObjectMapper
import io.github.httpkt.dsl.HttpKt
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.net.URI
import java.net.http.HttpClient
import java.time.Duration

@Configuration(proxyBeanMethods = false)
class ContactRegistryHttp {
    // Spring closes the shared transport. A lookup must never follow a redirect or use a system proxy.
    @Bean
    fun registryTransport(): HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofMillis(500))
        .followRedirects(HttpClient.Redirect.NEVER)
        .proxy(HttpClient.Builder.NO_PROXY)
        .build()

    @Bean
    fun registryHttp(
        @Value("\${kontaktregister.url:http://127.0.0.1:8091}") baseUrl: String,
        @Qualifier("registryTransport") transport: HttpClient,
        mapper: ObjectMapper
    ): HttpKt {
        val uri = URI.create(baseUrl)
        val local = uri.host in setOf("127.0.0.1", "localhost", "[::1]")
        val compose = uri.host == "kontaktregister" && uri.port == 8091
        require(uri.scheme == "http" && (local || compose) && uri.userInfo == null &&
            uri.path in setOf("", "/") && uri.query == null && uri.fragment == null) {
            "The contact registry must be the local demo simulator"
        }
        return HttpKt(
            baseUrl = baseUrl,
            httpClient = transport,
            objectMapper = mapper,
            requestTimeout = Duration.ofSeconds(1)
        )
    }
}
