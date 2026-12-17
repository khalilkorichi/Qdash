package com.qdash.domain.model

import androidx.compose.runtime.Immutable
import com.qdash.data.local.entities.*
import com.qdash.domain.model.common.*

data class Transaction(
    override val /* contract */ id: Long = 0,
    override val /* contract */ amount: Double,
    val type: TransactionType,
    val categoryId: Long?,
    override val /* contract */ accountId: Long,
    val toAccountId: Long? = null,
    override val /* contract */ note: String? = null,
    val date: Long,
    val isRecurring: Boolean = false,
    val recurringPeriod: String? = null,
    val attachmentPath: String? = null,
    val tags: String? = null,
    val kind: TransactionKind = when (type) {
        TransactionType.INCOME -> TransactionKind.INCOME
        TransactionType.EXPENSE -> TransactionKind.EXPENSE
        TransactionType.TRANSFER -> TransactionKind.TRANSFER
    },
    val transferId: String? = null,
    val isDebit: Boolean = true,
    // Precise execution timestamp. Null for legacy records — never display a fabricated time.
    val occurredAt: Long? = null
) : Identifiable, AccountLinkedAmount, Notable

enum class TransactionType {
    EXPENSE, INCOME, TRANSFER
}

enum class TransactionKind {
    INCOME, EXPENSE, TRANSFER, SAVINGS_CONTRIBUTION, SAVINGS_WITHDRAWAL, SALARY
}

data class Account(
    override val /* contract */ id: Long = 0,
    override val /* contract */ name: String,
    val type: AccountType,
    val balance: Double,
    val currency: String = "DZD",
    override val /* contract */ color: String,
    override val /* contract */ icon: String,
    val iconPath: String? = null, // Path to gallery image (overrides icon if set)
    val isDefault: Boolean = false,
    val isArchived: Boolean = false,
    val isActive: Boolean = true, // false = excluded from net worth
    val isAmanaEnabled: Boolean = false,
    override val /* contract */ createdAt: Long = System.currentTimeMillis(),
    val sortOrder: Int = 0
) : Identifiable, Nameable, ColorTagged, IconTagged, Timestamped

enum class AccountType {
    BANK, CCP, BARIDIMOB, CASH, SAVINGS, WALLET, OTHER
}

@Immutable
data class Category(
    override val /* contract */ id: Long = 0,
    override val /* contract */ name: String,
    val type: CategoryType,
    override val /* contract */ icon: String,
    override val /* contract */ color: String,
    val budgetLimit: Double? = null,
    val isSystem: Boolean = false,
    val parentId: Long? = null,
    val sortOrder: Int = 0,
    val subcategories: List<Category> = emptyList()
) : Identifiable, Nameable, ColorTagged, IconTagged

enum class CategoryType {
    EXPENSE, INCOME
}


data class IncomeSource(
    override val /* contract */ id: Long = 0,
    override val /* contract */ name: String,
    override val /* contract */ amount: Double,
    val type: String, // "SALARY", "FREELANCE", "GIFT", "RENTAL", "OTHER"
    override val /* contract */ accountId: Long,
    val dayOfMonth: Int,
    val isActive: Boolean = true,
    val nextExpectedDate: Long = System.currentTimeMillis()
) : Identifiable, Nameable, AccountLinkedAmount

data class SavingGoal(
    override val /* contract */ id: Long = 0,
    override val /* contract */ name: String,
    val targetAmount: Double,
    val currentAmount: Double = 0.0,
    val deadline: Long? = null,
    override val /* contract */ accountId: Long,
    override val /* contract */ icon: String,
    override val /* contract */ color: String,
    val isCompleted: Boolean = false,
    val isPaused: Boolean = false,
    val isArchived: Boolean = false,
    val strategy: String = "FIXED"
) : Identifiable, Nameable, AccountLinked, IconTagged, ColorTagged

data class Subscription(
    override val /* contract */ id: Long = 0,
    override val /* contract */ name: String,
    override val /* contract */ amount: Double,
    val currency: String = "DZD",
    val billingCycle: String, // "MONTHLY", "YEARLY", "WEEKLY"
    val nextBillingDate: Long,
    override val /* contract */ accountId: Long,
    val categoryId: Long,
    val icon: String? = null,
    val isActive: Boolean = true,
    val reminderDaysBefore: Int = 3,
    val isAutoShiftableBySalary: Boolean = false
) : Identifiable, Nameable, AccountLinkedAmount

