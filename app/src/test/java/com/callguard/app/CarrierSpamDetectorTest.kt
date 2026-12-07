package com.callguard.app

import android.media.AudioManager
import com.callguard.app.data.repository.CarrierSpamAction
import com.callguard.app.data.repository.SpamBlockerSettings
import com.callguard.app.telecom.CallSessionManager
import com.callguard.app.telecom.CarrierSpamDetector
import com.callguard.app.telecom.SpamBlockerEngine
import com.callguard.app.telecom.SpamScreeningDecision
import com.callguard.app.telecom.VolumeSilenceBroadcastFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarrierSpamDetectorTest {

    @Test
    fun `benign carrier and OEM Telecom extras never trigger false carrier spam`() {
        val benignExtras = mapOf<String, Any?>(
            "verstat_supported" to true,
            "ims_verstat_passed" to true,
            "verstat_status" to "TN-Validation-Passed",
            "spam_check_enabled" to true,
            "is_spam_checked" to true,
            "not_spam" to true,
            "non_spam_caller" to true,
            "anti_spam_protection_enabled" to "true",
            "spam_filter_available" to "true",
            "spam_status" to 1,
            "spam_category" to 1,
            "spam_confidence" to 1,
            "caller_id_category" to "PERSONAL",
            "com.oem.verstat" to "true",
            "android.telecom.extra.CALLER_NUMBER_VERIFICATION_STATUS" to 1
        )

        val report = CarrierSpamDetector.detectFromExtrasMap(
            callerDisplayName = "Ananya Verma",
            extras = benignExtras,
            isCallerInContacts = false
        )

        assertFalse("Benign OEM/carrier extras must never be flagged as spam", report.isCarrierSpam)
        assertEquals("", report.reportedLabel)
    }

    @Test
    fun `negated CNAP labels such as Not Spam or Verified Caller are not flagged`() {
        val negatedNames = listOf(
            "Not Spam",
            "Not a Spam",
            "Non-Spam Caller",
            "No Spam Risk",
            "Verified Caller",
            "Verified Business"
        )
        for (name in negatedNames) {
            val report = CarrierSpamDetector.detectFromExtrasMap(
                callerDisplayName = name,
                extras = emptyMap(),
                isCallerInContacts = false
            )
            assertFalse("'$name' must not be treated as spam", report.isCarrierSpam)
        }
    }

    @Test
    fun `explicit positive carrier spam extras and CNAP labels are detected`() {
        val boolFlagReport = CarrierSpamDetector.detectFromExtrasMap(
            callerDisplayName = null,
            extras = mapOf("com.carrier.telecom.extra.is_spam" to true),
            isCallerInContacts = false
        )
        assertTrue(boolFlagReport.isCarrierSpam)
        assertEquals("Carrier Reported Spam", boolFlagReport.reportedLabel)

        val stringBoolFlagReport = CarrierSpamDetector.detectFromExtrasMap(
            callerDisplayName = null,
            extras = mapOf("spam_detected" to "true"),
            isCallerInContacts = false
        )
        assertTrue(stringBoolFlagReport.isCarrierSpam)

        val categoryLabelReport = CarrierSpamDetector.detectFromExtrasMap(
            callerDisplayName = null,
            extras = mapOf("caller_id_category" to "Scam Likely"),
            isCallerInContacts = false
        )
        assertTrue(categoryLabelReport.isCarrierSpam)
        assertEquals("Scam Likely", categoryLabelReport.reportedLabel)

        val cnapReport = CarrierSpamDetector.detectFromExtrasMap(
            callerDisplayName = "Potential Spam",
            extras = emptyMap(),
            isCallerInContacts = false
        )
        assertTrue(cnapReport.isCarrierSpam)
        assertEquals("Potential Spam", cnapReport.reportedLabel)
    }

    @Test
    fun `saved contacts are never flagged even with explicit carrier spam extras`() {
        val report = CarrierSpamDetector.detectFromExtrasMap(
            callerDisplayName = "Spam Likely",
            extras = mapOf("is_spam" to true),
            isCallerInContacts = true
        )
        assertFalse(report.isCarrierSpam)
    }

    @Test
    fun `carrier spam silence mode allows normal unsaved calls and silences only carrier spam`() {
        val settings = SpamBlockerSettings(
            isSpamBlockerEnabled = true,
            blockCarrierReportedSpam = true,
            carrierSpamAction = CarrierSpamAction.SILENCE,
            blockBuiltInSpamSeries = true,
            blockSpoofedStirShakenCalls = true,
            blockHiddenPrivateCalls = false,
            silenceOnlyMode = false
        )

        // Normal unsaved caller with benign carrier IMS extras -> MUST ring normally (Allow)
        val benignReport = CarrierSpamDetector.detectFromExtrasMap(
            callerDisplayName = null,
            extras = mapOf(
                "verstat_supported" to true,
                "spam_check_enabled" to true,
                "spam_status" to 1
            ),
            isCallerInContacts = false
        )
        val normalDecision = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = "+919876543210",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = false,
            activeManualPrefixes = emptyList(),
            settings = settings,
            isCallerInContacts = false,
            isCarrierReportedSpam = benignReport.isCarrierSpam,
            carrierSpamLabel = benignReport.reportedLabel.ifBlank { null }
        )
        assertEquals(SpamScreeningDecision.Allow, normalDecision)

        // Real carrier-reported spam call -> MUST be silenced (silenceOnly = true)
        val spamReport = CarrierSpamDetector.detectFromExtrasMap(
            callerDisplayName = "Spam Likely",
            extras = emptyMap(),
            isCallerInContacts = false
        )
        val spamDecision = SpamBlockerEngine.evaluateIncomingCall(
            rawIncomingNumber = "+919876543211",
            isHiddenOrPrivateCaller = false,
            isStirShakenVerificationFailed = false,
            activeManualPrefixes = emptyList(),
            settings = settings,
            isCallerInContacts = false,
            isCarrierReportedSpam = spamReport.isCarrierSpam,
            carrierSpamLabel = spamReport.reportedLabel
        )
        assertTrue(spamDecision is SpamScreeningDecision.Block)
        val block = spamDecision as SpamScreeningDecision.Block
        assertEquals("Carrier Spam", block.matchedPrefix)
        assertTrue(block.silenceOnly)
    }

    @Test
    fun `clearScreeningSilenceState prevents stale silence handoff on subsequent allowed call`() {
        CallSessionManager.markCallSilencedByScreening(
            rawNumber = "+919876543210",
            carrierSpamLabel = "Spam Likely"
        )
        CallSessionManager.clearScreeningSilenceState("+919876543210")
        assertNull(CallSessionManager.consumeScreeningSilenceState("+919876543210"))
    }

    @Test
    fun `volume silence broadcast filter ignores call setup and non-ring streams`() {
        // Pre-settle window (< 500ms after ringer start) must be ignored
        assertFalse(
            VolumeSilenceBroadcastFilter.shouldSilenceOnVolumeChanged(
                streamType = AudioManager.STREAM_RING,
                newVolume = 4,
                prevVolume = 5,
                elapsedSinceRingerStartMs = 200L
            )
        )

        // Non-ring streams (voice call, media, alarm, unknown) must be ignored
        assertFalse(
            VolumeSilenceBroadcastFilter.shouldSilenceOnVolumeChanged(
                streamType = AudioManager.STREAM_VOICE_CALL,
                newVolume = 3,
                prevVolume = 5,
                elapsedSinceRingerStartMs = 1_500L
            )
        )
        assertFalse(
            VolumeSilenceBroadcastFilter.shouldSilenceOnVolumeChanged(
                streamType = AudioManager.STREAM_MUSIC,
                newVolume = 3,
                prevVolume = 5,
                elapsedSinceRingerStartMs = 1_500L
            )
        )
        assertFalse(
            VolumeSilenceBroadcastFilter.shouldSilenceOnVolumeChanged(
                streamType = -1,
                newVolume = 3,
                prevVolume = 5,
                elapsedSinceRingerStartMs = 1_500L
            )
        )

        // Unchanged volume echo must be ignored
        assertFalse(
            VolumeSilenceBroadcastFilter.shouldSilenceOnVolumeChanged(
                streamType = AudioManager.STREAM_RING,
                newVolume = 5,
                prevVolume = 5,
                elapsedSinceRingerStartMs = 1_500L
            )
        )

        // Genuine STREAM_RING volume press after settle window MUST silence
        assertTrue(
            VolumeSilenceBroadcastFilter.shouldSilenceOnVolumeChanged(
                streamType = AudioManager.STREAM_RING,
                newVolume = 4,
                prevVolume = 5,
                elapsedSinceRingerStartMs = 1_500L
            )
        )
    }

    @Test
    fun `ringer mode filter ignores unchanged vibrate mode and reacts to genuine mode change`() {
        // Phone already in Vibrate mode at ring start -> duplicate broadcast must NOT kill vibration
        assertFalse(
            VolumeSilenceBroadcastFilter.shouldSilenceOnRingerModeChanged(
                newMode = AudioManager.RINGER_MODE_VIBRATE,
                initialModeAtRingStart = AudioManager.RINGER_MODE_VIBRATE,
                elapsedSinceRingerStartMs = 1_500L
            )
        )

        // Before settle window -> ignored
        assertFalse(
            VolumeSilenceBroadcastFilter.shouldSilenceOnRingerModeChanged(
                newMode = AudioManager.RINGER_MODE_SILENT,
                initialModeAtRingStart = AudioManager.RINGER_MODE_NORMAL,
                elapsedSinceRingerStartMs = 100L
            )
        )

        // Genuine user transition from Normal -> Vibrate or Silent while ringing -> MUST silence
        assertTrue(
            VolumeSilenceBroadcastFilter.shouldSilenceOnRingerModeChanged(
                newMode = AudioManager.RINGER_MODE_VIBRATE,
                initialModeAtRingStart = AudioManager.RINGER_MODE_NORMAL,
                elapsedSinceRingerStartMs = 1_500L
            )
        )
        assertTrue(
            VolumeSilenceBroadcastFilter.shouldSilenceOnRingerModeChanged(
                newMode = AudioManager.RINGER_MODE_SILENT,
                initialModeAtRingStart = AudioManager.RINGER_MODE_NORMAL,
                elapsedSinceRingerStartMs = 1_500L
            )
        )
    }
}
