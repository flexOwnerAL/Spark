package dev.omma.md3agent.llm

import dev.omma.md3agent.data.settings.NetworkSettings
import dev.omma.md3agent.data.settings.ProviderProfile
import dev.omma.md3agent.net.HttpClientProvider
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class ProviderUsageTest {
    private val server = MockWebServer()
    private lateinit var client: ProviderUsageClient

    @Before
    fun setUp() {
        server.start()
        client = ProviderUsageClient(HttpClientProvider(flowOf(NetworkSettings()), TestScope()))
    }

    @After
    fun tearDown() = server.close()

    private fun provider() = ProviderProfile(
        id = "p",
        name = "Test",
        baseUrl = server.url("/v1").toString(),
        apiKey = "key-1",
    )

    @Test
    fun `bynara style usage totals are parsed without inventing a balance`() = runTest {
        server.enqueue(
            MockResponse.Builder().body(
                """
                {"from":"2026-12-19T23:34:51Z","to":"2026-12-26T23:34:51Z","timezone":"UTC",
                 "group_by":"model",
                 "totals":{"requests":995,"input_tokens":468402,"output_tokens":397283,
                           "cache_read_tokens":9442310,"total_tokens":10307995,
                           "cost_idr":"0.000000000","est_cost_idr":"1084.436989298"},
                 "groups":[]}
                """.trimIndent(),
            ).build(),
        )

        val usage = client.fetch(provider())

        assertEquals(ProviderUsageStatus.OK, usage.status)
        assertEquals(995L, usage.requestsUsed)
        assertEquals(10_307_995L, usage.totalTokens)
        assertEquals(1084.436989298, usage.estimatedCostIdr!!, 0.000001)
        assertEquals(7, usage.usagePeriodDays)
        assertEquals(null, usage.balanceUsd)
        assertEquals("/v1/usage", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `usage and billing 404 means unsupported not an error`() = runTest {
        server.enqueue(MockResponse.Builder().code(404).body("""{"error":{"message":"Invalid URL"}}""").build())
        server.enqueue(MockResponse.Builder().code(404).body("""{"error":{"message":"Invalid URL"}}""").build())

        val usage = client.fetch(provider())

        assertEquals(ProviderUsageStatus.UNSUPPORTED, usage.status)
    }
}
