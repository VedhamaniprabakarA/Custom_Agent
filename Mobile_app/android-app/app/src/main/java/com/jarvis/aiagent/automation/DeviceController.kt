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

    fun openApp(context: Context, query: String): String {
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
                return "Opened $directPackage."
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
                return "Opened ${match.label} (${match.packageName})."
            }
        }

        return "Could not find installed app matching \"$raw\". Try list_apps first."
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
                } else {
                    "Installed apps (${apps.size}):\n" +
                        apps.take(120).joinToString("\n") { "${it.label} -> ${it.packageName}" }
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
                    val lines = nodes.take(120).map { n ->
                        val flags = buildList {
                            if (n.clickable) add("click")
                            if (n.editable) add("edit")
                            if (n.scrollable) add("scroll")
                        }.joinToString(",")
                        val label = listOf(n.text, n.contentDesc).filter { it.isNotEmpty() }.joinToString(" | ")
                        "[${n.index}] (${n.centerX},${n.centerY}) ${n.className}" +
                            (if (flags.isNotEmpty()) " [$flags]" else "") +
                            (if (n.resourceId.isNotEmpty()) " #${n.resourceId}" else "") +
                            ": ${label.ifEmpty { "(no text)" }}"
                    }
                    "Foreground app: $pkg\nVisible nodes (${nodes.size}, showing ${lines.size}):\n${lines.joinToString("\n")}"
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
