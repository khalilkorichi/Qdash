package com.qdash.presentation.savings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.FinTrackApp
import com.qdash.core.utils.FormatterUtils
import com.qdash.ui.designsystem.components.AppBottomSheet
import com.qdash.ui.designsystem.components.AppCard
import com.qdash.ui.designsystem.components.CardVariant
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.designsystem.tokens.ShapeTokens
import com.qdash.ui.theme.ExpenseRed
import com.qdash.ui.theme.IncomeGreen
import com.qdash.ui.theme.SavingsAmber
import com.qdash.ui.theme.TextGray
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class DaretGroup(
    val id: Long = System.currentTimeMillis(),
    val name: String,
    val monthlyContribution: Double,
    val totalMembers: Int,
    val myTurn: Int,
    val paidRounds: Int = 0,
    val organizerName: String = ""
) {
    val totalPayout: Double get() = monthlyContribution * totalMembers
    val totalPaidSoFar: Double get() = monthlyContribution * paidRounds
    val remainingRounds: Int get() = (totalMembers - paidRounds).coerceAtLeast(0)
    val isMyTurnNext: Boolean get() = paidRounds + 1 == myTurn
    val hasReceivedPayout: Boolean get() = paidRounds >= myTurn
    val isCompleted: Boolean get() = paidRounds >= totalMembers
}

