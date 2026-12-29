package com.leandromeda.rumo.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.LocalBar
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.leandromeda.rumo.domain.model.ExpenseCategory

fun ExpenseCategory.icon(): ImageVector = when (this) {
    ExpenseCategory.FOOD -> Icons.Rounded.Restaurant
    ExpenseCategory.DRINKS -> Icons.Rounded.LocalBar
    ExpenseCategory.LODGING -> Icons.Rounded.Hotel
    ExpenseCategory.TRANSPORT -> Icons.Rounded.DirectionsCar
    ExpenseCategory.FUEL -> Icons.Rounded.LocalGasStation
    ExpenseCategory.ACTIVITIES -> Icons.Rounded.Explore
    ExpenseCategory.ENTERTAINMENT -> Icons.Rounded.Celebration
    ExpenseCategory.GROCERIES -> Icons.Rounded.ShoppingCart
    ExpenseCategory.SHOPPING -> Icons.Rounded.ShoppingBag
    ExpenseCategory.OTHER -> Icons.AutoMirrored.Rounded.ReceiptLong
}

fun ExpenseCategory.tintColor(): Color = when (this) {
    ExpenseCategory.FOOD -> Color(0xFFB85D3B)
    ExpenseCategory.DRINKS -> Color(0xFF0E7C9E)
    ExpenseCategory.LODGING -> Color(0xFF3A5F7D)
    ExpenseCategory.TRANSPORT -> Color(0xFF2A7268)
    ExpenseCategory.FUEL -> Color(0xFF9C7228)
    ExpenseCategory.ACTIVITIES -> Color(0xFF2D7A56)
    ExpenseCategory.ENTERTAINMENT -> Color(0xFFB5486A)
    ExpenseCategory.GROCERIES -> Color(0xFF5D703B)
    ExpenseCategory.SHOPPING -> Color(0xFF7B4E7D)
    ExpenseCategory.OTHER -> Color(0xFF5E6866)
}
