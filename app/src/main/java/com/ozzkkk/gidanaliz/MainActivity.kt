package com.ozzkkk.gidanaliz

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { GidAnalizApp() }
    }
}

@Composable
private fun GidAnalizApp() {
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("GıdAnaliz", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
                Text("Ürünleri tanı, içeriklerini anla.", modifier = Modifier.padding(top = 8.dp))
                Button(onClick = { /* Barkod tarama ekranı sonraki aşamada eklenecek. */ }, modifier = Modifier.padding(top = 24.dp)) {
                    Text("Barkod Tara")
                }
                Text("İlk kurulum • 0.1.0", modifier = Modifier.padding(top = 20.dp), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
