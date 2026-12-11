package com.luwaklieuk.tunnel.ui.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.notifications.AppNotification
import com.luwaklieuk.tunnel.core.notifications.NotificationStore
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Daftar notifikasi di dalam aplikasi (bukan notifikasi sistem).
 * Dibuka dari ikon Bell di header Home. Saat layar dibuka,
 * semua notifikasi langsung ditandai sudah dibaca — badge di
 * Bell hilang saat kembali ke Home.
 */
@Composable
fun NotificationsScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val notifications by NotificationStore.notifications.collectAsState()

    LaunchedEffect(Unit) {
        NotificationStore.markAllRead()
    }

    Column(modifier = modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBackClick) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = LuwakTokens.White)
            }
            Text("Notifikasi", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = LuwakTokens.White)
        }
        if (notifications.isEmpty()) {
            Text(
                "Belum ada notifikasi",
                color = LuwakTokens.Muted,
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        } else {
            Text(
                "${notifications.size} notifikasi",
                color = LuwakTokens.Muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Key = index: dua notifikasi bisa lahir dalam
                // milidetik yang sama, jadi timestamp bukan key unik.
                // Baris stateless, jadi key index aman.
                itemsIndexed(notifications, key = { index, _ -> index }) { _, item ->
                    NotificationRow(item)
                }
            }
        }
    }
}

@Composable
private fun NotificationRow(item: AppNotification) {
    // SimpleDateFormat per panggilan (bukan static) — tidak
    // thread-safe kalau dipakai bersamaan.
    val timeText = remember(item.timestampMillis) {
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
            .format(Date(item.timestampMillis))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(item.title, color = LuwakTokens.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(item.message, color = LuwakTokens.White, fontSize = 13.sp)
        Text(timeText, color = LuwakTokens.Muted, fontSize = 12.sp)
    }
}
