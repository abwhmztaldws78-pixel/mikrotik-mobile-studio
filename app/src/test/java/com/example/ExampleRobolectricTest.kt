package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.repository.AppRepository
import com.example.security.SecretCipher
import com.example.simulation.VirtualRouterEngine
import com.example.simulation.VirtualRouterSerializer
import com.example.voucher.PasswordPattern
import com.example.voucher.VoucherExporter
import com.example.voucher.VoucherGenerationRequest
import com.example.voucher.VoucherGenerator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private class FakeCipher : SecretCipher {
        override fun encrypt(plainText: String): String = "enc:$plainText"
        override fun decrypt(cipherText: String): String = cipherText.removePrefix("enc:")
    }

    @Test
    fun `app name matches MikroTik Studio`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("MikroTik Studio", context.getString(R.string.app_name))
    }

    @Test
    fun `snapshot json roundtrip preserves identity and hotspot users`() {
        val engine = VirtualRouterEngine()
        engine.setIdentity("Lab-GW-99")
        engine.addHotspotUser("roundtrip_u", "pw1", "1D-10M")
        val json = VirtualRouterSerializer.toJson(engine.state.value)

        val fresh = VirtualRouterEngine()
        fresh.restoreSnapshotJson(json)
        assertEquals("Lab-GW-99", fresh.state.value.deviceInfo.identity)
        assertTrue(fresh.state.value.hotspotUsers.any { it.name == "roundtrip_u" })
    }

    @Test
    fun `room repository encrypts router passwords persists vouchers and exports csv and xls`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = AppRepository(db, FakeCipher())

        repo.saveRouter(
            name = "HQ-RB5009",
            host = "192.168.88.1",
            port = 443,
            protocol = "REST_HTTPS",
            username = "admin",
            plainPassword = "TopSecretPassword!",
            verifyTls = true,
            readOnlyMode = false
        )
        val routers = repo.savedRouters.first()
        assertEquals(1, routers.size)
        assertNotEquals("TopSecretPassword!", routers[0].encryptedPassword)
        assertEquals("TopSecretPassword!", repo.getDecryptedPassword(routers[0]))

        val req = VoucherGenerationRequest(
            batchName = "RoboBatch",
            count = 12,
            prefix = "RB",
            passwordPattern = PasswordPattern.NUMERIC,
            passwordLength = 6,
            sameUserAndPassword = false,
            profileName = "1D-10M",
            durationLabel = "1d",
            validityLabel = "3d",
            rateLimit = "4M/10M",
            dataLimitBytes = 1024L * 1024L * 1024L,
            sharedUsers = 1,
            price = "10",
            targetMode = "VIRTUAL"
        )
        val generated = VoucherGenerator.generate(req, emptySet()).getOrThrow()
        val (_, inserted) = repo.insertVoucherBatchWithCards(generated.batch, generated.vouchers)
        assertEquals(12, inserted)
        assertEquals(12, repo.vouchers.first().size)

        val csv = VoucherExporter.exportCsv(context, "RoboBatch", repo.vouchers.first()).getOrThrow()
        assertTrue(csv.exists() && csv.length() > 100)
        val xls = VoucherExporter.exportExcelXml(context, "RoboBatch", repo.vouchers.first()).getOrThrow()
        assertTrue(xls.exists() && xls.length() > 200)

        db.close()
    }
}
