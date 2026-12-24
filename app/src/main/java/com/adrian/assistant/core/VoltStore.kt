package com.adrian.assistant.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class VoltTransaction(
    val id: String,
    val type: String,
    val amount: Double,
    val counterparty: String,
    val account: String,
    val date: String,
    val time: String,
    val balance: Double?,
    val fee: Double
)

/** Parses only structured M-PESA confirmation fields; promotional daily limits and URLs are ignored. */
object MpesaParser {
    private val idRx = Regex("""\b([A-Z0-9]{8,12})\s+Confirmed\.""", RegexOption.IGNORE_CASE)
    private val amountRx = Regex("""Confirmed\.\s*Ksh\s*([\d,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)
    private val sentRx = Regex("""sent to\s+(.+?)\s+for account\s+([A-Za-z0-9-]+)\s+on\s+(\d{1,2}/\d{1,2}/\d{2,4})\s+at\s+(\d{1,2}:\d{2}\s*[AP]M)""", RegexOption.IGNORE_CASE)
    private val receivedRx = Regex("""received from\s+(.+?)\s+on\s+(\d{1,2}/\d{1,2}/\d{2,4})\s+at\s+(\d{1,2}:\d{2}\s*[AP]M)""", RegexOption.IGNORE_CASE)
    private val balanceRx = Regex("""New M-PESA balance is\s*Ksh\s*([\d,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)
    private val feeRx = Regex("""Transaction cost,\s*Ksh\s*([\d,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)

    fun parse(raw: String): VoltTransaction? {
        val id = idRx.find(raw)?.groupValues?.get(1) ?: return null
        val amount = amountRx.find(raw)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() ?: return null
        val sent = sentRx.find(raw)
        val received = receivedRx.find(raw)
        val kind: String
        val party: String
        val account: String
        val date: String
        val time: String
        if (sent != null) {
            kind = "Sent"; party = sent.groupValues[1].trim(); account = sent.groupValues[2]
            date = sent.groupValues[3]; time = sent.groupValues[4]
        } else if (received != null) {
            kind = "Received"; party = received.groupValues[1].trim(); account = ""
            date = received.groupValues[2]; time = received.groupValues[3]
        } else return null
        val balance = balanceRx.find(raw)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
        val fee = feeRx.find(raw)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() ?: 0.0
        return VoltTransaction(id, kind, amount, party, account, date, time, balance, fee)
    }

    /** Notification Centre deliberately omits the balance, fee, daily limit and links. */
    fun notificationSummary(raw: String): String {
        val id = idRx.find(raw)?.groupValues?.get(1) ?: return raw
        val amount = amountRx.find(raw)?.groupValues?.get(1) ?: return raw
        val sent = sentRx.find(raw)
        val received = receivedRx.find(raw)
        return when {
            sent != null -> "$id Confirmed. Ksh$amount sent to ${sent.groupValues[1].trim()} for account ${sent.groupValues[2]} on ${sent.groupValues[3]} at ${sent.groupValues[4]}."
            received != null -> "$id Confirmed. Ksh$amount received from ${received.groupValues[1].trim()} on ${received.groupValues[2]} at ${received.groupValues[3]}."
            else -> "$id Confirmed. Ksh$amount transaction."
        }
    }
}

class VoltStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("adrian_volt", Context.MODE_PRIVATE)
    fun all(): List<VoltTransaction> = runCatching {
        val encrypted = prefs.getString("transactions", "").orEmpty()
        if (encrypted.isBlank()) emptyList() else {
            val a = JSONArray(AdrianSecretVault.decrypt(encrypted))
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                VoltTransaction(o.getString("id"), o.getString("type"), o.getDouble("amount"),
                    o.getString("counterparty"), o.optString("account"), o.getString("date"),
                    o.getString("time"), if (o.isNull("balance")) null else o.optDouble("balance"),
                    o.optDouble("fee", 0.0))
            }
        }
    }.getOrDefault(emptyList())

    @Synchronized fun add(tx: VoltTransaction): Boolean {
        val current = all()
        if (current.any { it.id.equals(tx.id, true) }) return false
        persist(current + tx, tx.balance)
        return true
    }

    @Synchronized fun delete(id: String) {
        val remaining = all().filterNot { it.id == id }
        val lastBal = remaining.lastOrNull { it.balance != null }?.balance
        persist(remaining, lastBal, forceBalance = true)
    }

    private fun persist(items: List<VoltTransaction>, latestBal: Double?, forceBalance: Boolean = false) {
        val a = JSONArray()
        items.takeLast(2000).forEach { t ->
            a.put(JSONObject().put("id", t.id).put("type", t.type).put("amount", t.amount)
                .put("counterparty", t.counterparty).put("account", t.account).put("date", t.date)
                .put("time", t.time).put("balance", t.balance ?: JSONObject.NULL).put("fee", t.fee))
        }
        val edit = prefs.edit().putString("transactions", AdrianSecretVault.encrypt(a.toString()))
        if (latestBal != null) edit.putFloat("latest_balance", latestBal.toFloat())
        else if (forceBalance) edit.remove("latest_balance")
        edit.apply()
    }

    fun exportCsv(): String {
        val sb = StringBuilder("Transaction ID,Type,Amount (KSh),Counterparty,Account,Date,Time,Fee (KSh),Balance (KSh)\n")
        all().forEach { t ->
            fun esc(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
            sb.append("${esc(t.id)},${esc(t.type)},${t.amount},${esc(t.counterparty)},${esc(t.account)},${esc(t.date)},${esc(t.time)},${t.fee},${t.balance ?: ""}\n")
        }
        return sb.toString()
    }

    fun latestBalance(): Double? = if (prefs.contains("latest_balance")) prefs.getFloat("latest_balance", 0f).toDouble() else null

    fun clear() { prefs.edit().remove("transactions").remove("latest_balance").apply() }
    companion object {
        @Volatile private var instance: VoltStore? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: VoltStore(context).also { instance = it }
        }
    }
}
