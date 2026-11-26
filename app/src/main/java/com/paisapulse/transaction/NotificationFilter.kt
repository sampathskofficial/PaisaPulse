package com.paisapulse.transaction

import com.paisapulse.parser.RawNotification

enum class FilterRejection { DETECTION_DISABLED, UNSUPPORTED_PACKAGE, APP_DISABLED, ONGOING, GROUP_SUMMARY, EMPTY }

/**
 * First gate: cheap checks that drop everything not coming from an enabled, supported payment app.
 * Unrelated notifications are rejected here before any text is read.
 */
class NotificationFilter(private val supportedPackages: Set<String>) {

    /** Fast package-only check usable before reading any notification extras. */
    fun isCandidatePackage(packageName: String, enabledPackages: Set<String>): Boolean =
        packageName in supportedPackages && packageName in enabledPackages

    fun check(n: RawNotification, detectionEnabled: Boolean, enabledPackages: Set<String>): FilterRejection? = when {
        !detectionEnabled -> FilterRejection.DETECTION_DISABLED
        n.packageName !in supportedPackages -> FilterRejection.UNSUPPORTED_PACKAGE
        n.packageName !in enabledPackages -> FilterRejection.APP_DISABLED
        n.isGroupSummary -> FilterRejection.GROUP_SUMMARY
        n.isOngoing -> FilterRejection.ONGOING
        n.combinedText.isBlank() -> FilterRejection.EMPTY
        else -> null
    }
}
