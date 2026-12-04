package com.qdash.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.qdash.FinTrackApp
import com.qdash.MainActivity
import com.qdash.R
import com.qdash.core.utils.FormatterUtils
import com.qdash.core.utils.SystemNotificationHelper
import com.qdash.domain.model.TransactionType
import com.qdash.domain.usecase.currency.CurrencyValuationHelper
import com.qdash.presentation.navigation.Screen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

/**
 * Android Home Screen Widget for Qdash (FinTrack-DZ).
 * Shows real-time Net Worth (multi-currency valued & privacy-aware), monthly expenses,
 * parallel EUR rate pill, and 1-tap Quick Add Expense / Income deep-link buttons.
 */
class QdashHomeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val snapshot = loadWidgetSnapshot(context)
                for (widgetId in appWidgetIds) {
                    val views = buildRemoteViews(context, snapshot)
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                pendingResult.finish()
            }
        }
    }

    private data class WidgetSnapshot(
        val balanceText: String,
        val monthlyExpenseText: String,
        val eurRateText: String
    )

    private suspend fun loadWidgetSnapshot(context: Context): WidgetSnapshot {
        val container = (context.applicationContext as? FinTrackApp)?.container
            ?: return WidgetSnapshot("0 دج", "مصاريف الشهر: 0 دج", "EUR • —")

        val prefs = container.preferencesManager
        val showBalances = prefs.showBalanceTotal

        val accounts = container.accountRepository.getAllAccounts().first()
        val totalAmana = container.amanaRepository.getTotalAmanaAmount().first()
        val rates = container.exchangeRateRepository.getAllRatesFlow().first()

        val valuation = CurrencyValuationHelper.computeNetWorth(
            accounts = accounts,
            rates = rates,
            totalAmanaDzd = totalAmana,
            preferParallel = true
        )

        val monthStart = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val monthTxs = container.transactionRepository
            .getTransactionsByDateRange(monthStart, System.currentTimeMillis())
            .first()
        val monthlyExpense = monthTxs
            .filter { it.type == TransactionType.EXPENSE }
            .sumOf { it.amount }

        val eurRate = rates.firstOrNull { it.currencyCode.equals("EUR", ignoreCase = true) }
        val eurDisplay = when {
            eurRate?.parallelBuyRate != null && eurRate.parallelBuyRate > 0.0 ->
                "1€ = ${String.format(Locale.US, "%.0f", eurRate.parallelBuyRate)} دج"
            eurRate != null && eurRate.officialBuyRate > 0.0 ->
                "1€ = ${String.format(Locale.US, "%.0f", eurRate.officialBuyRate)} دج"
            else -> "أسعار الصرف"
        }

        val balanceStr = if (showBalances) FormatterUtils.formatCurrency(valuation.netWorthDzd) else "•••• دج"
        val expenseStr = if (showBalances) {
            "مصاريف الشهر: ${FormatterUtils.formatCurrency(monthlyExpense)}"
        } else {
            "مصاريف الشهر: •••• دج"
        }

        return WidgetSnapshot(
            balanceText = balanceStr,
            monthlyExpenseText = expenseStr,
            eurRateText = eurDisplay
        )
    }

    private fun buildRemoteViews(context: Context, snapshot: WidgetSnapshot): RemoteViews {
        return RemoteViews(context.packageName, R.layout.widget_qdash_home).apply {
            setTextViewText(R.id.widget_balance_amount, snapshot.balanceText)
            setTextViewText(R.id.widget_monthly_expense, snapshot.monthlyExpenseText)
            setTextViewText(R.id.widget_eur_pill, snapshot.eurRateText)

            setOnClickPendingIntent(
                R.id.widget_root,
                createDeepLinkPendingIntent(context, Screen.Home.route, 1001)
            )
            setOnClickPendingIntent(
                R.id.widget_btn_add_expense,
                createDeepLinkPendingIntent(context, Screen.AddTransaction.createRoute("EXPENSE"), 1002)
            )
            setOnClickPendingIntent(
                R.id.widget_btn_add_income,
                createDeepLinkPendingIntent(context, Screen.AddTransaction.createRoute("INCOME"), 1003)
            )
            setOnClickPendingIntent(
                R.id.widget_eur_pill,
                createDeepLinkPendingIntent(context, Screen.CurrencyExchange.route, 1004)
            )
        }
    }

    private fun createDeepLinkPendingIntent(
        context: Context,
        route: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(SystemNotificationHelper.EXTRA_DEEP_LINK_ROUTE, route)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        fun requestRefresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, QdashHomeWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isNotEmpty()) {
                val intent = Intent(context, QdashHomeWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                context.sendBroadcast(intent)
            }
        }
    }
}
