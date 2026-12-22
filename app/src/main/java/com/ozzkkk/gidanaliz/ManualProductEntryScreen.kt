package com.ozzkkk.gidanaliz

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.ozzkkk.gidanaliz.data.local.ManualProductInput
import com.ozzkkk.gidanaliz.nutrition.NutrientBasis
import com.ozzkkk.gidanaliz.nutrition.NutrientId

private data class ManualNutrientField(
    val id: NutrientId,
    val key: String
)

private val manualNutrientFields = listOf(
    ManualNutrientField(NutrientId.ENERGY, "energy-kcal"),
    ManualNutrientField(NutrientId.FAT, "fat"),
    ManualNutrientField(NutrientId.SATURATED_FAT, "saturated-fat"),
    ManualNutrientField(NutrientId.CARBOHYDRATES, "carbohydrates"),
    ManualNutrientField(NutrientId.SUGARS, "sugars"),
    ManualNutrientField(NutrientId.PROTEIN, "proteins"),
    ManualNutrientField(NutrientId.SALT, "salt")
)

@Composable
internal fun ManualProductEntryScreen(
    barcode: String,
    isSaving: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onSave: (ManualProductInput) -> Unit
) {
    var productName by remember(barcode) { mutableStateOf("") }
    var brand by remember(barcode) { mutableStateOf("") }
    var quantity by remember(barcode) { mutableStateOf("") }
    var ingredients by remember(barcode) { mutableStateOf("") }
    var allergens by remember(barcode) { mutableStateOf("") }
    var nutrientInputs by remember(barcode) {
        mutableStateOf(manualNutrientFields.associate { it.id to "" })
    }
    var nutrientBasis by remember(barcode) { mutableStateOf(NutrientBasis.PER_100G) }
    var foodAttested by remember(barcode) { mutableStateOf(false) }

    val invalidNutrient = manualNutrientFields.any { field ->
        val raw = nutrientInputs[field.id].orEmpty()
        raw.isNotBlank() && parseManualNutrient(raw, field.id) == null
    }
    val canSave = productName.isNotBlank() && foodAttested && !invalidNutrient && !isSaving

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Top
    ) {
        OutlinedButton(onClick = onBack, enabled = !isSaving) { Text("Geri") }
        Text(
            "Ürünü bu cihaza manuel ekle",
            modifier = Modifier.padding(top = 16.dp),
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            "Barkod: $barcode",
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            "Open Food Facts'te kayıt bulunamadı. Etiketten okuyabildiğin bilgileri girebilirsin; bilinmeyen alanları boş bırak.",
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            "Bu kayıt cihazdaki yerel veritabanına yazılır. Open Food Facts'e veya ortak kataloğa gönderilmez; girilen bilgiler kaynak tarafından doğrulanmış değildir.",
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
            value = productName,
            onValueChange = { productName = it },
            label = { Text("Ürün adı *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
        )
        OutlinedTextField(
            value = brand,
            onValueChange = { brand = it },
            label = { Text("Marka (isteğe bağlı)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )
        OutlinedTextField(
            value = quantity,
            onValueChange = { quantity = it },
            label = { Text("Net miktar (isteğe bağlı)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )
        OutlinedTextField(
            value = ingredients,
            onValueChange = { ingredients = it },
            label = { Text("İçindekiler (isteğe bağlı)") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )
        OutlinedTextField(
            value = allergens,
            onValueChange = { allergens = it },
            label = { Text("Alerjen bilgisi (isteğe bağlı)") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )

        Text(
            "Besin değerleri (isteğe bağlı)",
            modifier = Modifier.padding(top = 18.dp),
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            "Etiketteki ölçü temelini seç. Değerleri yazmazsan bilinmiyor kalır; 0 olarak varsayılmaz.",
            modifier = Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NutrientBasis.values().forEach { option ->
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = nutrientBasis == option,
                        onClick = { nutrientBasis = option }
                    )
                    Text(option.label, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        manualNutrientFields.forEach { field ->
            val value = nutrientInputs[field.id].orEmpty()
            OutlinedTextField(
                value = value,
                onValueChange = { updated ->
                    nutrientInputs = nutrientInputs + (field.id to updated)
                },
                label = { Text("${field.id.label} (${field.id.unit})") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            )
        }
        if (invalidNutrient) {
            Text(
                "Besin değerleri sayı olmalı ve 100 g/ml başına makul sınırları aşmamalı. Bilinmeyen alanları boş bırak.",
                modifier = Modifier.padding(top = 6.dp),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = foodAttested, onCheckedChange = { foodAttested = it })
            Text(
                "Ambalajı kontrol ettim; bu ürün gıdadır.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        errorMessage?.let {
            Text(
                it,
                modifier = Modifier.padding(top = 6.dp),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Button(
            onClick = {
                val nutriments = buildMap<String, Any?> {
                    manualNutrientFields.forEach { field ->
                        val value = parseManualNutrient(nutrientInputs[field.id].orEmpty(), field.id)
                        if (value != null) {
                            put("${field.key}_${nutrientBasis.keySuffix}", value)
                        }
                    }
                }.takeIf { it.isNotEmpty() }
                onSave(
                    ManualProductInput(
                        barcode = barcode,
                        productName = productName.trim(),
                        brands = brand.trim().takeIf { it.isNotEmpty() },
                        quantity = quantity.trim().takeIf { it.isNotEmpty() },
                        ingredientsText = ingredients.trim().takeIf { it.isNotEmpty() },
                        allergens = allergens.trim().takeIf { it.isNotEmpty() },
                        nutriments = nutriments,
                        foodAttested = foodAttested
                    )
                )
            },
            enabled = canSave,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
        ) {
            Text(if (isSaving) "Kaydediliyor…" else "Bu cihaza kaydet")
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

private fun parseManualNutrient(input: String, id: NutrientId): Double? {
    if (input.isBlank()) return null
    val value = input.trim().replace(',', '.').toDoubleOrNull() ?: return null
    val maximum = if (id == NutrientId.ENERGY) 1_000.0 else 100.0
    return value.takeIf { it.isFinite() && it >= 0.0 && it <= maximum }
}