// Mappers from Entity to Domain
fun TransactionEntity.toDomain() = Transaction(
    id = id,
    amount = amount,
    type = TransactionType.valueOf(type),
    categoryId = categoryId,
    accountId = accountId,
    toAccountId = toAccountId,
    note = note,
    date = date,
    isRecurring = isRecurring,
    recurringPeriod = recurringPeriod,
    attachmentPath = attachmentPath,
    tags = tags,
    kind = try { TransactionKind.valueOf(kind) } catch (e: Exception) { TransactionKind.INCOME },
    transferId = transferId,
    isDebit = isDebit,
    occurredAt = occurredAt
)

fun AccountEntity.toDomain() = Account(
    id = id,
    name = name,
    type = AccountType.valueOf(type),
    balance = balance,
    currency = currency,
    color = color,
    icon = icon,
    iconPath = iconPath,
    isDefault = isDefault,
    isArchived = isArchived,
    isActive = isActive,
    isAmanaEnabled = isAmanaEnabled,
    createdAt = createdAt,
    sortOrder = sortOrder
)

fun CategoryEntity.toDomain() = Category(
    id = id,
    name = name,
    type = CategoryType.valueOf(type),
    icon = icon,
    color = color,
    budgetLimit = budgetLimit,
    isSystem = isSystem,
    parentId = parentId,
    sortOrder = sortOrder
)

fun IncomeSourceEntity.toDomain() = IncomeSource(
    id = id,
    name = name,
    amount = amount,
    type = type,
    accountId = accountId,
    dayOfMonth = dayOfMonth,
    isActive = isActive,
    nextExpectedDate = nextExpectedDate
)

fun SavingGoalEntity.toDomain() = SavingGoal(
    id = id,
    name = name,
    targetAmount = targetAmount,
    currentAmount = currentAmount,
    deadline = deadline,
    accountId = accountId,
    icon = icon,
    color = color,
    isCompleted = isCompleted,
    isPaused = isPaused,
    isArchived = isArchived,
    strategy = strategy
)

fun SubscriptionEntity.toDomain() = Subscription(
    id = id,
    name = name,
    amount = amount,
    currency = currency,
    billingCycle = billingCycle,
    nextBillingDate = nextBillingDate,
    accountId = accountId,
    categoryId = categoryId,
    icon = icon,
    isActive = isActive,
    reminderDaysBefore = reminderDaysBefore,
    isAutoShiftableBySalary = isAutoShiftableBySalary
)

// Mappers from Domain to Entity
fun Transaction.toEntity() = TransactionEntity(
    id = id,
    amount = amount,
    type = type.name,
    categoryId = categoryId,
    accountId = accountId,
    toAccountId = toAccountId,
    note = note,
    date = date,
    isRecurring = isRecurring,
    recurringPeriod = recurringPeriod,
    attachmentPath = attachmentPath,
    tags = tags,
    kind = kind.name,
    transferId = transferId,
    isDebit = isDebit,
    occurredAt = occurredAt
)

fun Account.toEntity() = AccountEntity(
    id = id,
    name = name,
    type = type.name,
    balance = balance,
    currency = currency,
    color = color,
    icon = icon,
    iconPath = iconPath,
    isDefault = isDefault,
    isArchived = isArchived,
    isActive = isActive,
    isAmanaEnabled = isAmanaEnabled,
    createdAt = createdAt,
    sortOrder = sortOrder
)

fun Category.toEntity() = CategoryEntity(
    id = id,
    name = name,
    type = type.name,
    icon = icon,
    color = color,
    budgetLimit = budgetLimit,
    isSystem = isSystem,
    parentId = parentId,
    sortOrder = sortOrder
)

fun IncomeSource.toEntity() = IncomeSourceEntity(
    id = id,
    name = name,
    amount = amount,
    type = type,
    accountId = accountId,
    dayOfMonth = dayOfMonth,
    isActive = isActive,
    nextExpectedDate = nextExpectedDate
)

fun SavingGoal.toEntity() = SavingGoalEntity(
    id = id,
    name = name,
    targetAmount = targetAmount,
    currentAmount = currentAmount,
    deadline = deadline,
    accountId = accountId,
    icon = icon,
    color = color,
    isCompleted = isCompleted,
    isPaused = isPaused,
    isArchived = isArchived,
    strategy = strategy
)

fun Subscription.toEntity() = SubscriptionEntity(
    id = id,
    name = name,
    amount = amount,
    currency = currency,
    billingCycle = billingCycle,
    nextBillingDate = nextBillingDate,
    accountId = accountId,
    categoryId = categoryId,
    icon = icon,
    isActive = isActive,
    reminderDaysBefore = reminderDaysBefore,
    isAutoShiftableBySalary = isAutoShiftableBySalary
)

data class SalaryDelay(
    override val /* contract */ id: Long = 0,
    val salaryId: Long,
    val delayDays: Int,
    val originalDate: Long,
    val newDate: Long,
    val severityScore: Int,
    val status: String = "CONFIRMED",
    override val /* contract */ createdAt: Long = System.currentTimeMillis()
) : Identifiable, Timestamped

