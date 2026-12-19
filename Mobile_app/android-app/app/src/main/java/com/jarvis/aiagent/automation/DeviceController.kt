package com.jarvis.aiagent.automation

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.jarvis.aiagent.model.InstalledAppInfo
import kotlinx.coroutines.delay
import org.json.JSONObject

object DeviceController {

    private val COMMON_ALIASES = mapOf(
        "gmail" to "com.google.android.gm",
        "mail" to "com.google.android.gm",
        "email" to "com.google.android.gm",
        "maps" to "com.google.android.apps.maps",
        "google maps" to "com.google.android.apps.maps",
        "youtube" to "com.google.android.youtube",
        "chrome" to "com.android.chrome",
        "whatsapp" to "com.whatsapp",
        "telegram" to "org.telegram.messenger",
        "instagram" to "com.instagram.android",
        "settings" to "com.android.settings",
        "calendar" to "com.google.android.calendar",
        "photos" to "com.google.android.apps.photos",
        "drive" to "com.google.android.apps.docs",
        "spotify" to "com.spotify.music"
    )

    fun listInstalledApps(context: Context, filter: String = ""): List<InstalledAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

        val q = filter.trim().lowercase()
        return resolved
            .map { info ->
                InstalledAppInfo(
                    label = info.loadLabel(pm)?.toString()?.trim().orEmpty(),
                    packageName = info.activityInfo.packageName
                )
            }
            .distinctBy { it.packageName }
            .filter { q.isEmpty() || it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
            .sortedBy { it.label.lowercase() }
    }

    suspend fun openApp(context: Context, query: String): String {
        val raw = query.trim()
        if (raw.isEmpty()) return "App name is required."

        val pm = context.packageManager
        val lower = raw.lowercase()
        val directPackage = COMMON_ALIASES[lower] ?: if (raw.contains('.')) raw else null

        if (directPackage != null) {
            val launch = pm.getLaunchIntentForPackage(directPackage)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                return awaitAppForeground(context, directPackage, directPackage)
            }
        }

        val apps = listInstalledApps(context)
        val match = apps.firstOrNull { it.label.equals(raw, ignoreCase = true) }
            ?: apps.firstOrNull { it.label.lowercase().contains(lower) }
            ?: apps.firstOrNull { it.packageName.lowercase().contains(lower) }

