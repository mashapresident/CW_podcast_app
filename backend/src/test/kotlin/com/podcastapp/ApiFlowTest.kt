package com.podcastapp

import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import com.podcastapp.db.Episodes
import com.podcastapp.db.Podcasts
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.insertAndGetId
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.Instant
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.testcontainers.containers.PostgreSQLContainer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import java.util.UUID

/** Інтеграційні тести: потрібен запущений Docker (Testcontainers підніме PostgreSQL). */
class ApiFlowTest {
    companion object {
        private val pg = PostgreSQLContainer("postgres:16-alpine").apply { start() }
    }

    private fun ApplicationTestBuilder.setup() {
        environment {
            config = MapApplicationConfig(
                "app.db.url" to pg.jdbcUrl,
                "app.db.user" to pg.username,
                "app.db.password" to pg.password,
                "app.jwt.secret" to "test-secret-test-secret-test-secret",
                "app.jwt.issuer" to "test",
                "app.jwt.accessTtlMinutes" to "15",
                "app.jwt.refreshTtlDays" to "30",
                "app.rss.enabled" to "false",
                "app.rss.refreshIntervalMinutes" to "60",
            )
        }
        application { module() }
    }

    private suspend fun ApplicationTestBuilder.register(email: String) = client.post("/api/v1/auth/register") {
        header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
        setBody("""{"email":"$email","password":"Passw0rd!","displayName":"Test"}""")
    }

    @Test fun registerThenDuplicateIsConflict() = testApplication {
        setup()
        assertEquals(HttpStatusCode.Created, register("a@example.com").status)
        val dup = register("a@example.com")
        assertEquals(HttpStatusCode.Conflict, dup.status)
        assertTrue(dup.bodyAsText().contains("EMAIL_TAKEN"))
    }

    @Test fun wrongPasswordIsUnauthorized() = testApplication {
        setup()
        register("b@example.com")
        val r = client.post("/api/v1/auth/login") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("""{"email":"b@example.com","password":"wrong-password"}""")
        }
        assertEquals(HttpStatusCode.Unauthorized, r.status)
    }

    @Test fun privateRouteNeedsTokenAndWorksWithOne() = testApplication {
        setup()
        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/me/subscriptions").status)

        val body = register("c@example.com").bodyAsText()
        val token = Json.parseToJsonElement(body).jsonObject["accessToken"]!!.jsonPrimitive.content
        val ok = client.get("/api/v1/me/subscriptions") { header(HttpHeaders.Authorization, "Bearer $token") }
        assertEquals(HttpStatusCode.OK, ok.status)
    }

    @Test fun progressRouteRejectsUnknownEpisode() = testApplication {
        setup()
        val body = register("progress@example.com").bodyAsText()
        val token = Json.parseToJsonElement(body).jsonObject["accessToken"]!!.jsonPrimitive.content
        val r = client.get("/api/v1/episodes/${UUID.randomUUID()}/progress") {
            header(HttpHeaders.Authorization, "Bearer $token")
        }
        assertEquals(HttpStatusCode.NotFound, r.status)
    }

    @Test fun publicCatalogReturnsPagedCategories() = testApplication {
        setup()
        val r = client.get("/api/v1/podcasts?query=nothing&page=1&size=10")
        assertEquals(HttpStatusCode.OK, r.status)
        assertTrue(r.bodyAsText().contains("\"total\":0"))
        assertEquals(HttpStatusCode.OK, client.get("/api/v1/categories").status)
        assertEquals(HttpStatusCode.OK, client.get("/health").status)
    }

    private suspend fun ApplicationTestBuilder.tokenFor(email: String): String {
        val body = register(email).bodyAsText()
        return Json.parseToJsonElement(body).jsonObject["accessToken"]!!.jsonPrimitive.content
    }

    @Test fun progressIsSavedAndReadBack() = testApplication {
        setup()
        val token = tokenFor("roundtrip@example.com")
        // перший запит запускає застосунок і підключає базу даних
        client.get("/health")
        val episodeId = transaction {
            val podcastId = Podcasts.insertAndGetId {
                it[Podcasts.title] = "Test podcast"
                it[Podcasts.author] = "Author"
                it[Podcasts.feedUrl] = "https://example.com/${UUID.randomUUID()}.xml"
            }
            Episodes.insertAndGetId {
                it[Episodes.podcastId] = podcastId
                it[Episodes.title] = "Episode"
                it[Episodes.audioUrl] = "https://example.com/e.mp3"
                it[Episodes.publishedAt] = Instant.now()
                it[Episodes.guid] = "guid-1"
            }.value
        }

        val before = client.get("/api/v1/episodes/$episodeId/progress") {
            header(HttpHeaders.Authorization, "Bearer $token")
        }
        assertEquals(HttpStatusCode.OK, before.status)
        assertTrue(before.bodyAsText().contains("\"positionSec\":0"))

        val saved = client.put("/api/v1/episodes/$episodeId/progress") {
            header(HttpHeaders.Authorization, "Bearer $token")
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("""{"positionSec":123,"completed":true}""")
        }
        assertEquals(HttpStatusCode.NoContent, saved.status)

        val after = client.get("/api/v1/episodes/$episodeId/progress") {
            header(HttpHeaders.Authorization, "Bearer $token")
        }.bodyAsText()
        assertTrue(after.contains("\"positionSec\":123"))
        assertTrue(after.contains("\"completed\":true"))
    }

    @Test fun importRejectsLoopbackAndNonHttpUrls() = testApplication {
        setup()
        val token = tokenFor("import@example.com")
        for (url in listOf("http://127.0.0.1/feed.xml", "file:///etc/passwd")) {
            val r = client.post("/api/v1/podcasts/import") {
                header(HttpHeaders.Authorization, "Bearer $token")
                header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                setBody("""{"feedUrl":"$url"}""")
            }
            assertEquals(HttpStatusCode.UnprocessableEntity, r.status)
        }
    }
}
