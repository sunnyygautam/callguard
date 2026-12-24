package com.callguard.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.callguard.app.data.backup.LocalBackupExporter
import com.callguard.app.data.local.CallGuardDatabase
import com.callguard.app.data.repository.BlockedCallLogRepository
import com.callguard.app.data.repository.CallRecordingRepository
import com.callguard.app.data.repository.DeviceCallLogRepository
import com.callguard.app.data.repository.DeviceContactsRepository
import com.callguard.app.data.repository.PrefixRepository
import com.callguard.app.data.repository.SpamBlockerPreferencesRepository
import com.callguard.app.data.repository.WhitelistRepository
import com.callguard.app.ml.OnDeviceCallSummarizer
import com.callguard.app.telecom.BatteryOptimizationHelper
import com.callguard.app.telecom.CallAudioRecorder
import com.callguard.app.telecom.CallNotificationManager
import com.callguard.app.telecom.CallScreeningRoleHelper
import com.callguard.app.ui.CallGuardScreen
import com.callguard.app.ui.CallGuardViewModel
import com.callguard.app.ui.theme.CallGuardTheme

class MainActivity : ComponentActivity() {

    private val viewModel: CallGuardViewModel by viewModels {
        val database = CallGuardDatabase.getInstance(applicationContext)
        val prefixRepository = PrefixRepository(database.blockedPrefixDao())
        val whitelistRepository = WhitelistRepository(database.whitelistedCallerDao())
        val blockedCallLogRepository = BlockedCallLogRepository(database.blockedCallLogDao())
        val callRecordingRepository = CallRecordingRepository(
            context = applicationContext,
            dao = database.callRecordingDao()
        )
        val deviceCallLogRepository = DeviceCallLogRepository(applicationContext)
        val deviceContactsRepository = DeviceContactsRepository(applicationContext)
        val spamPrefsRepository = SpamBlockerPreferencesRepository(applicationContext)
        CallGuardViewModel.Factory(
            prefixRepository = prefixRepository,
            whitelistRepository = whitelistRepository,
            callLogRepository = blockedCallLogRepository,
            callRecordingRepository = callRecordingRepository,
            onDeviceCallSummarizer = OnDeviceCallSummarizer(applicationContext),
            deviceCallLogRepository = deviceCallLogRepository,
            deviceContactsRepository = deviceContactsRepository,
            spamPrefsRepository = spamPrefsRepository,
            localBackupExporter = LocalBackupExporter(
                context = applicationContext,
                prefixRepository = prefixRepository,
                spamPrefsRepository = spamPrefsRepository,
                blockedCallLogRepository = blockedCallLogRepository,
                deviceCallLogRepository = deviceCallLogRepository,
                deviceContactsRepository = deviceContactsRepository
            ),
            initialStatus = CallScreeningRoleHelper.getStatus(applicationContext),
            initialHasRecordAudioPermission = CallAudioRecorder.hasRecordAudioPermission(applicationContext),
            initialBatteryOptimizationStatus = BatteryOptimizationHelper.getStatus(applicationContext),
            initialCanUseFullScreenIntent = CallNotificationManager.canUseFullScreenIntent(applicationContext)
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch(Dispatchers.IO) {
            CallNotificationManager.ensureChannels(applicationContext)
        }
        handleDialIntent(intent)

        setContent {
            CallGuardTheme {
                CallGuardScreen(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDialIntent(intent)
    }

    private fun handleDialIntent(intent: Intent?) {
        if (intent == null) return
        val destination = intent.getStringExtra(CallNotificationManager.EXTRA_OPEN_DESTINATION)
        if (destination == CallNotificationManager.DESTINATION_CARRIER_SPAM_ACTIVITY) {
            viewModel.openCarrierSpamActivity()
            intent.removeExtra(CallNotificationManager.EXTRA_OPEN_DESTINATION)
            return
        }
        val action = intent.action ?: return
        if (action == Intent.ACTION_DIAL || action == Intent.ACTION_VIEW) {
            val telNumber = intent.data?.schemeSpecificPart
            viewModel.onExternalDialIntent(telNumber)
        }
    }
}
