package com.growlock.radar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class MassingRecipe(
    val name: String,
    val baseSeedsPerTree: List<Pair<String, Int>>,
    val spliceSteps: List<String>
)

val popularRecipes = listOf(
    MassingRecipe(
        name = "Display Block",
        baseSeedsPerTree = listOf("Dirt Seed" to 2, "Rock Seed" to 2, "Lava Seed" to 2, "Cave Background Seed" to 1),
        spliceSteps = listOf(
            "1. Dirt + Cave BG = Wood Block",
            "2. Rock + Lava = Glass Pane",
            "3. Rock + Dirt = Grass -> dst. sampai Display Shelf",
            "4. Final: Glass Pane + Display Shelf = Display Block"
        )
    ),
    MassingRecipe(
        name = "Science Station",
        baseSeedsPerTree = listOf("Dirt Seed" to 3, "Rock Seed" to 4, "Lava Seed" to 3, "Cave Background Seed" to 2),
        spliceSteps = listOf(
            "1. Buat Toxic Waste Barrel (Barrel + Acid)",
            "2. Buat Military Radio (Steel Block + Copper)",
            "3. Final: Toxic Waste Barrel + Military Radio = Science Station"
        )
    ),
    MassingRecipe(
        name = "ATM Machine",
        baseSeedsPerTree = listOf("Dirt Seed" to 4, "Rock Seed" to 5, "Lava Seed" to 4, "Cave Background Seed" to 3),
        spliceSteps = listOf(
            "1. Buat Cash Register (Steel + Glass + Green Block)",
            "2. Buat Blue Block & Steel Block",
            "3. Final: Cash Register + Steel Block = ATM Machine"
        )
    ),
    MassingRecipe(
        name = "Pepper Tree (Farm)",
        baseSeedsPerTree = listOf("Pepper Seed" to 1),
        spliceSteps = listOf(
            "1. Tanam Pepper Seed (tumbuh ~1 hari 7 jam)",
            "2. Panen & break untuk dapat Gems + Seed ekstra (~8-10% profit seed)"
        )
    )
)

@Composable
fun MassingProfitScreen() {
    var mode by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { mode = 0 },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (mode == 0) Emerald else SurfaceDark,
                    contentColor = if (mode == 0) BgDark else TextMuted
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Eco, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("MASSING", fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = { mode = 1 },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (mode == 1) Cyan else SurfaceDark,
                    contentColor = if (mode == 1) BgDark else TextMuted
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.AttachMoney, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("PROFIT WL", fontWeight = FontWeight.Bold)
            }
        }

        if (mode == 0) MassingCalculatorSection() else ProfitCalculatorSection()
    }
}@Composable
fun MassingCalculatorSection() {
    var selectedRecipe by remember { mutableStateOf(popularRecipes[0]) }
    var targetTreesInput by remember { mutableStateOf("200") }
    val targetTrees = targetTreesInput.toIntOrNull()?.coerceAtLeast(1) ?: 1

    Text("PILIH TARGET MASSING", color = Emerald, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)

    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        popularRecipes.forEach { recipe ->
            FilterChip(
                selected = selectedRecipe.name == recipe.name,
                onClick = { selectedRecipe = recipe },
                label = { Text(recipe.name) }
            )
        }
    }

    OutlinedTextField(
        value = targetTreesInput,
        onValueChange = { if (it.all { c -> c.isDigit() }) targetTreesInput = it },
        label = { Text("Target Jumlah Tree / Seed") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, Emerald.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("ESTIMASI BAHAN DASAR (${targetTrees} TREE)", color = Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            selectedRecipe.baseSeedsPerTree.forEach { (seedName, qtyPerTree) ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(seedName, color = TextPrimary, fontSize = 13.sp)
                    Text("${qtyPerTree * targetTrees} seeds", color = Emerald, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                }
            }
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, SurfaceBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("ALUR SPLICE RINGKAS", color = Amber, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            selectedRecipe.spliceSteps.forEach { step -> Text(step, color = TextMuted, fontSize = 12.sp) }
        }
    }
}

@Composable
fun ProfitCalculatorSection() {
    var modalWlInput by remember { mutableStateOf("100") }
    var jumlahItemInput by remember { mutableStateOf("200") }
    var rateJualInput by remember { mutableStateOf("1") }

    val modalWl = modalWlInput.toDoubleOrNull() ?: 0.0
    val jumlahItem = jumlahItemInput.toDoubleOrNull() ?: 0.0
    val rateJual = rateJualInput.toDoubleOrNull()?.coerceAtLeast(0.01) ?: 1.0

    val totalJualWl = jumlahItem / rateJual
    val profitBersihWl = totalJualWl - modalWl
    val roiPercent = if (modalWl > 0) (profitBersihWl / modalWl) * 100.0 else 0.0
    val profitColor = if (profitBersihWl >= 0) Emerald else DangerRed

    Text("KALKULATOR MODAL & PROFIT (WL / DL / BGL)", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)

    OutlinedTextField(
        value = modalWlInput,
        onValueChange = { modalWlInput = it },
        label = { Text("Total Modal Beli Bahan (dalam WL)") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    OutlinedTextField(
        value = jumlahItemInput,
        onValueChange = { jumlahItemInput = it },
        label = { Text("Total Hasil Item / Seed Siap Jual") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    OutlinedTextField(
        value = rateJualInput,
        onValueChange = { rateJualInput = it },
        label = { Text("Rate Jual (Berapa Item per 1 WL? Contoh: 2)") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, profitColor.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("HASIL PERHITUNGAN", color = TextMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Estimasi Pendapatan:", color = TextPrimary, fontSize = 13.sp)
                Text("${String.format("%.1f", totalJualWl)} WL", color = Cyan, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Profit Bersih:", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("${if (profitBersihWl >= 0) "+" else ""}${String.format("%.1f", profitBersihWl)} WL", color = profitColor, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
            }
            Text("Setara: ${formatGrowtopiaCurrency(profitBersihWl)} | ROI: ${String.format("%.1f", roiPercent)}%", color = Amber, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
        }
    }
}

fun formatGrowtopiaCurrency(wlAmount: Double): String {
    val absWl = kotlin.math.abs(wlAmount).toInt()
    val bgl = absWl / 10000
    val dl = (absWl % 10000) / 100
    val wl = absWl % 100
    val sign = if (wlAmount < 0) "-" else ""
    return "$sign${bgl} BGL, ${dl} DL, ${wl} WL"
}
