package com.callguard.app

import com.callguard.app.data.local.BlockedPrefixEntity
import com.callguard.app.data.local.WhitelistEntryType
import com.callguard.app.data.local.WhitelistedCallerEntity
import com.callguard.app.data.repository.SpamBlockerSettings
import com.callguard.app.data.repository.WhitelistTrustMode
import com.callguard.app.telecom.SpamBlockerEngine
import com.callguard.app.telecom.SpamScreeningDecision
import com.callguard.app.telecom.WhitelistMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhitelistMatcherTest {

    private val blockedTelemarketerRule = BlockedPrefixEntity(
        id = 1L,
        prefixString = "+91140",
        normalizedPrefix = "+91140",
        label = "Telemarketer Series",
        isActive = true
    )

    @Test
    fun verifiedContactNumber_allowsCallAcrossBlockedPrefixAndDnd() {
        val whitelist = listOf(
            WhitelistedCallerEntity(
                id = 1L,
                entryType = WhitelistEntryType.VERIFIED_CONTACT,
                displayName = "HDFC Fraud Desk",
                matchValue = "+91 140 888 1234",
                normalizedKey = "contact:+911408881234",
                isActive = true
            )
        )
        val settings = SpamBlockerSettings(
            isSpamBlockerEnabled = true,
            doNotDisturbEnabled = true,
            blockBuiltInSpamSeries = true,
            whitelistTrustMode = WhitelistTrustMode.VERIFIED_CONTACT_ONLY
        )

        val decision = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = "+911408881234",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = false,
            activeManualPrefixes = listOf(blockedTelemarketerRule),
            settings = settings,
            isCallerInContacts = false,
            isCarrierReportedSpam = true,
            carrierSpamLabel = "Spam Likely",
            activeWhitelistEntries = whitelist
        )

        assertEquals(SpamScreeningDecision.Allow, decision)
    }

    @Test
    fun verifiedContactSavedName_survivesCliRotationWhenUserUpdatesContact() {
        val whitelist = listOf(
            WhitelistedCallerEntity(
                id = 2L,
                entryType = WhitelistEntryType.VERIFIED_CONTACT,
                displayName = "City Hospital Desk",
                matchValue = "+18005550101",
                normalizedKey = "contact:+18005550101",
                isActive = true
            )
        )
        val settings = SpamBlockerSettings(
            isSpamBlockerEnabled = true,
            blockBuiltInSpamSeries = true,
            whitelistTrustMode = WhitelistTrustMode.VERIFIED_CONTACT_ONLY
        )

        // New rotated CLI (+18005559999) saved under the existing "City Hospital Desk" contact
        val decision = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = "+18005559999",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = false,
            activeManualPrefixes = emptyList(),
            settings = settings,
            isCallerInContacts = true,
            matchedContactName = "City Hospital Desk",
            activeWhitelistEntries = whitelist
        )

        assertEquals(SpamScreeningDecision.Allow, decision)
    }

    @Test
    fun verifiedContactOnlyMode_ignoresAttestedBusinessEntriesEvenWhenNetworkAttested() {
        val whitelist = listOf(
            WhitelistedCallerEntity(
                id = 3L,
                entryType = WhitelistEntryType.ATTESTED_BUSINESS,
                displayName = "HDFC Bank",
                matchValue = "HDFC Bank",
                normalizedKey = "business:hdfc bank",
                isActive = true
            )
        )
        val settings = SpamBlockerSettings(
            isSpamBlockerEnabled = true,
            blockBuiltInSpamSeries = true,
            whitelistTrustMode = WhitelistTrustMode.VERIFIED_CONTACT_ONLY
        )

        val decision = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = "+911409998877",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = false,
            activeManualPrefixes = emptyList(),
            settings = settings,
            isCallerInContacts = false,
            activeWhitelistEntries = whitelist,
            attestedBusinessName = "HDFC Bank Ltd",
            isBusinessIdentityNetworkAttested = true
        )

        assertTrue(decision is SpamScreeningDecision.Block)
    }

    @Test
    fun attestedBusinessMode_allowsNetworkAttestedTransactionalCallerAcrossCampaignRotation() {
        val whitelist = listOf(
            WhitelistedCallerEntity(
                id = 4L,
                entryType = WhitelistEntryType.ATTESTED_BUSINESS,
                displayName = "HDFC Bank",
                matchValue = "HDFC Bank",
                normalizedKey = "business:hdfc bank",
                isActive = true
            )
        )
        val settings = SpamBlockerSettings(
            isSpamBlockerEnabled = true,
            blockBuiltInSpamSeries = true,
            whitelistTrustMode = WhitelistTrustMode.VERIFIED_CONTACT_AND_ATTESTED_BUSINESS
        )

        val decision = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = "+911407776655",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = false,
            activeManualPrefixes = listOf(blockedTelemarketerRule),
            settings = settings,
            isCallerInContacts = false,
            activeWhitelistEntries = whitelist,
            attestedBusinessName = "HDFC Bank Alerts",
            isBusinessIdentityNetworkAttested = true
        )

        assertEquals(SpamScreeningDecision.Allow, decision)
    }

    @Test
    fun attestedBusinessMode_blocksUnverifiedOrSpoofedCallsClaimingBusinessName() {
        val whitelist = listOf(
            WhitelistedCallerEntity(
                id = 5L,
                entryType = WhitelistEntryType.ATTESTED_BUSINESS,
                displayName = "HDFC Bank",
                matchValue = "HDFC Bank",
                normalizedKey = "business:hdfc bank",
                isActive = true
            )
        )
        val settings = SpamBlockerSettings(
            isSpamBlockerEnabled = true,
            blockBuiltInSpamSeries = true,
            blockSpoofedStirShakenCalls = true,
            whitelistTrustMode = WhitelistTrustMode.VERIFIED_CONTACT_AND_ATTESTED_BUSINESS
        )

        // 1. Unverified CNAP display name (no STIR/SHAKEN attestation) must still be blocked
        val unverifiedDecision = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = "+911407776655",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = false,
            activeManualPrefixes = emptyList(),
            settings = settings,
            activeWhitelistEntries = whitelist,
            attestedBusinessName = "HDFC Bank",
            isBusinessIdentityNetworkAttested = false
        )
        assertTrue(unverifiedDecision is SpamScreeningDecision.Block)

        // 2. STIR/SHAKEN failed spoofed call must NEVER bypass blocking via whitelist
        val spoofedDecision = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = "+911407776655",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = true,
            activeManualPrefixes = emptyList(),
            settings = settings,
            activeWhitelistEntries = whitelist,
            attestedBusinessName = "HDFC Bank",
            isBusinessIdentityNetworkAttested = true
        )
        assertTrue(spoofedDecision is SpamScreeningDecision.Block)
    }

    @Test
    fun hiddenOrPrivateCallers_neverBypassWhitelist() {
        val whitelist = listOf(
            WhitelistedCallerEntity(
                id = 6L,
                entryType = WhitelistEntryType.ATTESTED_BUSINESS,
                displayName = "City Hospital",
                matchValue = "City Hospital",
                normalizedKey = "business:city hospital",
                isActive = true
            )
        )

        val match = WhitelistMatcher.findMatchingWhitelistEntry(
            rawIncomingNumber = null,
            isHiddenOrPrivateCaller = true,
            isStirShakenVerificationFailed = false,
            activeWhitelistEntries = whitelist,
            trustMode = WhitelistTrustMode.VERIFIED_CONTACT_AND_ATTESTED_BUSINESS,
            isCallerInContacts = false,
            attestedBusinessName = "City Hospital",
            isBusinessIdentityNetworkAttested = true
        )

        assertNull(match)
    }

    @Test
    fun businessNameMatching_respectsWholeWordBoundariesAndRejectsSpamLabels() {
        assertTrue(WhitelistMatcher.businessNamesMatch("HDFC Bank Ltd.", "HDFC Bank"))
        assertTrue(WhitelistMatcher.businessNamesMatch("  hdfc-bank alerts ", "HDFC Bank"))
        assertFalse(WhitelistMatcher.businessNamesMatch("FakeHDFC Bank", "HDFC Bank"))
        assertFalse(WhitelistMatcher.businessNamesMatch("MyHDFCBank", "HDFC Bank"))

        assertFalse(WhitelistMatcher.isValidBusinessIdentityLabel("Spam Likely"))
        assertFalse(WhitelistMatcher.isValidBusinessIdentityLabel("Scam Risk"))
        assertFalse(WhitelistMatcher.isValidBusinessIdentityLabel("+1 800 555 0199"))
        assertTrue(WhitelistMatcher.isValidBusinessIdentityLabel("HDFC Bank Alerts"))
    }

    @Test
    fun inactiveWhitelistEntry_isIgnored() {
        val inactiveEntry = WhitelistedCallerEntity(
            id = 7L,
            entryType = WhitelistEntryType.VERIFIED_CONTACT,
            displayName = "Delivery Hotline",
            matchValue = "+18005550192",
            normalizedKey = "contact:+18005550192",
            isActive = false
        )

        val match = WhitelistMatcher.findMatchingWhitelistEntry(
            rawIncomingNumber = "+18005550192",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = false,
            activeWhitelistEntries = listOf(inactiveEntry),
            trustMode = WhitelistTrustMode.VERIFIED_CONTACT_ONLY,
            isCallerInContacts = false
        )

        assertNull(match)

        val activeMatch = WhitelistMatcher.findMatchingWhitelistEntry(
            rawIncomingNumber = "+18005550192",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = false,
            activeWhitelistEntries = listOf(inactiveEntry.copy(isActive = true)),
            trustMode = WhitelistTrustMode.VERIFIED_CONTACT_ONLY,
            isCallerInContacts = false
        )

        assertNotNull(activeMatch)
    }
}
