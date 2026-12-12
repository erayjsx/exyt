package app.exitplan.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Test

class DomainTest {
    @Test fun migrateProductionWithoutRewritingOtherHosts() {
        val api = "https://exyt.erayjs.com/api"
        assertEquals(api, migrateBackend("https://exyt-api.erayjs.workers.dev"))
        assertEquals(api, migrateBackend(EXYT_IDENTITY_URI))
        assertEquals(api, migrateBackend(api))
        val custom = "https://exyt.erayjs.com.example.org"
        assertEquals(custom, migrateBackend(custom))
    }
}
