package com.ggervzsss.gasta.app

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object Home : NavKey
@Serializable data object SetAside : NavKey
@Serializable data object Accounts : NavKey
@Serializable data class Statement(val id: String, val operation: String? = null) : NavKey
@Serializable data class Held(val account: String, val fund: String? = null) : NavKey
@Serializable data object Settings : NavKey
@Serializable data object History : NavKey
@Serializable data class Presets(val slot: Int? = null, val edit: String? = null, val categories: Boolean = false) : NavKey
@Serializable data object Reports : NavKey
@Serializable internal data object InsightReminder : NavKey
@Serializable data object Reminders : NavKey
@Serializable data object Recovery : NavKey
@Serializable data object Loans : NavKey
@Serializable data object Bills : NavKey
@Serializable internal data class BillReminder(val cycle: String) : NavKey
@Serializable internal data class LoanReminder(val id: String) : NavKey
@Serializable data object Groups : NavKey
@Serializable data object Sheets : NavKey
@Serializable data class Funds(val from: String?, val to: String?) : NavKey
