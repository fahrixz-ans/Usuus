package com.fantrative.transactionflow.ui.screens.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.data.sync.CloudSyncEngine
import com.fantrative.transactionflow.data.sync.SyncScheduler
import com.fantrative.transactionflow.data.sync.SyncStatusTracker
import com.fantrative.transactionflow.data.sync.SyncStatusUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SyncInfoViewModel @Inject constructor(
    private val engine: CloudSyncEngine,
    private val scheduler: SyncScheduler,
    tracker: SyncStatusTracker,
) : ViewModel() {

    val status: StateFlow<SyncStatusUi> = tracker.status
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SyncStatusUi(com.fantrative.transactionflow.data.sync.SyncLabel.SYNCED))

    /** Coba ulang seluruh antrean yang gagal. */
    fun retrySync() {
        viewModelScope.launch {
            engine.retryFailed()
            scheduler.requestSync(userInitiated = true)
        }
    }

    /** Selesaikan konflik dengan memakai data di perangkat ini. */
    fun resolveConflictsUseLocal() {
        viewModelScope.launch {
            engine.resolveConflictsUseLocal()
            scheduler.requestSync(userInitiated = true)
        }
    }
}
