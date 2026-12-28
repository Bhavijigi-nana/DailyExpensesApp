package com.example.dailyexpenses

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---------- Category look ----------

data class CategoryStyle(val icon: ImageVector, val color: Color)

fun categoryStyle(c: String): CategoryStyle = when (c) {
    "Grocery" -> CategoryStyle(Icons.Filled.LocalGroceryStore, Color(0xFF43A047))
    "Vegetables" -> CategoryStyle(Icons.Filled.Grass, Color(0xFF7CB342))
    "Fruits" -> CategoryStyle(Icons.Filled.Eco, Color(0xFFFB8C00))
    "Chicken/Fish" -> CategoryStyle(Icons.Filled.SetMeal, Color(0xFFE53935))
    "Cosmetics" -> CategoryStyle(Icons.Filled.Face, Color(0xFFD81B60))
    "Juices/Drink" -> CategoryStyle(Icons.Filled.LocalDrink, Color(0xFF00ACC1))
    "Phone" -> CategoryStyle(Icons.Filled.PhoneAndroid, Color(0xFF5E35B1))
    "Petrol" -> CategoryStyle(Icons.Filled.LocalGasStation, Color(0xFF6D4C41))
    "Outside Food" -> CategoryStyle(Icons.Filled.Restaurant, Color(0xFFF4511E))
    "Power" -> CategoryStyle(Icons.Filled.Bolt, Color(0xFFF9A825))
    "School" -> CategoryStyle(Icons.Filled.School, Color(0xFF1E88E5))
    "Others" -> CategoryStyle(Icons.Filled.MoreHoriz, Color(0xFF757575))
    else -> CategoryStyle(Icons.Filled.Category, Color(0xFF78909C))
}

