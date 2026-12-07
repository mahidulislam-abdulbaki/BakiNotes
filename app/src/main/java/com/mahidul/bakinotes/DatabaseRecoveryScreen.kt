package com.mahidul.bakinotes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** ডেটাবেস খুলতে না পারলে crash না করে এই পর্দা দেখায়। */
@Composable
fun DatabaseRecoveryScreen(detail: String, onReset: () -> Unit) {
    MaterialTheme(colorScheme = lightColorScheme()) {
        var confirm by remember { mutableStateOf(false) }
        Column(
            Modifier.fillMaxSize().padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("ডেটাবেস খোলা যাচ্ছে না", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text(
                "সম্ভাব্য কারণ: এই ডিভাইসের Keystore-এ এনক্রিপশন কী আর নেই (যেমন ডিভাইস বদলানো, ডেটা মোছা বা " +
                    "ব্যাকআপ থেকে ফেরানোর পর), অথবা database ফাইল ক্ষতিগ্রস্ত। এই অবস্থায় আগের নোট পুনরুদ্ধার করা যায় না।",
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            Text("বিস্তারিত: $detail", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            Button(onClick = { confirm = true }) { Text("সব মুছে নতুন করে শুরু করুন") }
        }
        if (confirm) AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("নিশ্চিত করুন") },
            text = { Text("এই ডিভাইসের সব নোট, কাজ, ইতিহাস ও ভল্ট স্থায়ীভাবে মুছে যাবে।") },
            confirmButton = { TextButton(onClick = onReset) { Text("মুছে ফেলুন") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("বাতিল") } }
        )
    }
}
