package com.callguard.app.telecom

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SimSlotResolverTest {

    private val dualSimSnapshot = SimSlotSnapshot(
        subscriptions = listOf(
            SimSubscriptionRecord(
                slotIndex = 0,
                subscriptionId = 1,
                iccId = "8991000901234567890F",
                displayName = "Airtel"
            ),
            SimSubscriptionRecord(
                slotIndex = 1,
                subscriptionId = 5,
                iccId = "8991874040000123456",
                displayName = "Jio"
            )
        ),
        orderedAccountIds = listOf("acct_primary", "acct_secondary"),
        accountLabelsById = mapOf(
            "acct_primary" to "Airtel",
            "acct_secondary" to "Jio"
        )
    )

    @Test
    fun resolvesSim1AndSim2FromNumericSubscriptionId() {
        val sim1 = SimSlotResolver.resolveFromAccountId(
            accountId = "1",
            snapshot = dualSimSnapshot
        )
        val sim2 = SimSlotResolver.resolveFromAccountId(
            accountId = "5",
            snapshot = dualSimSnapshot
        )

        assertEquals(SimSlotInfo(slotNumber = 1, carrierName = "Airtel"), sim1)
        assertEquals(SimSlotInfo(slotNumber = 2, carrierName = "Jio"), sim2)
    }

    @Test
    fun resolvesSimSlotFromIccIdIgnoringTrailingFPadding() {
        val sim1WithoutF = SimSlotResolver.resolveFromAccountId(
            accountId = "8991000901234567890",
            snapshot = dualSimSnapshot
        )
        val sim2WithF = SimSlotResolver.resolveFromAccountId(
            accountId = "8991874040000123456F",
            snapshot = dualSimSnapshot
        )

        assertEquals(1, sim1WithoutF?.slotNumber)
        assertEquals("Airtel", sim1WithoutF?.carrierName)
        assertEquals(2, sim2WithF?.slotNumber)
        assertEquals("Jio", sim2WithF?.carrierName)
    }

    @Test
    fun resolvesSimSlotFromUniqueCarrierAccountLabel() {
        val sim2 = SimSlotResolver.resolveFromAccountId(
            accountId = "opaque_id_unknown",
            accountLabel = "Jio",
            snapshot = dualSimSnapshot
        )

        assertEquals(SimSlotInfo(slotNumber = 2, carrierName = "Jio"), sim2)
    }

    @Test
    fun resolvesExplicitSimAndSlotPatternsWhenSubscriptionsUnavailable() {
        val emptySnapshot = SimSlotSnapshot()

        val sim1 = SimSlotResolver.resolveFromAccountId(
            accountId = "SIM 1",
            snapshot = emptySnapshot
        )
        val sim2 = SimSlotResolver.resolveFromAccountId(
            accountId = "telecom_slot_2",
            accountLabel = "Slot 2",
            snapshot = emptySnapshot
        )

        assertEquals(SimSlotInfo(slotNumber = 1, carrierName = null), sim1)
        assertEquals(SimSlotInfo(slotNumber = 2, carrierName = null), sim2)
    }

    @Test
    fun fallsBackToOrderedTelecomAccountsWhenSubscriptionsEmpty() {
        val accountsOnlySnapshot = SimSlotSnapshot(
            subscriptions = emptyList(),
            orderedAccountIds = listOf("handle_alpha", "handle_beta"),
            accountLabelsById = mapOf(
                "handle_alpha" to "Vodafone",
                "handle_beta" to "BSNL"
            )
        )

        val sim1 = SimSlotResolver.resolveFromAccountId(
            accountId = "handle_alpha",
            snapshot = accountsOnlySnapshot
        )
        val sim2 = SimSlotResolver.resolveFromAccountId(
            accountId = "handle_beta",
            snapshot = accountsOnlySnapshot
        )

        assertEquals(SimSlotInfo(slotNumber = 1, carrierName = "Vodafone"), sim1)
        assertEquals(SimSlotInfo(slotNumber = 2, carrierName = "BSNL"), sim2)
    }

    @Test
    fun returnsNullForBlankOrUnmatchedAccountId() {
        assertNull(SimSlotResolver.resolveFromAccountId(accountId = null, snapshot = dualSimSnapshot))
        assertNull(SimSlotResolver.resolveFromAccountId(accountId = "   ", snapshot = dualSimSnapshot))
        assertNull(SimSlotResolver.resolveFromAccountId(accountId = "unknown_voip_account", snapshot = dualSimSnapshot))
    }

    @Test
    fun formatsShortAndFullLabelsWithoutDuplicateSimPrefix() {
        val withCarrier = SimSlotInfo(slotNumber = 1, carrierName = "Airtel")
        val duplicateSimName = SimSlotInfo(slotNumber = 2, carrierName = "SIM 2")
        val compactDuplicate = SimSlotInfo(slotNumber = 1, carrierName = "sim1")
        val noCarrier = SimSlotInfo(slotNumber = 2, carrierName = null)

        assertEquals("SIM 1", withCarrier.shortLabel)
        assertEquals("SIM 1 • Airtel", withCarrier.fullLabel)
        assertEquals("SIM 2", duplicateSimName.fullLabel)
        assertEquals("SIM 1", compactDuplicate.fullLabel)
        assertEquals("SIM 2", noCarrier.fullLabel)
    }
}