fun SalaryDelayEntity.toDomain() = SalaryDelay(
    id = id,
    salaryId = salaryId,
    delayDays = delayDays,
    originalDate = originalDate,
    newDate = newDate,
    severityScore = severityScore,
    status = status,
    createdAt = createdAt
)

fun SalaryDelay.toEntity() = SalaryDelayEntity(
    id = id,
    salaryId = salaryId,
    delayDays = delayDays,
    originalDate = originalDate,
    newDate = newDate,
    severityScore = severityScore,
    status = status,
    createdAt = createdAt
)

enum class DelaySeverity {
    LOW, MEDIUM, HIGH, CRITICAL
}

data class AffectedObligation(
    override val /* contract */ id: Long,
    override val /* contract */ name: String,
    override val /* contract */ amount: Double,
    val originalDueDate: Long,
    override val /* contract */ type: String, // "SUBSCRIPTION", "DEBT"
    val isAutoShiftable: Boolean
) : Identifiable, Nameable, AmountHolder, TypeHolder<String>

@Immutable
data class SalaryDelayImpact(
    val newDate: Long,
    val affectedCount: Int,
    val totalAmount: Double,
    val affectedObligations: List<AffectedObligation>,
    val severityScore: Int,
    val severity: DelaySeverity
)

@Immutable
data class SalaryManagementOverview(
    val salary: IncomeSource?,
    val delays: List<SalaryDelay>,
    val activeSubscriptions: List<Subscription>,
    val activeDebts: List<Debt>,
    val distribution: SalaryDistribution? = null,
    val envelopes: List<SalaryEnvelope> = emptyList()
)

// --- Salary Distribution (50/30/20 Rule) ---

enum class EnvelopeType {
    NEEDS, WANTS, SAVINGS
}

data class SalaryDistribution(
    override val /* contract */ id: Long = 0,
    val salaryId: Long,
    val isEnabled: Boolean = false,
    val needsPercentage: Int = 50,
    val wantsPercentage: Int = 30,
    val savingsPercentage: Int = 20,
    override val /* contract */ createdAt: Long = System.currentTimeMillis(),
    override val /* contract */ updatedAt: Long = System.currentTimeMillis()
) : Identifiable, Timestamped, Updatable

@Immutable
data class SalaryEnvelope(
    override val /* contract */ id: Long = 0,
    val distributionId: Long,
    val type: EnvelopeType,
    val label: String,
    val percentage: Int,
    val allocatedAmount: Double,
    val spentAmount: Double = 0.0,
    val linkedCategoryIds: List<Long> = emptyList(),
    val linkedAccountId: Long? = null,
    override val /* contract */ color: String,
    override val /* contract */ icon: String
) : Identifiable, ColorTagged, IconTagged {
    val remainingAmount: Double get() = allocatedAmount - spentAmount
    val usagePercentage: Double get() = if (allocatedAmount > 0) (spentAmount / allocatedAmount * 100) else 0.0
}

fun com.qdash.data.local.entities.SalaryDistributionEntity.toDomain() = SalaryDistribution(
    id = id,
    salaryId = salaryId,
    isEnabled = isEnabled,
    needsPercentage = needsPercentage,
    wantsPercentage = wantsPercentage,
    savingsPercentage = savingsPercentage,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun SalaryDistribution.toEntity() = com.qdash.data.local.entities.SalaryDistributionEntity(
    id = id,
    salaryId = salaryId,
    isEnabled = isEnabled,
    needsPercentage = needsPercentage,
    wantsPercentage = wantsPercentage,
    savingsPercentage = savingsPercentage,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun com.qdash.data.local.entities.SalaryEnvelopeEntity.toDomain() = SalaryEnvelope(
    id = id,
    distributionId = distributionId,
    type = try { EnvelopeType.valueOf(type) } catch (e: Exception) { EnvelopeType.NEEDS },
    label = label,
    percentage = percentage,
    allocatedAmount = allocatedAmount,
    spentAmount = spentAmount,
    linkedCategoryIds = if (linkedCategoryIds.isBlank()) emptyList() else linkedCategoryIds.split(",").mapNotNull { it.trim().toLongOrNull() },
    linkedAccountId = linkedAccountId,
    color = color,
    icon = icon
)

fun SalaryEnvelope.toEntity() = com.qdash.data.local.entities.SalaryEnvelopeEntity(
    id = id,
    distributionId = distributionId,
    type = type.name,
    label = label,
    percentage = percentage,
    allocatedAmount = allocatedAmount,
    spentAmount = spentAmount,
    linkedCategoryIds = linkedCategoryIds.joinToString(","),
    linkedAccountId = linkedAccountId,
    color = color,
    icon = icon
)

