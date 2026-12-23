package com.ggervzsss.gasta.storage.backup

import java.io.IOException

/** Wrong credentials and failed authentication deliberately share one public result. */
class BackupFileException internal constructor(val reason: Reason, message: String) : IOException(message) {
    enum class Reason { Incompatible, Unlock, WrongFile, Damaged, Capacity }
}
