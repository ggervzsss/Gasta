package com.ggervzsss.gasta.app.recovery

import kotlinx.coroutines.CancellationException

internal enum class Delivery { Success, Disabled, Retry, Failed }

/** Folder selection and delivery share a mutex so the result belongs to the attempted folder. */
internal suspend fun runBackup(
    attempt: Int,
    now: () -> Long = System::currentTimeMillis,
    before: suspend (Long) -> Unit,
    verify: suspend () -> Unit,
    success: suspend (Long) -> Unit,
    failed: suspend (String) -> Unit,
): Delivery {
    before(now())
    try {
        verify()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        failed(if (e is SecurityException) "Backup folder access lost. Choose the folder again."
            else "Unable to verify the latest backup. Check free space or choose the folder again.")
        return if (attempt == 0) Delivery.Retry else Delivery.Failed
    }
    success(now())
    return Delivery.Success
}