        if (match != null) {
            val launch = pm.getLaunchIntentForPackage(match.packageName)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                return awaitAppForeground(context, match.packageName, "${match.label} (${match.packageName})")
            }
        }

        return "Could not find installed app matching \"$raw\". Try list_apps first."
    }

    private suspend fun awaitAppForeground(context: Context, targetPkg: String, displayName: String): String {
        val service = JarvisAccessibilityService.instance ?: return "Launched $displayName."
        var current = service.currentPackageName()
        repeat(10) {
            if (current == targetPkg || (current != null && current != context.packageName)) {
                delay(350L)
                val settled = service.currentPackageName() ?: current
                return if (settled == targetPkg) {
                    "Opened $displayName."
                } else {
                    "Launched $displayName (current screen: $settled)."
                }
            }
            delay(250L)
            current = service.currentPackageName()
        }
        return "Launched $displayName, but foreground app is still ${current ?: "unknown"}. Wait a second or ask the user to switch/unlock."
    }

    fun openMapsDirections(
        context: Context,
        destination: String,
        mode: String = "driving",
        startNavigation: Boolean = false
    ): String {
        val dest = destination.trim()
        if (dest.isEmpty()) return "Destination is required."

        val uriString = if (startNavigation) {
            val navMode = when (mode.lowercase()) {
                "walking", "walk" -> "w"
                "bicycling", "bike", "cycling" -> "b"
                "two_wheeler", "motorcycle" -> "l"
                else -> "d"
            }
            "google.navigation:q=${Uri.encode(dest)}&mode=$navMode"
        } else {
            val travelMode = when (mode.lowercase()) {
                "walking", "bicycling", "transit" -> mode.lowercase()
                else -> "driving"
            }
            "https://www.google.com/maps/dir/?api=1&destination=${Uri.encode(dest)}&travelmode=$travelMode"
        }

        val mapsIntent = Intent(Intent.ACTION_VIEW, Uri.parse(uriString)).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(mapsIntent)
            "Opened Google Maps ${if (startNavigation) "navigation" else "directions"} to \"$dest\" ($mode)."
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_VIEW, Uri.parse(uriString)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
            "Opened map directions to \"$dest\"."
        }
    }

    fun openUrl(context: Context, url: String): String {
        val clean = url.trim()
        if (!clean.startsWith("http://", ignoreCase = true) &&
            !clean.startsWith("https://", ignoreCase = true)
        ) {
            return "Only http:// or https:// URLs are allowed."
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(clean)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return "Opened URL: $clean"
    }

    suspend fun executeTool(context: Context, name: String, args: JSONObject): String {
        val service = JarvisAccessibilityService.instance
        return when (name) {
            "list_apps" -> {
                val filter = args.optString("filter", "")
                val apps = listInstalledApps(context, filter)
                if (apps.isEmpty()) {
                    "No matching launchable apps found."
                } else if (filter.isNotBlank()) {
                    "Matching apps (${apps.size}):\n" +
                        apps.take(30).joinToString("\n") { "${it.label} (${it.packageName})" }
                } else {
                    val shown = apps.take(60)
                    val joined = buildString {
                        for (app in shown) {
                            if (length + app.label.length + 2 > 1400) break
                            if (isNotEmpty()) append(", ")
                            append(app.label)
                        }
                    }
                    "Installed apps (${apps.size}): $joined"
                }
            }

            "open_app" -> openApp(context, args.optString("app"))

            "maps_directions" -> openMapsDirections(
                context = context,
                destination = args.optString("destination"),
                mode = args.optString("mode", "driving"),
                startNavigation = args.optBoolean("start_navigation", false)
            )

            "open_url" -> openUrl(context, args.optString("url"))

            "read_screen" -> {
                if (service == null) {
                    "Accessibility Service is not enabled. Enable 'Jarvis AI Automation Service' in Android Settings."
                } else {
                    val (pkg, nodes) = service.readScreenNodes()
                    if (pkg == context.packageName) {
                        "Current foreground app is Jarvis Mobile itself ($pkg). Do not tap or read Jarvis UI — call open_app to open the target app first (or ask the user if waiting for input/unlock)."
                    } else {
                        val lines = mutableListOf<String>()
                        var charCount = 0
                        val maxLines = 80
                        val maxChars = 2800
                        var truncated = false
                        var skipped = 0
                        val noisyIdRegex = Regex("(container|selector|wrapper|divider|spacer|background|scrim|root|holder)$", RegexOption.IGNORE_CASE)

                        for (n in nodes) {
                            val cleanText = n.text.replace(Regex("\\s+"), " ").trim()
                            val cleanDesc = n.contentDesc.replace(Regex("\\s+"), " ").trim()
                            val maxLabelLen = if (n.clickable) 140 else 400
                            val label = buildList {
                                if (cleanText.isNotEmpty()) add(cleanText)
                                if (cleanDesc.isNotEmpty() && !cleanDesc.equals(cleanText, ignoreCase = true)) {
                                    add(cleanDesc)
                                }
                            }.joinToString(" | ").let {
                                if (it.length > maxLabelLen) it.take(maxLabelLen - 3) + "..." else it
                            }

                            // Skip unlabeled layout/clickable wrappers with no useful identifier.
                            val rawId = if (label.isEmpty()) n.resourceId.take(32) else ""
                            val usefulId = if (rawId.isNotEmpty() && !noisyIdRegex.containsMatchIn(rawId)) rawId else ""
                            if (label.isEmpty() && !n.editable && !n.scrollable && usefulId.isEmpty()) {
                                skipped++
                                continue
                            }

                            val flags = buildList {
                                if (n.clickable) add("click")
                                if (n.editable) add("edit")
                                if (n.scrollable) add("scroll")
                            }.joinToString(",")

                            val line = buildString {
                                append('[').append(n.index).append(']')
                                if (flags.isNotEmpty()) append(" (").append(flags).append(')')
                                if (label.isNotEmpty()) {
                                    append(' ').append(label)
                                } else if (usefulId.isNotEmpty()) {
                                    append(" #").append(usefulId)
                                } else {
                                    append(' ').append(n.className)
                                }
                            }

                            if (lines.size >= maxLines || charCount + line.length + 1 > maxChars) {
                                truncated = true
                                break
                            }
                            lines.add(line)
                            charCount += line.length + 1
                        }

                        val note = when {
                            truncated -> "\n... (truncated, showing ${lines.size} of ${nodes.size} nodes)"
                            skipped > 0 -> "\n($skipped unlabeled nodes omitted)"
                            else -> ""
                        }
                        "App: $pkg\n${lines.joinToString("\n")}$note"
                    }
                }
            }

            "tap" -> {
                if (service == null) return "Enable Jarvis Accessibility Service first."
                val idx = if (args.has("index")) args.optInt("index") else null
                val x = if (args.has("x")) args.optDouble("x").toFloat() else null
                val y = if (args.has("y")) args.optDouble("y").toFloat() else null
                service.tapNodeOrPoint(idx, x, y)
            }

            "type_text" -> {
                if (service == null) return "Enable Jarvis Accessibility Service first."
                val idx = if (args.has("index")) args.optInt("index") else null
                val text = args.optString("text")
                val submit = args.optBoolean("submit", false)
                service.typeText(idx, text, submit)
            }

            "swipe" -> {
                if (service == null) return "Enable Jarvis Accessibility Service first."
                service.swipeDirection(args.optString("direction", "up"))
            }

            "global_action" -> {
                if (service == null) return "Enable Jarvis Accessibility Service first."
                service.performGlobal(args.optString("action", "BACK"))
            }

            "wait_seconds" -> {
                val sec = args.optDouble("seconds", 1.5).coerceIn(0.2, 10.0)
                delay((sec * 1000).toLong())
                "Waited ${sec}s."
            }

            else -> "Unsupported tool: $name"
        }
    }
}
