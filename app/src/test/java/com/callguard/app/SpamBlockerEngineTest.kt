package com.callguard.app

import com.callguard.app.data.local.BlockedPrefixEntity
import com.callguard.app.data.repository.CarrierSpamAction
import com.callguard.app.data.repository.SpamBlockerSettings
import com.callguard.app.telecom.CallSessionManager
import com.callguard.app.telecom.CarrierSpamDetector
import com.callguard.app.telecom.SpamBlockerEngine
import com.callguard.app.telecom.SpamScreeningDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpamBlockerEngineTest {

    private val customRule = BlockedPrefixEntity(
        id = 1L,
        prefixString = "0114",
        normalizedPrefix = "0114",
        label = "Custom Promo",
        isActive = true
    )

    @Test
    fun `master switch disabled allows all calls even if matching spam criteria`() {
        val decision = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = "+911408889999",
            isHiddenOrPrivateCaller = true,
            isStirShakenVerificationFailed = true,
            activeManualPrefixes = listOf(customRule),
            settings = SpamBlockerSettings(isSpamBlockerEnabled = false)
        )
        assertEquals(SpamScreeningDecision.Allow, decision)
    }

    @Test
    fun `blocks hidden private caller when setting enabled`() {
        val decision = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = null,
            isHiddenOrPrivateCaller = true,
            isStirShakenVerificationFailed = false,
            activeManualPrefixes = emptyList(),
            settings = SpamBlockerSettings(
                isSpamBlockerEnabled = true,
                blockHiddenPrivateCalls = true,
                silenceOnlyMode = false
            )
        )
        assertTrue(decision is SpamScreeningDecision.Block)
        val block = decision as SpamScreeningDecision.Block
        assertEquals("Private", block.matchedPrefix)
        assertFalse(block.silenceOnly)
    }

    @Test
    fun `blocks STIR SHAKEN failed verification call when spoofed protection enabled`() {
        val decision = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = "+14155550199",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = true,
            activeManualPrefixes = emptyList(),
            settings = SpamBlockerSettings(
                isSpamBlockerEnabled = true,
                blockSpoofedStirShakenCalls = true,
                silenceOnlyMode = true
            )
        )
        assertTrue(decision is SpamScreeningDecision.Block)
        val block = decision as SpamScreeningDecision.Block
        assertEquals("STIR/SHAKEN", block.matchedPrefix)
        assertTrue(block.silenceOnly)
    }

    @Test
    fun `blocks built-in telemarketer series when enabled and allows when disabled`() {
        val blocked = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = "+1 (800) 555-0199",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = false,
            activeManualPrefixes = emptyList(),
            settings = SpamBlockerSettings(
                isSpamBlockerEnabled = true,
                blockBuiltInSpamSeries = true
            )
        )
        assertTrue(blocked is SpamScreeningDecision.Block)
        assertEquals("+1800", (blocked as SpamScreeningDecision.Block).matchedPrefix)

        val allowed = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = "+1 (800) 555-0199",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = false,
            activeManualPrefixes = emptyList(),
            settings = SpamBlockerSettings(
                isSpamBlockerEnabled = true,
                blockBuiltInSpamSeries = false
            )
        )
        assertEquals(SpamScreeningDecision.Allow, allowed)
    }

    @Test
    fun `manual prefix rules take priority over built-in series`() {
        val customTelemarketer = BlockedPrefixEntity(
            id = 9L,
            prefixString = "+91140",
            normalizedPrefix = "+91140",
            label = "My Custom Label",
            isActive = true
        )
        val decision = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = "+91 140-999-1234",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = false,
            activeManualPrefixes = listOf(customTelemarketer),
            settings = SpamBlockerSettings(
                isSpamBlockerEnabled = true,
                blockBuiltInSpamSeries = true
            )
        )
        assertTrue(decision is SpamScreeningDecision.Block)
        assertEquals("My Custom Label", (decision as SpamScreeningDecision.Block).reasonLabel)
    }

    @Test
    fun `do not disturb rejects non-contact callers even when regular spam blocker is disabled`() {
        val decision = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = "+14155550192",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = false,
            activeManualPrefixes = emptyList(),
            settings = SpamBlockerSettings(
                isSpamBlockerEnabled = false,
                doNotDisturbEnabled = true,
                silenceOnlyMode = true
            ),
            isCallerInContacts = false
        )
        assertTrue(decision is SpamScreeningDecision.Block)
        val block = decision as SpamScreeningDecision.Block
        assertEquals("DND", block.matchedPrefix)
        assertFalse(block.silenceOnly)
    }

    @Test
    fun `do not disturb allows callers found in contacts`() {
        val decision = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = "+14155550192",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = false,
            activeManualPrefixes = emptyList(),
            settings = SpamBlockerSettings(
                isSpamBlockerEnabled = true,
                doNotDisturbEnabled = true,
                blockBuiltInSpamSeries = true
            ),
            isCallerInContacts = true
        )
        assertEquals(SpamScreeningDecision.Allow, decision)
    }

    @Test
    fun `do not disturb rejects hidden private callers`() {
        val decision = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = null,
            isHiddenOrPrivateCaller = true,
            isStirShakenVerificationFailed = false,
            activeManualPrefixes = emptyList(),
            settings = SpamBlockerSettings(
                isSpamBlockerEnabled = false,
                doNotDisturbEnabled = true
            ),
            isCallerInContacts = false
        )
        assertTrue(decision is SpamScreeningDecision.Block)
        assertEquals("DND", (decision as SpamScreeningDecision.Block).matchedPrefix)
    }

    @Test
    fun `exact phone number in blocked list rejects matching incoming call`() {
        val exactRule = BlockedPrefixEntity(
            id = 12L,
            prefixString = "+1 (415) 555-0199",
            normalizedPrefix = "+14155550199",
            label = "",
            isActive = true,
            matchType = com.callguard.app.data.local.BlockedMatchType.EXACT_NUMBER
        )
        val blocked = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = "415-555-0199",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = false,
            activeManualPrefixes = listOf(exactRule),
            settings = SpamBlockerSettings(
                isSpamBlockerEnabled = true,
                blockBuiltInSpamSeries = false
            )
        )
        assertTrue(blocked is SpamScreeningDecision.Block)
        val block = blocked as SpamScreeningDecision.Block
        assertEquals("+1 (415) 555-0199", block.matchedPrefix)
        assertEquals("Blocked Number", block.reasonLabel)

        val otherCaller = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = "+14155550198",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = false,
            activeManualPrefixes = listOf(exactRule),
            settings = SpamBlockerSettings(
                isSpamBlockerEnabled = true,
                blockBuiltInSpamSeries = false
            )
        )
        assertEquals(SpamScreeningDecision.Allow, otherCaller)
    }

    @Test
    fun `carrier spam detector flags common carrier CNAP labels and ignores normal names`() {
        val spamLikely = CarrierSpamDetector.detectFromSignals(
            callerDisplayName = "Spam Likely",
            isCallerInContacts = false
        )
        assertTrue(spamLikely.isCarrierSpam)
        assertEquals("Spam Likely", spamLikely.reportedLabel)

        val scamLikely = CarrierSpamDetector.detectFromSignals(
            callerDisplayName = "Scam Likely",
            isCallerInContacts = false
        )
        assertTrue(scamLikely.isCarrierSpam)
        assertEquals("Scam Likely", scamLikely.reportedLabel)

        val fraudRisk = CarrierSpamDetector.detectFromSignals(
            callerDisplayName = "Potential Fraud Risk",
            isCallerInContacts = false
        )
        assertTrue(fraudRisk.isCarrierSpam)

        val telemarketer = CarrierSpamDetector.detectFromSignals(
            callerDisplayName = "Telemarketer",
            isCallerInContacts = false
        )
        assertTrue(telemarketer.isCarrierSpam)

        val normalContact = CarrierSpamDetector.detectFromSignals(
            callerDisplayName = "Sarah Parker",
            isCallerInContacts = false
        )
        assertFalse(normalContact.isCarrierSpam)
    }

    @Test
    fun `carrier spam detector protects saved contacts and detects extra signals`() {
        val savedContact = CarrierSpamDetector.detectFromSignals(
            callerDisplayName = "Spam Likely",
            isCallerInContacts = true
        )
        assertFalse(savedContact.isCarrierSpam)

        val fromCarrierExtra = CarrierSpamDetector.detectFromSignals(
            callerDisplayName = null,
            carrierExtraSignals = listOf("Carrier Spam Warning"),
            isCallerInContacts = false
        )
        assertTrue(fromCarrierExtra.isCarrierSpam)
        assertEquals("Carrier Spam Warning", fromCarrierExtra.reportedLabel)
    }

    @Test
    fun `carrier reported spam blocks or silences according to carrierSpamAction`() {
        val blocked = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = "+14155550177",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = false,
            activeManualPrefixes = emptyList(),
            settings = SpamBlockerSettings(
                isSpamBlockerEnabled = true,
                blockCarrierReportedSpam = true,
                carrierSpamAction = CarrierSpamAction.BLOCK,
                blockBuiltInSpamSeries = false,
                silenceOnlyMode = false
            ),
            isCallerInContacts = false,
            isCarrierReportedSpam = true,
            carrierSpamLabel = "Spam Likely"
        )
        assertTrue(blocked is SpamScreeningDecision.Block)
        val blockDecision = blocked as SpamScreeningDecision.Block
        assertEquals("Carrier Spam", blockDecision.matchedPrefix)
        assertFalse(blockDecision.silenceOnly)
        assertTrue(blockDecision.reasonLabel.contains("Spam Likely"))

        val silenced = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = "+14155550177",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = false,
            activeManualPrefixes = emptyList(),
            settings = SpamBlockerSettings(
                isSpamBlockerEnabled = true,
                blockCarrierReportedSpam = true,
                carrierSpamAction = CarrierSpamAction.SILENCE,
                blockBuiltInSpamSeries = false,
                silenceOnlyMode = false
            ),
            isCallerInContacts = false,
            isCarrierReportedSpam = true,
            carrierSpamLabel = "Scam Likely"
        )
        assertTrue(silenced is SpamScreeningDecision.Block)
        val silenceDecision = silenced as SpamScreeningDecision.Block
        assertEquals("Carrier Spam", silenceDecision.matchedPrefix)
        assertTrue(silenceDecision.silenceOnly)

        val disabled = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = "+14155550177",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = false,
            activeManualPrefixes = emptyList(),
            settings = SpamBlockerSettings(
                isSpamBlockerEnabled = true,
                blockCarrierReportedSpam = false,
                carrierSpamAction = CarrierSpamAction.BLOCK,
                blockBuiltInSpamSeries = false
            ),
            isCallerInContacts = false,
            isCarrierReportedSpam = true,
            carrierSpamLabel = "Spam Likely"
        )
        assertEquals(SpamScreeningDecision.Allow, disabled)

        val savedContact = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = "+14155550177",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = false,
            activeManualPrefixes = emptyList(),
            settings = SpamBlockerSettings(
                isSpamBlockerEnabled = true,
                blockCarrierReportedSpam = true,
                carrierSpamAction = CarrierSpamAction.BLOCK,
                blockBuiltInSpamSeries = false
            ),
            isCallerInContacts = true,
            isCarrierReportedSpam = true,
            carrierSpamLabel = "Spam Likely"
        )
        assertEquals(SpamScreeningDecision.Allow, savedContact)
    }

    @Test
    fun `screening silence handoff matches formatted numbers once and expires on consume`() {
        CallSessionManager.markCallSilencedByScreening(
            rawNumber = "+1 (415) 555-0188",
            carrierSpamLabel = "Spam Likely"
        )
        val mismatch = CallSessionManager.consumeScreeningSilenceState("+14155550199")
        assertNull(mismatch)

        val consumed = CallSessionManager.consumeScreeningSilenceState("415-555-0188")
        assertNotNull(consumed)
        assertEquals("Spam Likely", consumed?.carrierSpamLabel)

        val consumedTwice = CallSessionManager.consumeScreeningSilenceState("415-555-0188")
        assertNull(consumedTwice)
    }
}
