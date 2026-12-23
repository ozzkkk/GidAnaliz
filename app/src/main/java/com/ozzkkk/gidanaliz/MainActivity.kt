package com.ozzkkk.gidanaliz

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.ozzkkk.gidanaliz.data.local.FavoriteWithProduct
import com.ozzkkk.gidanaliz.data.local.FoodProductEntity
import com.ozzkkk.gidanaliz.data.local.GidAnalizDatabase
import com.ozzkkk.gidanaliz.data.local.ManualProductInput
import com.ozzkkk.gidanaliz.data.local.ScanHistoryWithProduct
import com.ozzkkk.gidanaliz.data.local.toLookupResult
import com.ozzkkk.gidanaliz.ingredients.IngredientCompositionText
import com.ozzkkk.gidanaliz.nutrition.NutritionAnalyzer
import com.ozzkkk.gidanaliz.nutrition.PackageNutritionText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

private val Green = Color(0xFF237A4B)
private val PaleGreen = Color(0xFFF4FAF5)

private enum class LocalDataPage { HOME, HISTORY, FAVORITES, MANUAL_ENTRY }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { GidAnalizApp() }
    }
}

@Composable
private fun GidAnalizApp() {
    val context = LocalContext.current
    val database = remember(context) { GidAnalizDatabase.getInstance(context) }
    val repository = remember(database) { ProductRepository(database.productDao()) }
    val coroutineScope = rememberCoroutineScope()

    var showScanner by remember { mutableStateOf(false) }
    var cameraGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDenied by remember { mutableStateOf(false) }
    var scannedValue by remember { mutableStateOf<String?>(null) }
    var lookupResult by remember { mutableStateOf<ProductLookupResult?>(null) }
    var isSearching by remember { mutableStateOf(false) }
    var isFavorite by remember { mutableStateOf(false) }
    var isSavingManualProduct by remember { mutableStateOf(false) }
    var manualProductError by remember { mutableStateOf<String?>(null) }
    var activePage by remember { mutableStateOf(LocalDataPage.HOME) }
    var isLoadingLocalData by remember { mutableStateOf(false) }
    var localDataError by remember { mutableStateOf<String?>(null) }
    var recentHistory by remember { mutableStateOf<List<ScanHistoryWithProduct>>(emptyList()) }
    var favorites by remember { mutableStateOf<List<FavoriteWithProduct>>(emptyList()) }

    LaunchedEffect(scannedValue) {
        val barcode = scannedValue ?: return@LaunchedEffect
        isSearching = true
        lookupResult = null
        try {
            lookupResult = repository.findByBarcode(barcode)
        } finally {
            isSearching = false
        }
    }

    LaunchedEffect(lookupResult?.barcode, lookupResult?.status) {
        val result = lookupResult
        isFavorite = if (
            result != null &&
            result.status == ProductLookupStatus.FOUND &&
            result.category == ProductCategory.FOOD
        ) {
            try {
                repository.isFavorite(result.barcode)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GidAnalizUI", "Could not read favorite state", e)
                false
            }
        } else {
            false
        }
    }

    LaunchedEffect(activePage) {
        if (activePage == LocalDataPage.HOME || activePage == LocalDataPage.MANUAL_ENTRY) {
            return@LaunchedEffect
        }
        isLoadingLocalData = true
        localDataError = null
        try {
            when (activePage) {
                LocalDataPage.HISTORY -> recentHistory = repository.getRecentHistory()
                LocalDataPage.FAVORITES -> favorites = repository.getFavorites()
                LocalDataPage.HOME, LocalDataPage.MANUAL_ENTRY -> Unit
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("GidAnalizUI", "Could not load local product data", e)
            localDataError = "Yerel ürün verileri yüklenemedi."
        } finally {
            isLoadingLocalData = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        cameraGranted = granted
        permissionDenied = !granted
        if (granted) showScanner = true
    }

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Green,
            onPrimary = Color.White,
            background = PaleGreen,
            surface = Color.White,
            secondary = Color(0xFF5C8D69)
        )
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            when {
                showScanner && cameraGranted -> {
                    BarcodeScannerScreen(
                        onBack = { showScanner = false },
                        onCodeScanned = { value ->
                            scannedValue = value
                            showScanner = false
                            activePage = LocalDataPage.HOME
                        }
                    )
                }
                activePage == LocalDataPage.HISTORY -> {
                    HistoryScreen(
                        history = recentHistory,
                        isLoading = isLoadingLocalData,
                        errorMessage = localDataError,
                        onBack = { activePage = LocalDataPage.HOME },
                        onSelectProduct = { product ->
                            lookupResult = product.toLookupResult()
                            activePage = LocalDataPage.HOME
                        }
                    )
                }
                activePage == LocalDataPage.FAVORITES -> {
                    FavoritesScreen(
                        favorites = favorites,
                        isLoading = isLoadingLocalData,
                        errorMessage = localDataError,
                        onBack = { activePage = LocalDataPage.HOME },
                        onSelectProduct = { product ->
                            lookupResult = product.toLookupResult()
                            activePage = LocalDataPage.HOME
                        },
                        onRemoveFavorite = { barcode ->
                            coroutineScope.launch {
                                try {
                                    repository.removeFavorite(barcode)
                                    favorites = repository.getFavorites()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Log.e("GidAnalizUI", "Could not remove favorite", e)
                                    localDataError = "Favori kaldırılamadı."
                                }
                            }
                        }
                    )
                }
                activePage == LocalDataPage.MANUAL_ENTRY -> {
                    val manualBarcode = lookupResult
                        ?.takeIf { it.status == ProductLookupStatus.NOT_FOUND }
                        ?.barcode
                    if (manualBarcode == null) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text("Manuel ürün ekleme yalnızca bulunamayan barkodlar için kullanılabilir.")
                            Button(
                                onClick = { activePage = LocalDataPage.HOME },
                                modifier = Modifier.padding(top = 12.dp)
                            ) { Text("Geri") }
                        }
                    } else {
                        ManualProductEntryScreen(
                            barcode = manualBarcode,
                            isSaving = isSavingManualProduct,
                            errorMessage = manualProductError,
                            onBack = {
                                manualProductError = null
                                activePage = LocalDataPage.HOME
                            },
                            onSave = { input ->
                                manualProductError = null
                                isSavingManualProduct = true
                                coroutineScope.launch {
                                    try {
                                        lookupResult = repository.saveManualProduct(manualBarcode, input)
                                        isFavorite = false
                                        activePage = LocalDataPage.HOME
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        Log.e("GidAnalizUI", "Could not save manual product", e)
                                        manualProductError = e.message ?: "Ürün bu cihaza kaydedilemedi."
                                    } finally {
                                        isSavingManualProduct = false
                                    }
                                }
                            }
                        )
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            "GıdAnaliz",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text("Ürünleri tanı, içeriklerini anla.", modifier = Modifier.padding(top = 8.dp))
                        Button(
                            onClick = {
                                scannedValue = null
                                lookupResult = null
                                if (cameraGranted) showScanner = true
                                else permissionLauncher.launch(Manifest.permission.CAMERA)
                            },
                            modifier = Modifier.padding(top = 24.dp)
                        ) {
                            Text("Barkod Tara")
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = { activePage = LocalDataPage.HISTORY },
                                modifier = Modifier.weight(1f)
                            ) { Text("Geçmiş") }
                            OutlinedButton(
                                onClick = { activePage = LocalDataPage.FAVORITES },
                                modifier = Modifier.weight(1f)
                            ) { Text("Favoriler") }
                        }
                        if (permissionDenied) {
                            Text(
                                "Barkod taramak için kamera izni gereklidir. İzni telefon ayarlarından açabilirsin.",
                                modifier = Modifier.padding(top = 12.dp),
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        if (isSearching) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(top = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CircularProgressIndicator(color = Green)
                                Text("Barkod aranıyor…", modifier = Modifier.padding(top = 12.dp))
                            }
                        }

                        lookupResult?.let { result ->
                            ProductResultCard(
                                result = result,
                                isFavorite = isFavorite,
                                onAddManualProduct = {
                                    manualProductError = null
                                    activePage = LocalDataPage.MANUAL_ENTRY
                                },
                                onToggleFavorite = {
                                    coroutineScope.launch {
                                        try {
                                            isFavorite = repository.toggleFavorite(result.barcode)
                                            localDataError = null
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            Log.e("GidAnalizUI", "Could not update favorite", e)
                                            localDataError = "Favori durumu kaydedilemedi."
                                        }
                                    }
                                }
                            )
                        }
                        localDataError?.let { error ->
                            Text(
                                error,
                                modifier = Modifier.padding(top = 8.dp),
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        Text(
                            "İlk kurulum • 0.6.2",
                            modifier = Modifier.padding(top = 20.dp),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryScreen(
    history: List<ScanHistoryWithProduct>,
    isLoading: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onSelectProduct: (FoodProductEntity) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Top
    ) {
        Button(onClick = onBack) { Text("Geri") }
        Text("Tarama geçmişi", modifier = Modifier.padding(top = 16.dp), style = MaterialTheme.typography.headlineSmall)
        Text(
            "Geçmişte yalnızca doğrulanmış gıda ürünleri yer alır.",
            modifier = Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.bodySmall
        )
        if (isLoading) CircularProgressIndicator(modifier = Modifier.padding(top = 16.dp), color = Green)
        errorMessage?.let { Text(it, modifier = Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.error) }
        if (!isLoading && errorMessage == null && history.isEmpty()) {
            Text("Henüz doğrulanmış bir gıda ürünü taranmadı.", modifier = Modifier.padding(top = 18.dp))
        }
        history.forEach { entry ->
            val product = entry.product
            OutlinedButton(
                onClick = { onSelectProduct(product) },
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        product.productName?.takeIf { it.isNotBlank() } ?: "Ürün adı belirtilmemiş",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        listOfNotNull(product.brands?.takeIf { it.isNotBlank() }, product.barcode).joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "Tarandı: ${formatLocalDate(entry.scan.scannedAtEpochMs)}",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

@Composable
private fun FavoritesScreen(
    favorites: List<FavoriteWithProduct>,
    isLoading: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onSelectProduct: (FoodProductEntity) -> Unit,
    onRemoveFavorite: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Top
    ) {
        Button(onClick = onBack) { Text("Geri") }
        Text("Favoriler", modifier = Modifier.padding(top = 16.dp), style = MaterialTheme.typography.headlineSmall)
        Text(
            "Favoriler bu cihazda saklanır; burada yalnızca gıda ürünleri gösterilir.",
            modifier = Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.bodySmall
        )
        if (isLoading) CircularProgressIndicator(modifier = Modifier.padding(top = 16.dp), color = Green)
        errorMessage?.let { Text(it, modifier = Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.error) }
        if (!isLoading && errorMessage == null && favorites.isEmpty()) {
            Text("Henüz favori gıda ürünü yok.", modifier = Modifier.padding(top = 18.dp))
        }
        favorites.forEach { favorite ->
            val product = favorite.product
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                    .background(Color.White, RoundedCornerShape(14.dp)).padding(12.dp)
            ) {
                OutlinedButton(
                    onClick = { onSelectProduct(product) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            product.productName?.takeIf { it.isNotBlank() } ?: "Ürün adı belirtilmemiş",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            listOfNotNull(product.brands?.takeIf { it.isNotBlank() }, product.barcode).joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "Eklendi: ${formatLocalDate(favorite.favorite.addedAtEpochMs)}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                TextButton(
                    onClick = { onRemoveFavorite(product.barcode) },
                    modifier = Modifier.align(Alignment.End)
                ) { Text("Favorilerden çıkar") }
            }
        }
    }
}

private fun formatLocalDate(epochMillis: Long): String =
    SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("tr", "TR")).format(Date(epochMillis))

@Composable
private fun ProductResultCard(
    result: ProductLookupResult,
    isFavorite: Boolean,
    onAddManualProduct: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val product = result.product
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 28.dp)
            .background(Color.White, RoundedCornerShape(16.dp)).padding(18.dp)
    ) {
        Text(
            if (result.status == ProductLookupStatus.MANUAL_FOUND) "Manuel ürün kaydı" else "Ürün sorgulama sonucu",
            style = MaterialTheme.typography.titleLarge
        )
        Text("Barkod: ${result.barcode}", modifier = Modifier.padding(top = 8.dp))
        Text("Kaynak: ${result.source}", style = MaterialTheme.typography.bodySmall)
        if (result.status == ProductLookupStatus.MANUAL_FOUND) {
            Text(
                "Kullanıcı girişi · doğrulanmamış",
                modifier = Modifier.padding(top = 6.dp),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.titleSmall
            )
        }
        result.message?.takeIf { product != null }?.let {
            Text(it, modifier = Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall)
        }
        Spacer(modifier = Modifier.height(12.dp))

        if (product == null) {
            if (result.status == ProductLookupStatus.UNSUPPORTED_PRODUCT) {
                val title = if (result.category == ProductCategory.UNKNOWN) {
                    "Ürün türü doğrulanamadı"
                } else {
                    "Gıda dışı ürün"
                }
                Text(title, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleMedium)
                Text(
                    result.message ?: "Yalnızca gıda ürünleri gösterilir. Lütfen bir gıda ürünü barkodu tarayın.",
                    modifier = Modifier.padding(top = 6.dp)
                )
                Text(
                    "Ürün adı ve diğer ürün bilgileri gösterilmedi.",
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall
                )
                return@Column
            }

            val title = when (result.status) {
                ProductLookupStatus.NOT_FOUND -> "Henüz katalogda olmayabilir"
                ProductLookupStatus.INVALID_BARCODE -> "Barkod geçersiz"
                ProductLookupStatus.NETWORK_ERROR -> "Bağlantı kurulamadı"
                ProductLookupStatus.SERVICE_UNAVAILABLE -> "Veri kaynağı geçici olarak kullanılamıyor"
                ProductLookupStatus.SOURCE_ERROR -> "Sorgu tamamlanamadı"
                ProductLookupStatus.FOUND,
                ProductLookupStatus.MANUAL_FOUND,
                ProductLookupStatus.UNSUPPORTED_PRODUCT -> "Ürün verisi alınamadı"
            }
            Text(title, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleMedium)
            Text(
                result.message ?: "Ürün verisi doğrulanamadı.",
                modifier = Modifier.padding(top = 6.dp)
            )
            Text(
                if (result.status == ProductLookupStatus.NOT_FOUND) {
                    "Benzer isimli başka bir ürün gösterilmedi."
                } else {
                    "Sorgu doğrulanamadığı için yanlış eşleşmeyi önlemek amacıyla ürün gösterilmedi."
                },
                modifier = Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall
            )
            if (result.status == ProductLookupStatus.NOT_FOUND) {
                OutlinedButton(
                    onClick = onAddManualProduct,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                ) {
                    Text("Ürünü manuel ekle")
                }
            }
            return@Column
        }

        // Savunma katmanı: kaynak/depoda bir hata olsa bile gıda dışı ürün detaylarını çizme.
        if (result.category != ProductCategory.FOOD) {
            val message = when (result.category) {
                ProductCategory.BEAUTY -> "Bu barkod kozmetik veya kişisel bakım ürününe ait. Lütfen bir gıda ürünü barkodu tarayın."
                ProductCategory.PET_FOOD -> "Bu barkod evcil hayvan ürününe ait. Lütfen bir gıda ürünü barkodu tarayın."
                ProductCategory.OTHER -> "Bu barkod gıda dışı bir ürüne ait. Lütfen bir gıda ürünü barkodu tarayın."
                ProductCategory.UNKNOWN -> "Ürünün gıda olduğu doğrulanamadı. Lütfen bir gıda ürünü barkodu tarayın."
                ProductCategory.FOOD -> ""
            }
            Text(
                if (result.category == ProductCategory.UNKNOWN) "Ürün türü doğrulanamadı" else "Gıda dışı ürün",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.titleMedium
            )
            Text(message, modifier = Modifier.padding(top = 6.dp))
            Text(
                "Ürün adı ve diğer ürün bilgileri gösterilmedi.",
                modifier = Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall
            )
            return@Column
        }

        Text(
            product.productName?.takeIf { it.isNotBlank() } ?: if (
                result.status == ProductLookupStatus.MANUAL_FOUND
            ) "Ürün adı girilmemiş" else "Ürün adı veri kaynağında belirtilmemiş",
            style = MaterialTheme.typography.titleMedium
        )
        product.brands?.takeIf { it.isNotBlank() }?.let {
            Text("Marka: $it", modifier = Modifier.padding(top = 5.dp))
        }
        product.quantity?.takeIf { it.isNotBlank() }?.let {
            Text("Miktar: $it", modifier = Modifier.padding(top = 3.dp))
        }
        Text(
            "Kategori: " + if (result.status == ProductLookupStatus.MANUAL_FOUND) {
                "Gıda (kullanıcı beyanı)"
            } else {
                result.category.displayName
            },
            modifier = Modifier.padding(top = 12.dp),
            color = Green,
            style = MaterialTheme.typography.titleSmall
        )

        Text(
            if (result.status == ProductLookupStatus.MANUAL_FOUND) {
                "Ürün gıda olarak kullanıcı tarafından beyan edildi. Aşağıdaki bilgiler kullanıcı girişidir; Open Food Facts veya ortak katalog tarafından doğrulanmamıştır. Eksik bilgiler sıfır kabul edilmez."
            } else {
                "Gıda ürünü olarak sınıflandırıldı. İçerik ve besin değerlendirmesi için mevcut veri alanları aşağıda gösterilir; eksik bilgiler sıfır kabul edilmez."
            },
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall
        )
        product.ingredientsText?.takeIf { it.isNotBlank() }?.let {
            Text("İçindekiler", modifier = Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall)
            Text(it, modifier = Modifier.padding(top = 4.dp))
        } ?: Text(
            if (result.status == ProductLookupStatus.MANUAL_FOUND) {
                "Kullanıcı içindekiler bilgisini girmedi."
            } else {
                "İçindekiler bilgisi bulunmuyor."
            },
            modifier = Modifier.padding(top = 10.dp)
        )
        IngredientCompositionText(
            ingredientsText = product.ingredientsText,
            isUserEntered = result.status == ProductLookupStatus.MANUAL_FOUND,
            packageQuantity = product.quantity,
            ingredientEstimates = product.ingredients
        )
        product.allergens?.takeIf { it.isNotBlank() }?.let {
            Text("Alerjen bilgisi: $it", modifier = Modifier.padding(top = 8.dp))
        } ?: Text("Alerjen bilgisi belirtilmemiş; bu, alerjen yok demek değildir.", modifier = Modifier.padding(top = 8.dp))
        val nutrition = NutritionAnalyzer.analyze(product.nutriments)
        Text(
            "Besin değerleri ve yetişkin referans karşılaştırması",
            modifier = Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.titleSmall
        )
        nutrition.nutrients.forEach { assessment ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(assessment.id.label, modifier = Modifier.weight(1f))
                Text(
                    assessment.amountPer100?.let {
                        "${formatNutrientValue(it)} ${assessment.id.unit}"
                    } ?: "Belirtilmemiş",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (assessment.amountPer100 == null) {
                Text(
                    if (result.status == ProductLookupStatus.MANUAL_FOUND) {
                        "Kullanıcı girişinde belirtilmemiş veya geçersiz; 0 kabul edilmedi."
                    } else {
                        "Kaynakta belirtilmemiş veya geçersiz; 0 kabul edilmedi."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                assessment.referenceIntakePercent?.let { percent ->
                    assessment.basis?.let { basis ->
                        Text(
                            "${basis.label} için yetişkin referans alımının yaklaşık %$percent’i",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        Text(
            nutrition.referenceNote,
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall
        )
        PackageNutritionText(analysis = nutrition, packageQuantity = product.quantity)
        Text(
            if (result.status == ProductLookupStatus.MANUAL_FOUND) {
                "Not: Bu kayıt yalnızca bu cihazda saklanır; girilen bilgiler kaynağa göre doğrulanmamıştır."
            } else {
                "Not: Ürün verileri topluluk katkılı kaynaktan gelir; eksik veya güncel olmayan alanlar olabilir."
            },
            modifier = Modifier.padding(top = 14.dp),
            style = MaterialTheme.typography.bodySmall
        )
        if (result.status == ProductLookupStatus.FOUND) {
            Button(
                onClick = onToggleFavorite,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            ) {
                Text(if (isFavorite) "Favorilerden çıkar" else "Favorilere ekle")
            }
        }
    }
}

private fun formatNutrientValue(value: Double): String {
    val symbols = DecimalFormatSymbols.getInstance(Locale("tr", "TR"))
    return DecimalFormat("0.##", symbols).format(value)
}

@Composable
private fun BarcodeScannerScreen(
    onBack: () -> Unit,
    onCodeScanned: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnCodeScanned by rememberUpdatedState(onCodeScanned)
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val handled = remember { AtomicBoolean(false) }
    val scanner: BarcodeScanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        BarcodeScanning.getClient(options)
    }

    DisposableEffect(lifecycleOwner, previewView) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        var cameraProvider: ProcessCameraProvider? = null
        var disposed = false

        cameraProviderFuture.addListener({
            if (!disposed) {
                cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                    val mediaImage = imageProxy.image
                    if (mediaImage == null || handled.get()) {
                        imageProxy.close()
                    } else {
                        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                        scanner.process(inputImage)
                            .addOnSuccessListener { barcodes ->
                                val value = barcodes.firstNotNullOfOrNull { it.rawValue }
                                if (!value.isNullOrBlank() && handled.compareAndSet(false, true)) {
                                    latestOnCodeScanned(value)
                                }
                            }
                            .addOnCompleteListener { imageProxy.close() }
                    }
                }

                try {
                    cameraProvider?.unbindAll()
                    cameraProvider?.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis
                    )
                } catch (_: Exception) {
                    // Kamera bağlama hatası: kullanıcı geri dönüp tekrar deneyebilir.
                }
            }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            disposed = true
            cameraProvider?.unbindAll()
            scanner.close()
            cameraExecutor.shutdown()
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Row(
            modifier = Modifier.fillMaxWidth().background(Color(0xFF17251C)).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(onClick = onBack) { Text("Geri") }
            Text(
                "Barkod / QR Tara",
                modifier = Modifier.padding(start = 16.dp),
                color = Color.White,
                style = MaterialTheme.typography.titleLarge
            )
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
            Box(
                modifier = Modifier.align(Alignment.Center).fillMaxWidth(0.78f)
                    .height(150.dp).background(Color.Transparent)
            )
            Text(
                "Ürün barkodunu çerçevenin içine yerleştir.",
                modifier = Modifier.align(Alignment.BottomCenter).padding(20.dp),
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}
