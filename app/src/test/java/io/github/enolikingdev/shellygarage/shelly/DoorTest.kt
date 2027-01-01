package io.github.enolikingdev.shellygarage.shelly

import org.junit.Assert.assertEquals
import org.junit.Test

class DoorTest {
    private fun check(expected: Door, reply: String) = assertEquals(expected, Door.fromStatus(reply))

    private fun gen3(online: String, output: String) =
        """{"isok":true,"data":{"online":$online,"device_status":{"switch:0":{"output":$output}}}}"""

    @Test fun lightOnMeansOpen() = check(Door.OPEN, gen3("true", "true"))
    @Test fun lightOffMeansClosed() = check(Door.CLOSED, gen3("true", "false"))
    @Test fun offlineIsUnknown() = check(Door.UNKNOWN, gen3("false", "false"))
    @Test fun missingOutputIsUnknown() = check(Door.UNKNOWN, gen3("true", "null"))
    @Test fun gen1Works() = check(
        Door.CLOSED,
        """{"isok":true,"data":{"online":true,"device_status":{"relays":[{"ison":false}]}}}""",
    )
    @Test fun errorIsUnknown() = check(Door.UNKNOWN, """{"isok":false,"errors":{"x":"y"}}""")
    @Test fun garbageIsUnknown() = check(Door.UNKNOWN, "<html>")
}
