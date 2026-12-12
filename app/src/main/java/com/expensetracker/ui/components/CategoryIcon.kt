package com.expensetracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** Every icon a category can use, keyed by the value stored in `categories.icon_key`. */
val CategoryIconOptions: List<Pair<String, ImageVector>> = listOf(
    "FOOD" to Icons.Filled.Restaurant,
    "GROCERIES" to Icons.Filled.ShoppingCart,
    "TRANSPORTATION" to Icons.Filled.DirectionsBus,
    "SHOPPING" to Icons.Filled.ShoppingBag,
    "BILLS" to Icons.Filled.ReceiptLong,
    "RENT" to Icons.Filled.Home,
    "ENTERTAINMENT" to Icons.Filled.Movie,
    "HEALTH" to Icons.Filled.MedicalServices,
    "INVESTMENT" to Icons.Filled.TrendingUp,
    "TRANSFER" to Icons.Filled.SwapHoriz,
    "INCOME" to Icons.Filled.AccountBalanceWallet,
    "UNCATEGORIZED" to Icons.Filled.HelpOutline,
    // Extra icons offered by the category themes editor.
    "COFFEE" to Icons.Filled.LocalCafe,
    "FUEL" to Icons.Filled.LocalGasStation,
    "TRAVEL" to Icons.Filled.Flight,
    "EDUCATION" to Icons.Filled.School,
    "FITNESS" to Icons.Filled.FitnessCenter,
    "PETS" to Icons.Filled.Pets,
    "GIFT" to Icons.Filled.CardGiftcard,
    "PHONE" to Icons.Filled.PhoneAndroid,
    "KIDS" to Icons.Filled.ChildCare,
    "BEAUTY" to Icons.Filled.Spa,
    "SAVINGS" to Icons.Filled.Savings,
    "WORK" to Icons.Filled.Work,
)

/** Colours offered by the category themes editor (all valid #RRGGBB). */
val CategoryColorOptions: List<String> = listOf(
    "#E8590C", "#2B8A3E", "#0CA678", "#E64980", "#F08C00", "#1971C2",
    "#7048E8", "#C2255C", "#1098AD", "#868E96", "#2F9E44", "#ADB5BD",
    "#1B8A6B", "#D6336C", "#5F3DC4", "#364FC7", "#0B7285", "#E03131",
)

private val iconsByKey: Map<String, ImageVector> = CategoryIconOptions.toMap()

fun categoryIconFor(iconKey: String?): ImageVector =
    iconsByKey[iconKey] ?: Icons.Filled.HelpOutline

private fun iconFor(iconKey: String?): ImageVector = categoryIconFor(iconKey)

private fun parseColor(hex: String?, fallback: Color): Color =
    runCatching {
        Color(android.graphics.Color.parseColor(hex ?: ""))
    }.getOrDefault(fallback)

@Composable
fun CategoryIcon(
    iconKey: String?,
    colorHex: String?,
    modifier: Modifier = Modifier,
) {
    val baseColor = parseColor(colorHex, Color(0xFF1B8A6B))
    val backgroundColor = baseColor.copy(alpha = 0.12f)
    
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(backgroundColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = iconFor(iconKey),
            contentDescription = null,
            tint = baseColor,
            modifier = Modifier.size(22.dp),
        )
    }
}