@Composable
fun CategoryIcon(category: String, size: Dp = 40.dp) {
    val s = categoryStyle(category)
    Box(
        Modifier.size(size).clip(CircleShape).background(s.color.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(s.icon, contentDescription = null, tint = s.color, modifier = Modifier.size(size * 0.55f))
    }
}

/** What the Add screen can do to the category list; null elsewhere (pick only). */
class CategoryEditing(
    val onAdd: (String) -> Unit,
    val onRename: (old: String, new: String) -> Unit,
    val onDelete: (String) -> Unit
)

/**
 * All categories as big tappable tiles, 4 per row. With [editing]: a "+" tile at the end,
 * and long-press on a tile (except "Others") to rename or delete it.
 */
@Composable
fun CategoryGrid(
    categories: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    editing: CategoryEditing? = null
) {
    val perRow = 4
    var adding by remember { mutableStateOf(false) }
    var managing by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<String?>(null) }
    val tiles: List<String?> = if (editing != null) categories + null else categories  // null = the "+" tile
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { c ->
                    if (c == null) AddCategoryTile({ adding = true }, Modifier.weight(1f))
                    else CategoryTile(
                        c, c == selected, { onSelect(c) },
                        onLongClick = if (editing != null && c != FALLBACK_CATEGORY) ({ managing = c }) else null,
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    if (editing == null) return

    if (adding) {
        CategoryNameDialog("New category", "", categories, "Add", onDismiss = { adding = false }) {
            editing.onAdd(it); adding = false
        }
    }
    managing?.let { c ->
        AlertDialog(
            onDismissRequest = { managing = null },
            title = { Text(c) },
            text = { Text("Rename this category, or delete it. If you delete it, its expenses move to $FALLBACK_CATEGORY.") },
            confirmButton = { TextButton(onClick = { managing = null; renaming = c }) { Text("Rename") } },
            dismissButton = {
                TextButton(
                    onClick = { managing = null; editing.onDelete(c) },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            }
        )
    }
    renaming?.let { old ->
        CategoryNameDialog("Rename category", old, categories - old, "Save", onDismiss = { renaming = null }) {
            editing.onRename(old, it); renaming = null
        }
    }
}

@Composable
private fun AddCategoryTile(onClick: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.height(68.dp)
    ) {
        Column(Modifier.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(4.dp))
            Text("Add new", style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@Composable
private fun CategoryNameDialog(
    title: String,
    initial: String,
    existing: List<String>,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onDone: (String) -> Unit
) {
    var name by remember { mutableStateOf(initial) }
    val clean = cleanCategoryName(name, existing)
    val duplicate = name.isNotBlank() && clean == null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= MAX_CATEGORY_LEN) name = it },
                label = { Text("Name") },
                singleLine = true,
                isError = duplicate,
                supportingText = { if (duplicate) Text("You already have this category") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { clean?.let(onDone) })
            )
        },
        confirmButton = { TextButton(onClick = { clean?.let(onDone) }, enabled = clean != null) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun CategoryTile(
    name: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier
) {
    val s = categoryStyle(name)
    val shape = RoundedCornerShape(12.dp)
    Surface(
        shape = shape,
        color = if (isSelected) s.color.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = if (isSelected) BorderStroke(2.dp, s.color) else null,
        modifier = modifier.height(68.dp).clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = onLongClick?.let { "Rename or delete" })
            .semantics { selected = isSelected }
    ) {
        Column(
            Modifier.padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(s.icon, contentDescription = null, tint = s.color)
            Spacer(Modifier.height(4.dp))
            Text(
                name, style = MaterialTheme.typography.labelSmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}

// ---------- Date ----------

val shortDayFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM")

fun friendlyDate(d: LocalDate): String {
    val today = LocalDate.now()
    return when (d) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> d.format(shortDayFmt)
    }
}

/** Today / Yesterday / pick-a-date chips. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateSelector(date: LocalDate, onDate: (LocalDate) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val yesterday = today.minusDays(1)
    val other = date != today && date != yesterday

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = date == today, onClick = { onDate(today) }, label = { Text("Today") })
        FilterChip(selected = date == yesterday, onClick = { onDate(yesterday) }, label = { Text("Yesterday") })
        FilterChip(
            selected = other, onClick = { showPicker = true },
            label = { Text(if (other) date.format(shortDayFmt) else "Other day") },
            leadingIcon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null, Modifier.size(18.dp)) }
        )
    }

    if (showPicker) {
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let {
                        onDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    showPicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = picker) }
    }
}

// ---------- Amount ----------

/** Accepts only numbers with at most [maxDecimals] decimals; turns a typed comma into a dot. */
fun cleanAmountInput(raw: String, maxDecimals: Int = 2): String? {
    val s = raw.replace(',', '.')
    return if (Regex("^\\d{0,9}(\\.\\d{0,$maxDecimals})?$").matches(s)) s else null
}

/** Amount as plain editable text: "450" or "12.50". */
fun plainAmount(v: Double): String =
    if (v % 1.0 == 0.0) String.format(Locale.US, "%.0f", v) else String.format(Locale.US, "%.2f", v)

@Composable
fun AmountField(
    value: String,
    onValueChange: (String) -> Unit,
    currency: CurrencyOption,
    modifier: Modifier = Modifier,
    label: String = "Amount",
    maxDecimals: Int = 2,
    large: Boolean = true,
    onDone: () -> Unit = {}
) {
    OutlinedTextField(
        value = value,
        onValueChange = { new -> cleanAmountInput(new, maxDecimals)?.let(onValueChange) },
        label = { Text(label) },
        prefix = { Text(currency.symbol) },
        textStyle = if (large) MaterialTheme.typography.headlineMedium else LocalTextStyle.current,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        singleLine = true,
        modifier = modifier
    )
}

// ---------- Rows ----------

@Composable
fun ExpenseRow(
    e: Expense,
    currency: CurrencyOption,
    horizontalPadding: Dp = 16.dp,
    onClick: (() -> Unit)? = null
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = horizontalPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CategoryIcon(e.category)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.category, style = MaterialTheme.typography.bodyLarge)
            if (e.remark.isNotBlank()) {
                Text(
                    e.remark, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(formatMoney(e.amount, currency), style = MaterialTheme.typography.titleMedium)
    }
}

// ---------- Currency picker ----------

@Composable
fun CurrencyDialog(current: CurrencyOption, onPick: (CurrencyOption) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text("Your currency") },
        text = {
            Column {
                Text(
                    "Changes the symbol shown next to amounts. Saved amounts are not converted.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(CURRENCIES) { c ->
                        Row(
                            Modifier.fillMaxWidth()
                                .selectable(selected = c == current, onClick = { onPick(c) })
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = c == current, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text("${c.symbol.trim()}  ${c.name}")
                        }
                    }
                }
            }
        }
    )
}

// ---------- Snackbar messages ----------

data class UiMessage(val text: String, val undo: (() -> Unit)? = null)

suspend fun SnackbarHostState.show(m: UiMessage) {
    currentSnackbarData?.dismiss()
    val r = showSnackbar(m.text, actionLabel = if (m.undo != null) "Undo" else null, duration = SnackbarDuration.Short)
    if (r == SnackbarResult.ActionPerformed) m.undo?.invoke()
}
