package com.adrian.assistant.actions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import java.util.Locale

data class ContactMatch(val name: String, val number: String)

object ContactLookup {
    fun norm(s: String) = s.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

    fun hasPermission(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun find(context: Context, query: String): List<ContactMatch> {
        if (!hasPermission(context)) return emptyList()
        val tokens = query.split(Regex("\\s+")).map { norm(it) }.filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()
        val found = LinkedHashMap<String, ContactMatch>()
        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%${query.split(Regex("\\s+")).first()}%"),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { c ->
                val nameCol = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numCol = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (c.moveToNext()) {
                    val name = c.getString(nameCol) ?: continue
                    val number = c.getString(numCol) ?: continue
                    val n = norm(name)
                    if (tokens.all { n.contains(it) }) found.putIfAbsent(n + "|" + number.filter { it.isDigit() }.takeLast(9), ContactMatch(name, number))
                }
            }
        }
        val q = norm(query)
        return found.values.sortedWith(compareBy<ContactMatch>({ norm(it.name) != q }, { !norm(it.name).startsWith(q) }, { it.name.length }))
    }

    /** WhatsApp wants international digits only (no +). Returns null if the number can't be made international. */
    fun toWhatsAppNumber(context: Context, raw: String): String? {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        val iso = (tm?.simCountryIso?.takeIf { it.isNotBlank() }
            ?: tm?.networkCountryIso?.takeIf { it.isNotBlank() }
            ?: Locale.getDefault().country.takeIf { it.isNotBlank() }
            ?: "KE").uppercase(Locale.ROOT)
        val e164 = PhoneNumberUtils.formatNumberToE164(raw, iso)
        if (e164 != null) return e164.removePrefix("+")
        val digits = raw.filter { it.isDigit() }
        return if (raw.trim().startsWith("+") && digits.length >= 8) digits else null
    }
}

object WhatsAppActions {
    private val packages = listOf("com.whatsapp", "com.whatsapp.w4b")

    @Suppress("DEPRECATION")
    fun installedPackage(pm: PackageManager): String? =
        packages.firstOrNull { runCatching { pm.getPackageInfo(it, 0) }.isSuccess }

    /** Opens the chat with [number]; if [text] is given it is typed into the box but NOT sent. */
    fun chatIntent(pkg: String, number: String, text: String?): Intent {
        val uri = Uri.Builder().scheme("https").authority("wa.me").appendPath(number).apply {
            if (!text.isNullOrBlank()) appendQueryParameter("text", text)
        }.build()
        return Intent(Intent.ACTION_VIEW, uri).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** WhatsApp's own chat picker with the text pre-filled (works for groups too). */
    fun shareTextIntent(pkg: String, text: String): Intent =
        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            .setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun homeIntent(pm: PackageManager, pkg: String): Intent? =
        pm.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
}
