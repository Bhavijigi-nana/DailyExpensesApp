package com.example.dailyexpenses

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.dailyexpenses.viewmodel.MonthViewModel
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val monthNameFmt = DateTimeFormatter.ofPattern("MMMM yyyy")

/**
 * Spending per month: a line chart plus the same numbers as a list. Tapping a month opens it on the Month tab.
 * Shares the Month tab's ViewModel (same activity), so [onOpenMonth] only has to switch tabs.
 */
@Composable
fun TrendsScreen(onOpenMonth: () -> Unit, vm: MonthViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val points = state.monthTotals
    val open: (YearMonth) -> Unit = { vm.showMonth(it); onOpenMonth() }

    // A line needs at least two months to say anything
    if (points.size < 2) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ShowChart, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(64.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text("No trend yet", style = MaterialTheme.typography.titleMedium)
            Text(
                "Log expenses in at least two months to see how your spending changes.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Card(Modifier.fillMaxWidth().padding(16.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Spending by month", style = MaterialTheme.typography.labelLarge)
                    Text(
                        "${formatMoney(points.sumOf { it.second } / points.size, state.currency)}/month on average",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    MonthlyChart(points, state.month, state.currency, open)
                    Text(
                        "Tap a point or a month below to open it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        items(points.reversed(), key = { it.first.toString() }) { (m, total) ->
            Row(
                Modifier.fillMaxWidth().clickable { open(m) }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    m.format(monthNameFmt), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f),
                    fontWeight = if (m == state.month) FontWeight.Bold else FontWeight.Normal
                )
                Text(formatMoney(total, state.currency), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
