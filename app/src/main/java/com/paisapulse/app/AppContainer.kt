package com.paisapulse.app

import android.content.Context
import com.paisapulse.data.DataStoreSettingsRepository
import com.paisapulse.data.RoomTransactionRepository
import com.paisapulse.database.AppDatabase
import com.paisapulse.notification.AndroidBudgetNotifier
import com.paisapulse.parser.TransactionParserRegistry
import com.paisapulse.repository.TransactionRepository
import com.paisapulse.settings.SettingsRepository
import com.paisapulse.transaction.CategoryClassifier
import com.paisapulse.transaction.DeduplicationEngine
import com.paisapulse.transaction.NotificationFilter
import com.paisapulse.transaction.RefundMatcher
import com.paisapulse.transaction.TransactionActions
import com.paisapulse.transaction.TransactionProcessor
import com.paisapulse.transaction.TransactionValidator

/**
 * Manual dependency container. Lightweight alternative to a DI framework for an MVP;
 * every component is constructor-injected so it can be replaced with fakes in tests.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: AppDatabase by lazy { AppDatabase.build(appContext) }
    val transactionRepository: TransactionRepository by lazy { RoomTransactionRepository(database) }
    val settingsRepository: SettingsRepository by lazy { DataStoreSettingsRepository(appContext) }
    val notifier: AndroidBudgetNotifier by lazy { AndroidBudgetNotifier(appContext) }

    val parserRegistry: TransactionParserRegistry = TransactionParserRegistry.default()
    val notificationFilter = NotificationFilter(parserRegistry.packages)
    val categoryClassifier = CategoryClassifier()
    val refundMatcher = RefundMatcher()

    val permissionMonitor = PermissionMonitor(appContext)
    val transactionActions: TransactionActions by lazy {
        TransactionActions(transactionRepository, categoryClassifier, refundMatcher)
    }

    val smsScanner: com.paisapulse.sms.SmsInboxScanner by lazy { com.paisapulse.sms.SmsInboxScanner(appContext, processor) }

    val processor: TransactionProcessor by lazy {
        TransactionProcessor(
            filter = notificationFilter,
            registry = parserRegistry,
            validator = TransactionValidator(),
            dedup = DeduplicationEngine(),
            classifier = categoryClassifier,
            refundMatcher = refundMatcher,
            repository = transactionRepository,
            settingsRepository = settingsRepository,
            notifier = notifier,
        )
    }
}
