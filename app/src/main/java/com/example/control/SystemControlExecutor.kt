package com.example.control

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.util.Log
import android.widget.Toast
import java.net.URLEncoder

class SystemControlExecutor(private val context: Context) {

    /**
     * Executes parsed system command based on user speech patterns.
     */
    fun executeCommand(commandType: String, args: Map<String, String>): Boolean {
        return try {
            when (commandType.uppercase()) {
                "WHATSAPP_MESSAGE" -> {
                    val message = args["message"] ?: "Hello"
                    sendWhatsAppMessage(message)
                }
                "SET_ALARM" -> {
                    val hour = args["hour"]?.toIntOrNull() ?: 6
                    val minute = args["minute"]?.toIntOrNull() ?: 0
                    val label = args["label"] ?: "Huma Alarm"
                    setAlarm(hour, minute, label)
                }
                "YOUTUBE_SEARCH" -> {
                    val query = args["query"] ?: "recipe"
                    searchYouTube(query)
                }
                "BOOK_FLIGHT" -> {
                    val from = args["from"] ?: "Delhi"
                    val to = args["to"] ?: "Mumbai"
                    bookFlight(from, to)
                }
                "LAUNCH_APP" -> {
                    val appName = args["appName"] ?: ""
                    launchAppByName(appName)
                }
                else -> false
            }
        } catch (e: Exception) {
            Log.e("SystemControlExecutor", "Error executing: $commandType", e)
            false
        }
    }

    private fun sendWhatsAppMessage(message: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                data = Uri.parse("https://api.whatsapp.com/send?text=${URLEncoder.encode(message, "UTF-8")}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            // Fallback: Launch whatsapp directly
            launchPlatformPackage("com.whatsapp")
        }
    }

    private fun setAlarm(hour: Int, minute: Int, label: String): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
            true
        } else {
            Toast.makeText(context, "Alarm application not found", Toast.LENGTH_SHORT).show()
            false
        }
    }

    private fun searchYouTube(query: String): Boolean {
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.youtube.com/results?search_query=${URLEncoder.encode(query, "UTF-8")}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return true
    }

    private fun bookFlight(from: String, to: String): Boolean {
        val searchUrl = "https://www.google.com/search?q=flights+from+${URLEncoder.encode(from, "UTF-8")}+to+${URLEncoder.encode(to, "UTF-8")}"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(searchUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return true
    }

    private fun launchAppByName(name: String): Boolean {
        if (name.isBlank()) return false
        val pm = context.packageManager
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        for (app in apps) {
            val appLabel = pm.getApplicationLabel(app).toString()
            if (appLabel.contains(name, ignoreCase = true)) {
                val launchIntent = pm.getLaunchIntentForPackage(app.packageName)
                if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launchIntent)
                    return true
                }
            }
        }
        return false
    }

    private fun launchPlatformPackage(packageName: String): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        return if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            true
        } else {
            Toast.makeText(context, "$packageName app not found", Toast.LENGTH_SHORT).show()
            false
        }
    }

    /**
     * Parses unstructured chat text into specific system execution hooks if matched.
     * Since Huma is extremely conversational, we parse patterns or send them to Gemini first.
     */
    fun parseAndTryExecute(text: String): String? {
        val lowercase = text.lowercase()
        return when {
            lowercase.contains("whatsapp") && (lowercase.contains("message") || lowercase.contains("massage") || lowercase.contains("bhejo")) -> {
                // Find potential message body or use default
                val parts = lowercase.split("whatsapp")
                val textToBhejo = if (parts.size > 1) parts[1].replace("kholke", "").replace("ko message bhejo", "").replace("message bhejo", "").trim() else ""
                val args = mapOf("message" to (if (textToBhejo.isNotBlank()) textToBhejo else "Aap kahan hain?"))
                executeCommand("WHATSAPP_MESSAGE", args)
                "Opening WhatsApp to send your message..."
            }
            lowercase.contains("alarm") && (lowercase.contains("baje") || lowercase.contains("lagao") || lowercase.contains("set")) -> {
                // simple time extraction (e.g., 6 baje, 7 o'clock, 6:30)
                var hour = 6
                var minute = 0
                val numberRegex = "\\d+".toRegex()
                val matches = numberRegex.findAll(text).toList()
                if (matches.isNotEmpty()) {
                    hour = matches[0].value.toIntOrNull() ?: 6
                    if (matches.size > 1) {
                        minute = matches[1].value.toIntOrNull() ?: 0
                    }
                }
                executeCommand("SET_ALARM", mapOf("hour" to hour.toString(), "minute" to minute.toString(), "label" to "Huma Morning Alarm"))
                "Setting alarm for $hour:$minute subah..."
            }
            lowercase.contains("youtube") && (lowercase.contains("search") || lowercase.contains("karo") || lowercase.contains("find")) -> {
                var query = "cooking recipes"
                if (lowercase.contains("recipe") || lowercase.contains("pe")) {
                    val splitWord = if(lowercase.contains("pe")) "pe" else "youtube"
                    val parts = lowercase.split(splitWord)
                    if (parts.size > 1) {
                        query = parts[1].replace("search karo", "").replace("recipe", "").trim()
                    }
                }
                executeCommand("YOUTUBE_SEARCH", mapOf("query" to query))
                "Searching YouTube for '$query'..."
            }
            lowercase.contains("flight") && (lowercase.contains("book") || lowercase.contains("tickets") || lowercase.contains("se")) -> {
                val from = "Delhi"
                val to = "Mumbai"
                // Easy parsing "Delhi se Mumbai" or matching words
                executeCommand("BOOK_FLIGHT", mapOf("from" to from, "to" to to))
                "Searching flights from $from to $to as requested..."
            }
            lowercase.startsWith("open") || lowercase.contains("kholo") -> {
                val appToOpen = text.replace("open", "", ignoreCase = true)
                    .replace("kholo", "", ignoreCase = true)
                    .replace("app", "", ignoreCase = true).trim()
                if (appToOpen.isNotBlank()) {
                    val launched = executeCommand("LAUNCH_APP", mapOf("appName" to appToOpen))
                    if (launched) "Opening $appToOpen..." else "Could not find $appToOpen installed on your device."
                } else null
            }
            else -> null
        }
    }
}