internal object DaretStore {
    fun parse(rawJson: String): List<DaretGroup> {
        return runCatching {
            val arr = JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        DaretGroup(
                            id = obj.optLong("id", i.toLong() + 1L),
                            name = obj.optString("name", "جمعية"),
                            monthlyContribution = obj.optDouble("monthlyContribution", 0.0),
                            totalMembers = obj.optInt("totalMembers", 1).coerceAtLeast(1),
                            myTurn = obj.optInt("myTurn", 1).coerceAtLeast(1),
                            paidRounds = obj.optInt("paidRounds", 0).coerceAtLeast(0),
                            organizerName = obj.optString("organizerName", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun serialize(groups: List<DaretGroup>): String {
        val arr = JSONArray()
        groups.forEach { g ->
            arr.put(JSONObject().apply {
                put("id", g.id)
                put("name", g.name)
                put("monthlyContribution", g.monthlyContribution)
                put("totalMembers", g.totalMembers)
                put("myTurn", g.myTurn)
                put("paidRounds", g.paidRounds)
                put("organizerName", g.organizerName)
            })
        }
        return arr.toString()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaretTabContent(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs = remember(context) {
        (context.applicationContext as FinTrackApp).container.preferencesManager
    }
    var groups by remember { mutableStateOf(DaretStore.parse(prefs.daretGroupsJson)) }
    var showAddSheet by remember { mutableStateOf(false) }

    fun persist(updated: List<DaretGroup>) {
        groups = updated
        prefs.daretGroupsJson = DaretStore.serialize(updated)
    }

    val totalMonthlyCommitment = groups.filter { !it.isCompleted }.sumOf { it.monthlyContribution }
    val totalExpectedPayout = groups.filter { !it.hasReceivedPayout }.sumOf { it.totalPayout }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AppCard(
                modifier = Modifier.fillMaxWidth(),
                variant = CardVariant.SOLID,
                shape = ShapeTokens.Xl,
                backgroundColor = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "متابعة الجمعيات (Daret)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "تتبّع أقساطك الشهرية ودورك في القبض بوضوح",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextGray
                            )
                        }
                        FilledTonalButton(
                            onClick = { showAddSheet = true },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "إضافة جمعية", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("جديدة", fontWeight = FontWeight.Bold)
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("الالتزام الشهري", style = MaterialTheme.typography.labelSmall, color = TextGray)
                            Text(
                                text = FormatterUtils.formatCurrency(totalMonthlyCommitment),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = ExpenseRed
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("القبض المنتظر", style = MaterialTheme.typography.labelSmall, color = TextGray)
                            Text(
                                text = FormatterUtils.formatCurrency(totalExpectedPayout),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = IncomeGreen
                            )
                        }
                    }
                }
            }
        }

        if (groups.isEmpty()) {
            item {
                AppCard(
                    modifier = Modifier.fillMaxWidth(),
                    variant = CardVariant.OUTLINED,
                    shape = ShapeTokens.Xl,
                    backgroundColor = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Groups,
                                contentDescription = "الجمعية",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Text(
                            text = "لا توجد جمعيات مسجّلة حالياً",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "أضف جمعيتك مع العائلة أو الزملاء لمتابعة الأقساط المدفوعة وموعد دورك في القبض.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextGray,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = { showAddSheet = true },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("إنشاء أول جمعية", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            items(groups, key = { it.id }) { group ->
                DaretGroupCard(
                    group = group,
                    onPayNextRound = {
                        if (!group.isCompleted) {
                            persist(groups.map {
                                if (it.id == group.id) it.copy(paidRounds = (it.paidRounds + 1).coerceAtMost(it.totalMembers))
                                else it
                            })
                        }
                    },
                    onUndoRound = {
                        if (group.paidRounds > 0) {
                            persist(groups.map {
                                if (it.id == group.id) it.copy(paidRounds = (it.paidRounds - 1).coerceAtLeast(0))
                                else it
                            })
                        }
                    },
                    onDelete = {
                        persist(groups.filterNot { it.id == group.id })
                    }
                )
            }
        }

        item { Spacer(Modifier.height(80.dp)) }
    }

    if (showAddSheet) {
        AddDaretBottomSheet(
            onDismiss = { showAddSheet = false },
            onConfirm = { newGroup ->
                persist(listOf(newGroup) + groups)
                showAddSheet = false
            }
        )
    }
}

@Composable
private fun DaretGroupCard(
    group: DaretGroup,
    onPayNextRound: () -> Unit,
    onUndoRound: () -> Unit,
    onDelete: () -> Unit
) {
    val progress = (group.paidRounds.toFloat() / group.totalMembers.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val badgeColor = when {
        group.isCompleted -> IncomeGreen
        group.isMyTurnNext -> SavingsAmber
        group.hasReceivedPayout -> ColorTokens.Info
        else -> MaterialTheme.colorScheme.primary
    }
    val statusLabel = when {
        group.isCompleted -> "مكتملة ✓"
        group.isMyTurnNext -> "دورك القادم للقبض!"
        group.hasReceivedPayout -> "تم القبض (الدور ${group.myTurn})"
        else -> "دورك رقم ${group.myTurn} من ${group.totalMembers}"
    }

    AppCard(
        modifier = Modifier.fillMaxWidth(),
        variant = CardVariant.OUTLINED,
        shape = ShapeTokens.Xl,
        backgroundColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (group.organizerName.isNotBlank()) {
                        Text(
                            text = "المسؤول: ${group.organizerName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextGray
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = badgeColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("القسط الشهري", style = MaterialTheme.typography.labelSmall, color = TextGray)
                    Text(
                        text = FormatterUtils.formatCurrency(group.monthlyContribution),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("مبلغ القبض", style = MaterialTheme.typography.labelSmall, color = TextGray)
                    Text(
                        text = FormatterUtils.formatCurrency(group.totalPayout),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = IncomeGreen
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("الأقساط المدفوعة", style = MaterialTheme.typography.labelSmall, color = TextGray)
                    Text(
                        text = "${group.paidRounds} / ${group.totalMembers}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape),
                color = badgeColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onPayNextRound,
                    enabled = !group.isCompleted,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (group.isCompleted) "اكتملت الأقساط" else "تسجيل دفع القسط ${group.paidRounds + 1}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (group.paidRounds > 0) {
                    IconButton(onClick = onUndoRound) {
                        Icon(
                            imageVector = Icons.Default.Undo,
                            contentDescription = "تراجع عن آخر قسط",
                            tint = TextGray
                        )
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "حذف الجمعية",
                        tint = ExpenseRed
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddDaretBottomSheet(
    onDismiss: () -> Unit,
    onConfirm: (DaretGroup) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var organizer by remember { mutableStateOf("") }
    var monthlyText by remember { mutableStateOf("") }
    var membersText by remember { mutableStateOf("10") }
    var myTurnText by remember { mutableStateOf("1") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AppBottomSheet(
        onDismissRequest = onDismiss,
        title = "إنشاء جمعية جديدة (Daret)",
        subtitle = "أدخل تفاصيل القسط الشهري وعدد المشاركين ودورك في القبض"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(androidx.compose.foundation.rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; errorMsg = null },
                label = { Text("اسم الجمعية (مثلاً: جمعية العمل)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = organizer,
                onValueChange = { organizer = it },
                label = { Text("اسم المسؤول (اختياري)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = monthlyText,
                onValueChange = { monthlyText = it.filter { ch -> ch.isDigit() || ch == '.' }; errorMsg = null },
                label = { Text("قيمة القسط الشهري (دج)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = membersText,
                    onValueChange = { membersText = it.filter { ch -> ch.isDigit() }; errorMsg = null },
                    label = { Text("عدد المشاركين") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = myTurnText,
                    onValueChange = { myTurnText = it.filter { ch -> ch.isDigit() }; errorMsg = null },
                    label = { Text("رقم دوري") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
            }
            if (errorMsg != null) {
                Text(
                    text = errorMsg!!,
                    style = MaterialTheme.typography.labelSmall,
                    color = ExpenseRed,
                    fontWeight = FontWeight.Bold
                )
            }
            }
            Button(
                onClick = {
                    val monthly = monthlyText.toDoubleOrNull() ?: 0.0
                    val members = membersText.toIntOrNull() ?: 0
                    val turn = myTurnText.toIntOrNull() ?: 0
                    when {
                        name.isBlank() -> errorMsg = "يرجى إدخال اسم الجمعية"
                        monthly <= 0.0 -> errorMsg = "يرجى إدخال قيمة قسط شهرية صحيحة"
                        members < 2 -> errorMsg = "يجب أن يكون عدد المشاركين 2 على الأقل"
                        turn !in 1..members -> errorMsg = "رقم دورك يجب أن يكون بين 1 و $members"
                        else -> onConfirm(
                            DaretGroup(
                                name = name.trim(),
                                monthlyContribution = monthly,
                                totalMembers = members,
                                myTurn = turn,
                                organizerName = organizer.trim()
                            )
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("حفظ الجمعية", fontWeight = FontWeight.Bold)
            }
        }
    }
}
