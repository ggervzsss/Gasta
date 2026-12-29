package com.ggervzsss.gasta.app.design

import com.ggervzsss.gasta.app.R

private val separator = Regex("[^\\p{L}\\p{N}]+")

// Whole words keep "parent" from looking like rent. Never infer a stored icon from a label.
internal fun purposeIcon(label: String): String? {
    val words = label.lowercase().split(separator).toSet()
    return when {
        "repair" in words || "repairs" in words -> "repair"
        "lpg" in words -> "lpg"
        "fuel" in words || "gasoline" in words || "petrol" in words -> "fuel"
        "tricycle" in words || "tric" in words -> "tricycle"
        "jeep" in words || "jeepney" in words -> "jeepney"
        "taxi" in words -> "taxi"
        "bike" in words || "bicycle" in words -> "bike"
        "subscription" in words || "subscriptions" in words -> "subscription"
        "laptop" in words -> "computer"
        "phone" in words -> "phone"
        "concert" in words || "ticket" in words || "tickets" in words -> "tickets"
        "rent" in words || "home" in words || "cabin" in words -> "home"
        "trip" in words -> "travel"
        "coffee" in words -> "coffee"
        "food" in words || "lunch" in words || "dinner" in words -> "food"
        "tuition" in words || "school" in words -> "education"
        "gift" in words || "gifts" in words -> "gift"
        else -> null
    }
}

internal fun purposeArt(label: String) = catalogArt[purposeIcon(label)] ?: R.drawable.art_receipt

internal fun billArt(label: String): Int {
    val words = label.lowercase().split(separator)
    return when {
        "water" in words -> R.drawable.art_tap
        "electric" in words || "electricity" in words -> R.drawable.art_bolt
        "internet" in words || "wifi" in words -> R.drawable.art_wifi
        "music" in words -> R.drawable.art_music
        else -> catalogArt[purposeIcon(label)] ?: R.drawable.art_bill
    }
}
