package com.djassemb00.alphamusic.util

/**
 * Returns [items] untouched while the device is online; when offline,
 * drops every item for which [isOnlineItem] returns true (R17 of the
 * offline plan). Pure so unit tests can cover mixed local/online lists.
 */
fun <T> filterOffline(
    items: List<T>,
    isOnline: Boolean,
    isOnlineItem: (T) -> Boolean,
): List<T> = if (isOnline) items else items.filterNot(isOnlineItem)

/**
 * True when the Wi-Fi-only preference must block a download on the
 * current network (R18): enabled and the active network is metered.
 */
fun wifiOnlyBlocks(wifiOnly: Boolean, isMetered: Boolean): Boolean =
    wifiOnly && isMetered
