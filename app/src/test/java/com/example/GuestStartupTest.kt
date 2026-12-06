package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.InstallationGuestSession
import com.example.domain.RosterPeriodCalculator
import com.example.model.RosterCycleType
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 25])
class GuestStartupTest {
    @Test
    fun installationOwnerSurvivesSessionRecreation() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val installation = context.noBackupFilesDir
        val first = async { InstallationGuestSession(installation).ownerId() }
        val second = async { InstallationGuestSession(installation).ownerId() }
        val ownerId = first.await()
        assertEquals(4, UUID.fromString(ownerId).version())
        assertEquals(ownerId, second.await())
        assertEquals(ownerId, InstallationGuestSession(installation).ownerId())
        assertEquals(ownerId, installation.resolve("guest-owner-id").readText())

        val otherInstallation = context.cacheDir.resolve("fresh-installation")
        assertNotEquals(ownerId, InstallationGuestSession(otherInstallation).ownerId())
    }

    @Test
    fun rosterPeriodHandlesLeapMonth() {
        val period = RosterPeriodCalculator.computePeriodForAnchor(
            LocalDate.of(2024, 2, 15), RosterCycleType.CALENDAR_MONTH, fixedStartDay = 1
        )
        assertEquals("2024-02-01", period.startDate)
        assertEquals("2024-02-29", period.endDate)
    }
}
