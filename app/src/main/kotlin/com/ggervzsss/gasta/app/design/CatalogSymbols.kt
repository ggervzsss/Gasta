package com.ggervzsss.gasta.app.design

import androidx.annotation.DrawableRes
import com.ggervzsss.gasta.app.R

internal data class CatalogSymbol(val key: String, val label: String, @DrawableRes val art: Int)

// Keys are stored in receipts, presets and backups. Only the picker order and labels are visual.
internal val catalogSymbols = listOf(
    CatalogSymbol("food", "Meal", R.drawable.art_food),
    CatalogSymbol("coffee", "Coffee", R.drawable.art_coffee),
    CatalogSymbol("snack", "Snack", R.drawable.art_snack),
    CatalogSymbol("drink", "Cold drink", R.drawable.art_milk),
    CatalogSymbol("water", "Bottled water", R.drawable.art_water),
    CatalogSymbol("shopping", "Shopping cart", R.drawable.art_cart),

    CatalogSymbol("transport", "Bus", R.drawable.art_bus),
    CatalogSymbol("tricycle", "Tricycle", R.drawable.art_tricycle),
    CatalogSymbol("jeepney", "Jeepney", R.drawable.art_jeepney),
    CatalogSymbol("taxi", "Taxi", R.drawable.art_taxi),
    CatalogSymbol("bike", "Bicycle", R.drawable.art_bike),
    CatalogSymbol("fuel", "Fuel pump", R.drawable.art_fuel),

    CatalogSymbol("home", "House", R.drawable.art_home),
    CatalogSymbol("tap", "Faucet", R.drawable.art_tap),
    CatalogSymbol("utilities", "Electricity", R.drawable.art_bolt),
    CatalogSymbol("lpg", "LPG cylinder", R.drawable.art_lpg),
    CatalogSymbol("internet", "Internet", R.drawable.art_wifi),
    CatalogSymbol("phone", "Phone", R.drawable.art_phone),

    CatalogSymbol("care", "Personal care", R.drawable.art_care),
    CatalogSymbol("health", "Health", R.drawable.art_health),
    CatalogSymbol("gift", "Gift", R.drawable.art_gift),
    CatalogSymbol("date", "Date", R.drawable.art_date),
    CatalogSymbol("tickets", "Ticket", R.drawable.art_tickets),
    CatalogSymbol("show", "Entertainment", R.drawable.art_show),

    CatalogSymbol("store", "Shopping bag", R.drawable.art_bag),
    CatalogSymbol("shop_repair", "Shopping & repairs", R.drawable.art_shop_repair),
    CatalogSymbol("repair", "Repairs", R.drawable.art_repair),
    CatalogSymbol("work", "Work", R.drawable.art_work),
    CatalogSymbol("computer", "Laptop", R.drawable.art_laptop),
    CatalogSymbol("education", "Education", R.drawable.art_book),

    CatalogSymbol("music", "Music", R.drawable.art_music),
    CatalogSymbol("travel", "Travel", R.drawable.art_trip),
    CatalogSymbol("insurance", "Insurance", R.drawable.art_shield),
    CatalogSymbol("wallet", "Wallet", R.drawable.art_wallet),
    CatalogSymbol("interest", "Interest", R.drawable.art_interest),
    CatalogSymbol("transfer", "Transfer", R.drawable.art_transfer),

    CatalogSymbol("bill", "Bill", R.drawable.art_bill),
    CatalogSymbol("subscription", "Subscription", R.drawable.art_subscription),
    CatalogSymbol("fee", "Transaction fee", R.drawable.art_fee),
    CatalogSymbol("receipt", "Notebook and pencil", R.drawable.art_receipt),
    CatalogSymbol("category", "Tags", R.drawable.art_tag),
    CatalogSymbol("notes", "Stacked notes", R.drawable.art_stack),
)

internal val catalogArt = catalogSymbols.associate { it.key to it.art }
