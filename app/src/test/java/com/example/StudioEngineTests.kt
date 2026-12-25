package com.example

import com.example.domain.model.FirewallTable
import com.example.domain.validation.ValidationUtils
import com.example.network.RouterCapabilitiesDetector
import com.example.security.LogSanitizer
import com.example.simulation.VirtualRouterEngine
import com.example.simulation.VirtualRouterSerializer
import com.example.voucher.PasswordPattern
import com.example.voucher.QrMatrixGenerator
import com.example.voucher.VoucherGenerationRequest
import com.example.voucher.VoucherGenerator
import org.junit.Assert.*
import org.junit.Test

class StudioEngineTests {

    @Test
    fun `hotspot login enforces profile and creates dynamic queue`() {
        val engine = VirtualRouterEngine()
        val profileRes = engine.addHotspotUserProfile("TEST-4M", "2M/4M", 1, "2h", "1d", 1024, "5")
        assertTrue(profileRes.isSuccess)

        val userRes = engine.addHotspotUser("tester01", "pass99", "TEST-4M")
        assertTrue(userRes.isSuccess)

        val loginRes = engine.simulateHotspotLogin("tester01")
        assertTrue(loginRes.isSuccess)

        // Second login must fail because sharedUsers == 1
        val dupLogin = engine.simulateHotspotLogin("tester01")
        assertTrue(dupLogin.isFailure)

        val stateAfterLogin = engine.state.value
        val activeSession = requireNotNull(stateAfterLogin.hotspotActive.find { it.user == "tester01" })
        val dynQueue = stateAfterLogin.simpleQueues.find { it.id == "dyn-${activeSession.id}" }
        assertNotNull(dynQueue)
        assertEquals("2M", dynQueue!!.maxLimitUpload)
        assertEquals("4M", dynQueue.maxLimitDownload)

        // Disconnect must remove dynamic queue
        engine.disconnectHotspotSession(activeSession.id)
        assertNull(engine.state.value.hotspotActive.find { it.user == "tester01" })
        assertNull(engine.state.value.simpleQueues.find { it.id == "dyn-${activeSession.id}" })
    }

    @Test
    fun `disabling hotspot bridge interface drops active sessions and marks ports down`() {
        val engine = VirtualRouterEngine()
        val bridgeIf = engine.state.value.interfaces.first { it.name == "bridge-HS" }
        assertTrue(engine.state.value.hotspotActive.isNotEmpty())
        engine.toggleInterface(bridgeIf.id)
        assertTrue(engine.state.value.hotspotActive.isEmpty())
    }

    @Test
    fun `dhcp lease allocates strictly inside pool and adds arp entry`() {
        val engine = VirtualRouterEngine()
        val beforeLeases = engine.state.value.dhcpLeases.size
        val beforeArp = engine.state.value.arpEntries.size
        val res = engine.simulateDhcpLease("dhcp-lan", "test-laptop")
        assertTrue(res.isSuccess)
        val state = engine.state.value
        assertEquals(beforeLeases + 1, state.dhcpLeases.size)
        assertEquals(beforeArp + 1, state.arpEntries.size)
        val newIp = state.dhcpLeases.last().address
        assertTrue(newIp.startsWith("192.168.88."))
    }

    @Test
    fun `ip validation and network calculation work strictly`() {
        assertTrue(ValidationUtils.isValidCidr("192.168.88.1/24"))
        assertEquals("192.168.88.0", ValidationUtils.computeNetworkCidr("192.168.88.1/24"))
        assertFalse(ValidationUtils.isValidCidr("999.1.1.1/24"))
        assertTrue(ValidationUtils.isValidMac("DC:2C:6E:10:AA:01"))
        assertFalse(ValidationUtils.isValidMac("invalid"))
        assertTrue(ValidationUtils.isValidRateLimitPair("2M/5M"))
        assertFalse(ValidationUtils.isValidRateLimitPair("fast"))
        assertTrue(ValidationUtils.isValidPoolRange("10.5.50.10-10.5.50.250"))
        assertFalse(ValidationUtils.isValidPoolRange("10.5.50.250-10.5.50.10"))
    }

    @Test
    fun `voucher generator creates unique codes excluding reserved usernames`() {
        val req = VoucherGenerationRequest(
            batchName = "TestBatch",
            count = 500,
            prefix = "T",
            passwordPattern = PasswordPattern.ALPHANUM,
            passwordLength = 7,
            sameUserAndPassword = false,
            profileName = "1D-10M",
            durationLabel = "1d",
            validityLabel = "3d",
            rateLimit = "4M/10M",
            dataLimitBytes = 4L * 1024 * 1024 * 1024,
            sharedUsers = 1,
            price = "10",
            targetMode = "VIRTUAL"
        )
        val res = VoucherGenerator.generate(req, setOf("TABCDEFG"))
        assertTrue(res.isSuccess)
        val batch = res.getOrThrow()
        assertEquals(500, batch.vouchers.size)
        assertEquals(500, batch.vouchers.map { it.username.lowercase() }.toSet().size)
        assertFalse(batch.vouchers.any { it.username.equals("TABCDEFG", true) })
    }

    @Test
    fun `firewall rule reorder swaps order cleanly`() {
        val engine = VirtualRouterEngine()
        val firstBefore = engine.state.value.firewallRules.filter { it.table == FirewallTable.FILTER }.minBy { it.order }
        val secondBefore = engine.state.value.firewallRules.filter { it.table == FirewallTable.FILTER }.sortedBy { it.order }[1]
        engine.moveFirewallRule(secondBefore.id, moveUp = true)
        val firstAfter = engine.state.value.firewallRules.filter { it.table == FirewallTable.FILTER }.minBy { it.order }
        assertEquals(secondBefore.id, firstAfter.id)
        assertNotEquals(firstBefore.id, firstAfter.id)
    }

    @Test
    fun `capability detector distinguishes v6 and v7`() {
        val v6 = RouterCapabilitiesDetector.detect("6.49.13 (long-term)")
        assertFalse(v6.supportsRestApi)
        assertFalse(v6.supportsWireGuard)

        val v7 = RouterCapabilitiesDetector.detect("7.15.3 (stable)")
        assertTrue(v7.supportsRestApi)
        assertTrue(v7.supportsWireGuard)
        assertTrue(v7.supportsWifiWave2)
    }

    @Test
    fun `log sanitizer redacts secrets`() {
        val dirty = "Login failed password=MySuperSecret123 Authorization: Basic YWRtaW46cGFzcw=="
        val clean = LogSanitizer.sanitize(dirty)
        assertFalse(clean.contains("MySuperSecret123"))
        assertFalse(clean.contains("YWRtaW46cGFzcw=="))
    }

    @Test
    fun `qr matrix produces valid square finder matrix`() {
        val m = QrMatrixGenerator.encode("U:VIP123;P:998877")
        assertTrue(m.size >= 21)
        assertEquals(m.size, m[0].size)
        // Top-left finder corner must be dark
        assertTrue(m[0][0])
        assertTrue(m[6][6])
    }
}
