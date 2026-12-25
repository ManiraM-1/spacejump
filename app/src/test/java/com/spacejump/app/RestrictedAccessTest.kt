package com.spacejump.app

import com.spacejump.app.service.RestrictedAccess
import com.spacejump.app.service.RestrictedAccess.Facts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RestrictedAccessTest {
    private val installed = 1_000L
    private fun facts(
        sdk: Int = 34, source: Int = RestrictedAccess.DOWNLOADED_FILE, installedAt: Long = installed, on: Boolean = false,
        turnedOnAt: Long = 0, triedAt: Long = 0, infoAt: Long = 0,
    ) = Facts(sdk, source, installedAt, on, turnedOnAt, triedAt, infoAt)

    @Test fun offeredOnAndroid13AndNewerForAnAppFromAFile() {
        assertTrue(RestrictedAccess.offers(facts(sdk = 33)))
        assertTrue(RestrictedAccess.offers(facts(sdk = 36, source = RestrictedAccess.LOCAL_FILE)))
        assertFalse(RestrictedAccess.offers(facts(sdk = 32)))
        assertFalse(RestrictedAccess.offers(facts(source = RestrictedAccess.STORE)))
    }

    @Test fun aStoreInstallIsNeverOfferedEvenAfterATry() {
        assertFalse(RestrictedAccess.offers(facts(source = RestrictedAccess.STORE, triedAt = 2_000)))
    }

    @Test fun anInstallerThatDoesntSayIsOfferedOnlyAfterATryThatLeftItOff() {
        assertFalse(RestrictedAccess.offers(facts(source = RestrictedAccess.UNKNOWN)))
        assertTrue(RestrictedAccess.offers(facts(source = RestrictedAccess.UNKNOWN, triedAt = 2_000)))
        assertFalse(RestrictedAccess.offers(facts(source = RestrictedAccess.UNKNOWN, triedAt = 2_000, on = true)))
    }

    @Test fun goneWhileTheSwitchIsOnAndOnceItWasTurnedOnSinceTheInstall() {
        assertFalse(RestrictedAccess.offers(facts(on = true)))
        assertFalse(RestrictedAccess.offers(facts(turnedOnAt = 2_000)))
    }

    @Test fun anUpdateFromAFileBringsItBack() {
        assertTrue(RestrictedAccess.offers(facts(installedAt = 5_000, turnedOnAt = 2_000)))
        // A try before the update says nothing about now.
        assertEquals(1, RestrictedAccess.next(facts(installedAt = 5_000, triedAt = 2_000, infoAt = 3_000)))
    }

    @Test fun theStepsFollowEachOther() {
        assertEquals(1, RestrictedAccess.next(facts()))
        assertEquals(2, RestrictedAccess.next(facts(triedAt = 2_000)))
        assertEquals(3, RestrictedAccess.next(facts(triedAt = 2_000, infoAt = 3_000)))
        // Still off after the third step: back to App info.
        assertEquals(2, RestrictedAccess.next(facts(triedAt = 4_000, infoAt = 3_000)))
    }

    @Test fun theReportSaysHowItWasInstalled() {
        assertEquals("may block the switch, installed from a downloaded file", RestrictedAccess.line(facts()))
        assertEquals("switched on since the last install, installed from a file", RestrictedAccess.line(facts(source = RestrictedAccess.LOCAL_FILE, turnedOnAt = 2_000)))
        assertEquals("not on this Android version, installed from an unnamed source", RestrictedAccess.line(facts(sdk = 31, source = RestrictedAccess.UNKNOWN)))
    }
}
