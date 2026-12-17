package com.amz.messenger

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun StickerPickerDialog(onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    val packs = linkedMapOf(
        "احساسات" to listOf("😀","😂","🥰","😍","😎","🤔","😭","😡","🥳","😴","🤗","😇"),
        "واکنش‌ها" to listOf("👍","👎","👏","🙏","🤝","💪","👌","✌️","🫶","❤️","💔","💯"),
        "مناسبت‌ها" to listOf("🎉","🎂","🎁","🎄","🎃","💐","🌹","🔥","⭐","🏆","🎈","🍀")
    )
    var selectedPack by remember { mutableStateOf("احساسات") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("استیکرهای Rozhinagram") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    packs.keys.forEach { pack ->
                        FilterChip(selectedPack == pack, { selectedPack = pack }, label = { Text(pack) })
                    }
                }
                LazyVerticalGrid(columns = GridCells.Fixed(4), modifier = Modifier.height(230.dp)) {
                    items(packs[selectedPack].orEmpty()) { sticker ->
                        Text(sticker, modifier = Modifier.fillMaxWidth().clickable { onSelect(sticker) }.padding(12.dp), style = MaterialTheme.typography.headlineMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } }
    )
}
