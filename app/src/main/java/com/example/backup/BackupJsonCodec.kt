package com.example.backup

import com.example.data.AppDatabase
import com.example.data.AppSetting
import com.example.data.Category
import com.example.data.Debt
import com.example.data.Expense
import com.example.data.Party
import com.example.data.Payment
import com.example.data.TeamMember
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Manual JSON backup codec built on the platform `org.json` (no extra
 * serialization dependency). Every value is written and read field-by-field.
 *
 * Document shape:
 * ```
 * { "magic": "diwani-backup", "formatVersion": 1, "schemaVersion": 3,
 *   "databaseName": "diwaniDB", "createdAtUtc": "...Z", "appVersion": "1.098",
 *   "entities": ["parties", ...], "counts": {...}, "data": {...} }
 * ```
 *
 * Rules enforced on read:
 *  - required field missing or wrong type → reject; unknown extra fields inside
 *    a record are ignored; nullable field missing → null (never silent defaults);
 *  - unknown/duplicate table names in `entities`, `counts` or `data` → reject;
 *  - `counts` must match the actual array lengths; primary keys unique and >= 1;
 *  - `schemaVersion` must equal the live Room version (newer → "update the
 *    app", older → unsupported until a tested migration exists);
 *  - `pin_code` / `pin_enabled` are excluded on export **and** stripped on
 *    import so a restore can never overwrite the local PIN;
 *  - orphan logical relations are accepted but reported as warnings;
 *  - a leading UTF-8 BOM is accepted; content after the document is rejected.
 */
object BackupJsonCodec {

    const val MAGIC = "diwani-backup"
    const val FORMAT_VERSION = 1

    /** Hard cap on backup JSON size (32 MB, per the format spec). */
    const val MAX_JSON_BYTES = 32 * 1024 * 1024

    /** Hard cap on JSON nesting depth (guards deeply nested bombs). */
    const val MAX_NESTING_DEPTH = 32

    private val TABLE_KEYS = listOf(
        "parties", "debts", "payments", "expenses",
        "categories", "settings", "teamMembers"
    )

    /** Settings keys that must never travel inside a backup. */
    val EXCLUDED_SETTING_KEYS = setOf("pin_code", "pin_enabled")

    // ---- write ------------------------------------------------------------------

    /** Serializes [data] into the canonical JSON backup document. */
    fun encode(
        data: BackupData,
        schemaVersion: Int,
        appVersion: String,
        createdAtUtc: String
    ): String {
        // The PIN never leaves the device.
        val exportable = data.copy(
            settings = data.settings.filter { it.key !in EXCLUDED_SETTING_KEYS }
        )

        val root = JSONObject()
        root.put("magic", MAGIC)
        root.put("formatVersion", FORMAT_VERSION)
        root.put("schemaVersion", schemaVersion)
        root.put("databaseName", AppDatabase.DATABASE_NAME)
        root.put("createdAtUtc", createdAtUtc)
        root.put("appVersion", appVersion)

        val entities = JSONArray()
        TABLE_KEYS.forEach { entities.put(it) }
        root.put("entities", entities)

        val counts = JSONObject()
        exportable.recordCounts().forEach { (table, count) -> counts.put(table, count) }
        root.put("counts", counts)

        val tables = JSONObject()
        tables.put("parties", JSONArray().apply { exportable.parties.forEach { put(encodeParty(it)) } })
        tables.put("debts", JSONArray().apply { exportable.debts.forEach { put(encodeDebt(it)) } })
        tables.put("payments", JSONArray().apply { exportable.payments.forEach { put(encodePayment(it)) } })
        tables.put("expenses", JSONArray().apply { exportable.expenses.forEach { put(encodeExpense(it)) } })
        tables.put("categories", JSONArray().apply { exportable.categories.forEach { put(encodeCategory(it)) } })
        tables.put("settings", JSONArray().apply { exportable.settings.forEach { put(encodeSetting(it)) } })
        tables.put("teamMembers", JSONArray().apply { exportable.teamMembers.forEach { put(encodeTeamMember(it)) } })
        root.put("data", tables)

        // Optional compressed attachments (file name → Base64). Absent when empty
        // so files created before this feature keep their exact shape.
        if (data.attachments.isNotEmpty()) {
            val attachments = JSONObject()
            for ((name, base64) in data.attachments) {
                requireSafeAttachmentName(name)
                attachments.put(name, base64)
            }
            root.put("attachments", attachments)
        }

        val json = root.toString()
        if (json.toByteArray(Charsets.UTF_8).size > MAX_JSON_BYTES) {
            throw BackupException(BackupError.FILE_TOO_LARGE)
        }
        return json
    }

    // ---- read --------------------------------------------------------------------

    /** Parses and fully validates a JSON backup document. */
    fun decode(json: String, expectedSchemaVersion: Int): DecodedBackup {
        if (json.toByteArray(Charsets.UTF_8).size > MAX_JSON_BYTES) {
            throw BackupException(BackupError.FILE_TOO_LARGE)
        }
        // A leading UTF-8 BOM is tolerated, nothing else outside the document.
        val text = if (json.startsWith("\uFEFF")) json.substring(1) else json
        checkDepth(text)
        rejectDuplicateKeys(text)

        val root = try {
            val tokener = JSONTokener(text)
            val value = tokener.nextValue()
            if (tokener.nextClean() != '\u0000') {
                throw BackupException(BackupError.INVALID_JSON) // trailing content
            }
            value as? JSONObject ?: throw BackupException(BackupError.INVALID_JSON)
        } catch (e: JSONException) {
            throw BackupException(BackupError.INVALID_JSON)
        }

        if (root.opt("magic") != MAGIC) throw BackupException(BackupError.WRONG_MAGIC_JSON)

        val formatVersion = root.intOrNull("formatVersion")
            ?: throw BackupException(BackupError.INVALID_JSON)
        if (formatVersion != FORMAT_VERSION) {
            throw BackupException(BackupError.UNSUPPORTED_SCHEMA)
        }

        val schemaVersion = root.intOrNull("schemaVersion")
            ?: throw BackupException(BackupError.INVALID_JSON)
        when {
            // A file from a newer app: the user must update first.
            schemaVersion > expectedSchemaVersion ->
                throw BackupException(BackupError.SCHEMA_NEWER)
            // Older schema: no tested migration exists yet, so it is rejected
            // rather than guessed at. Extension point: add verified migrations
            // here and relax this branch when they are written and tested.
            schemaVersion < expectedSchemaVersion ->
                throw BackupException(BackupError.SCHEMA_OLDER)
        }

        val databaseName = root.strOrNull("databaseName")
            ?: throw BackupException(BackupError.INVALID_JSON)
        if (databaseName != AppDatabase.DATABASE_NAME) {
            throw BackupException(BackupError.WRONG_DATABASE_NAME)
        }

        // Required metadata: present with the right type or rejected.
        val createdAtUtc = root.strOrNull("createdAtUtc")
            ?: throw BackupException(BackupError.INVALID_JSON)
        val appVersion = root.strOrNull("appVersion")
            ?: throw BackupException(BackupError.INVALID_JSON)

        val entities = root.opt("entities") as? JSONArray
            ?: throw BackupException(BackupError.INVALID_JSON)
        val entityNames = (0 until entities.length()).map { index ->
            entities.opt(index) as? String
                ?: throw BackupException(BackupError.UNKNOWN_TABLE)
        }
        // Exactly the known tables, no duplicates, no unknowns.
        if (entityNames.size != TABLE_KEYS.size || entityNames.toSet() != TABLE_KEYS.toSet()) {
            throw BackupException(BackupError.UNKNOWN_TABLE)
        }

        val countsObject = root.opt("counts") as? JSONObject
            ?: throw BackupException(BackupError.INVALID_JSON)
        for (key in countsObject.keys()) {
            if (key !in TABLE_KEYS) throw BackupException(BackupError.UNKNOWN_TABLE)
        }
        val tables = root.opt("data") as? JSONObject
            ?: throw BackupException(BackupError.INVALID_JSON)
        for (key in tables.keys()) {
            if (key !in TABLE_KEYS) throw BackupException(BackupError.UNKNOWN_TABLE)
        }

        val parties = tableArray(tables, "parties").map { parseParty(it) }
        val debts = tableArray(tables, "debts").map { parseDebt(it) }
        val payments = tableArray(tables, "payments").map { parsePayment(it) }
        val expenses = tableArray(tables, "expenses").map { parseExpense(it) }
        val categories = tableArray(tables, "categories").map { parseCategory(it) }
        val settings = tableArray(tables, "settings").map { parseSetting(it) }
        val teamMembers = tableArray(tables, "teamMembers").map { parseTeamMember(it) }

        val data = BackupData(parties, debts, payments, expenses, categories, settings, teamMembers)

        // counts must match reality, table by table.
        val actual = data.recordCounts()
        for (key in TABLE_KEYS) {
            val declared = countsObject.intOrNull(key)
                ?: throw BackupException(BackupError.COUNT_MISMATCH)
            if (declared != actual[key]) throw BackupException(BackupError.COUNT_MISMATCH)
        }
        if (countsObject.length() != TABLE_KEYS.size) {
            throw BackupException(BackupError.COUNT_MISMATCH)
        }

        // Optional embedded attachments (file name → Base64). Files created
        // before this feature have no such key and decode to an empty map.
        val attachments = mutableMapOf<String, String>()
        if (root.has("attachments")) {
            val attachmentsObject = root.opt("attachments") as? JSONObject
                ?: throw BackupException(BackupError.INVALID_ATTACHMENT)
            for (name in attachmentsObject.keys()) {
                requireSafeAttachmentName(name)
                val base64 = attachmentsObject.opt(name) as? String
                    ?: throw BackupException(BackupError.INVALID_ATTACHMENT)
                val bytes = Base64Codec.decode(base64)
                    ?: throw BackupException(BackupError.INVALID_ATTACHMENT)
                if (bytes.isEmpty()) throw BackupException(BackupError.INVALID_ATTACHMENT)
                attachments[name] = base64
            }
        }

        // Primary keys must be unique and >= 1 (autoGenerate starts at 1).
        requireValidIds(parties.map { it.id }, "parties")
        requireValidIds(debts.map { it.id }, "debts")
        requireValidIds(payments.map { it.id }, "payments")
        requireValidIds(expenses.map { it.id }, "expenses")
        requireValidIds(categories.map { it.id }, "categories")
        requireValidIds(teamMembers.map { it.id }, "teamMembers")
        if (settings.map { it.key }.toSet().size != settings.size) {
            throw BackupException(BackupError.PRIMARY_KEY_CONFLICT)
        }

        // Logical relations: orphans are accepted but reported.
        val warnings = mutableSetOf<BackupWarning>()
        val partyIds = parties.map { it.id }.toSet()
        val debtIds = debts.map { it.id }.toSet()
        val categoryIds = categories.map { it.id }.toSet()
        if (debts.any { it.partyId !in partyIds } ||
            payments.any { it.debtId !in debtIds } ||
            expenses.any { it.categoryId != null && it.categoryId !in categoryIds }
        ) {
            warnings += BackupWarning.ORPHAN_RELATIONS
        }

        // Images referenced by debts/payments but not embedded in this file.
        // Only checked when the file carries an `attachments` section — older
        // files never embedded images at all and must not start warning.
        if (root.has("attachments")) {
            val referenced = buildSet {
                debts.forEach { debt -> attachmentName(debt.attachmentPath)?.let { add(it) } }
                payments.forEach { payment -> attachmentName(payment.attachmentPath)?.let { add(it) } }
            }
            if (referenced.any { it !in attachments }) {
                warnings += BackupWarning.ATTACHMENT_MISSING
            }
        }

        // The PIN never comes back from a file either.
        val sanitized = data.copy(
            settings = settings.filter { it.key !in EXCLUDED_SETTING_KEYS },
            attachments = attachments
        )
        return DecodedBackup(
            data = sanitized,
            warnings = warnings,
            createdAtUtc = createdAtUtc,
            appVersion = appVersion
        )
    }

    // ---- encoding ---------------------------------------------------------------

    private fun encodeParty(p: Party) = JSONObject().apply {
        put("id", p.id); put("name", p.name); put("phone", p.phone)
        put("partyType", p.partyType); put("createdAt", p.createdAt)
        put("preferredCurrency", p.preferredCurrency); put("shareCode", p.shareCode)
        put("isDeleted", p.isDeleted); putNullable("deletedAt", p.deletedAt)
    }

    private fun encodeDebt(d: Debt) = JSONObject().apply {
        put("id", d.id); put("partyId", d.partyId); put("type", d.type)
        putFinite("amount", d.amount); put("currency", d.currency); put("date", d.date)
        putNullable("dueDate", d.dueDate); putNullable("note", d.note)
        putNullable("collateral", d.collateral); putNullable("collateralType", d.collateralType)
        putNullable("collateralReturnedAt", d.collateralReturnedAt)
        putNullable("originalExchangeRate", d.originalExchangeRate)
        putNullable("reminderDate", d.reminderDate); putNullable("attachmentPath", d.attachmentPath)
        putNullable("recordedBy", d.recordedBy); put("isDeleted", d.isDeleted)
        putNullable("deletedAt", d.deletedAt)
    }

    private fun encodePayment(p: Payment) = JSONObject().apply {
        put("id", p.id); put("debtId", p.debtId); putFinite("amount", p.amount)
        put("date", p.date); putNullable("exchangeRate", p.exchangeRate)
        putNullable("recordedBy", p.recordedBy); putNullable("attachmentPath", p.attachmentPath)
    }

    private fun encodeExpense(e: Expense) = JSONObject().apply {
        put("id", e.id); putFinite("amount", e.amount); put("date", e.date)
        putNullable("categoryId", e.categoryId); putNullable("note", e.note)
    }

    private fun encodeCategory(c: Category) = JSONObject().apply {
        put("id", c.id); put("name", c.name)
    }

    private fun encodeSetting(s: AppSetting) = JSONObject().apply {
        put("key", s.key); put("value", s.value)
    }

    private fun encodeTeamMember(t: TeamMember) = JSONObject().apply {
        put("id", t.id); put("name", t.name); put("email", t.email)
        put("role", t.role); put("isActive", t.isActive); put("createdAt", t.createdAt)
    }

    private fun JSONObject.putNullable(name: String, value: Long?) {
        if (value == null) put(name, JSONObject.NULL) else put(name, value)
    }

    private fun JSONObject.putNullable(name: String, value: Int?) {
        if (value == null) put(name, JSONObject.NULL) else put(name, value)
    }

    private fun JSONObject.putNullable(name: String, value: Double?) {
        if (value == null) put(name, JSONObject.NULL) else put(name, value)
    }

    private fun JSONObject.putNullable(name: String, value: String?) {
        if (value == null) put(name, JSONObject.NULL) else put(name, value)
    }

    private fun JSONObject.putFinite(name: String, value: Double) {
        // JSON has no representation for these; they must never be written.
        if (!value.isFinite()) throw BackupException(BackupError.INVALID_JSON)
        put(name, value)
    }

    // ---- decoding helpers --------------------------------------------------------

    /**
     * An embedded attachment key must be a plain file name: no directories,
     * no traversal, no control characters. Guards restore-time writes to
     * `filesDir/attachments/` against path tricks in a crafted file.
     */
    private fun requireSafeAttachmentName(name: String) {
        val safe = name.isNotEmpty() &&
            name.length <= 255 &&
            name != "." && name != ".." &&
            !name.contains('/') && !name.contains('\\') &&
            name.none { it.code < 32 }
        if (!safe) throw BackupException(BackupError.INVALID_ATTACHMENT)
    }

    /** Mirrors `AttachmentStore.fileName`: keep the base name of a stored path. */
    private fun attachmentName(path: String?): String? =
        path?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.substringAfterLast('/')
            ?.takeIf { it.isNotEmpty() }

    private fun tableArray(tables: JSONObject, key: String): List<JSONObject> {
        if (!tables.has(key)) throw BackupException(BackupError.MISSING_TABLE)
        val array = tables.opt(key) as? JSONArray
            ?: throw BackupException(BackupError.INVALID_JSON)
        return (0 until array.length()).map { index ->
            array.opt(index) as? JSONObject
                ?: throw BackupException(BackupError.INVALID_JSON)
        }
    }

    private fun requireValidIds(ids: List<Int>, table: String) {
        if (ids.any { it < 1 }) throw BackupException(BackupError.INVALID_ID)
        if (ids.toSet().size != ids.size) {
            throw BackupException(BackupError.PRIMARY_KEY_CONFLICT)
        }
    }

    /** Returns the raw value, distinguishing absent from JSON null. */
    private fun JSONObject.raw(name: String): Any? {
        if (!has(name)) return null
        val value = get(name)
        return if (value === JSONObject.NULL) null else value
    }

    // Optional-but-typed readers: absent (or JSON null) falls back to the
    // default, but a present value of the wrong type is always rejected.
    private fun JSONObject.strOrNull(name: String): String? = when (val value = raw(name)) {
        null -> null
        is String -> value
        else -> throw BackupException(BackupError.INVALID_JSON)
    }

    private fun JSONObject.intOrNull(name: String): Int? = when (val value = raw(name)) {
        null -> null
        is Int -> value
        is Long -> value.toIntStrict()
        is Double -> value.toIntStrict()
        else -> throw BackupException(BackupError.INVALID_JSON)
    }

    private fun JSONObject.longOrNull(name: String): Long? = when (val value = raw(name)) {
        null -> null
        is Int -> value.toLong()
        is Long -> value
        is Double -> value.toLongStrict()
        else -> throw BackupException(BackupError.INVALID_JSON)
    }

    private fun JSONObject.doubleOrNull(name: String): Double? = when (val value = raw(name)) {
        null -> null
        is Int -> value.toDouble()
        is Long -> value.toDouble()
        is Double -> if (value.isFinite()) value
        else throw BackupException(BackupError.INVALID_JSON)
        else -> throw BackupException(BackupError.INVALID_JSON)
    }

    private fun JSONObject.boolOrNull(name: String): Boolean? = when (val value = raw(name)) {
        null -> null
        is Boolean -> value
        else -> throw BackupException(BackupError.INVALID_JSON)
    }

    private fun Long.toIntStrict(): Int =
        if (this in Int.MIN_VALUE..Int.MAX_VALUE) toInt()
        else throw BackupException(BackupError.INVALID_JSON)

    private fun Double.toLongStrict(): Long =
        if (isFinite() && this % 1.0 == 0.0) toLong()
        else throw BackupException(BackupError.INVALID_JSON)

    private fun Double.toIntStrict(): Int =
        if (isFinite() && this % 1.0 == 0.0 && this in Int.MIN_VALUE.toDouble()..Int.MAX_VALUE.toDouble()) toInt()
        else throw BackupException(BackupError.INVALID_JSON)

    // Required-field readers: absent or JSON null is always a hard error.
    private fun JSONObject.reqStr(name: String): String =
        strOrNull(name) ?: throw BackupException(BackupError.INVALID_JSON)

    private fun JSONObject.reqInt(name: String): Int =
        intOrNull(name) ?: throw BackupException(BackupError.INVALID_JSON)

    private fun JSONObject.reqDouble(name: String): Double =
        doubleOrNull(name) ?: throw BackupException(BackupError.INVALID_JSON)

    private fun JSONObject.optStr(name: String, default: String): String =
        strOrNull(name) ?: default

    private fun JSONObject.optLong(name: String, default: () -> Long): Long =
        longOrNull(name) ?: default()

    private fun JSONObject.optBool(name: String, default: Boolean): Boolean =
        boolOrNull(name) ?: default

    // ---- table parsers -----------------------------------------------------------

    private fun parseParty(o: JSONObject) = Party(
        id = o.reqInt("id"),
        name = o.reqStr("name"),
        phone = o.optStr("phone", ""),
        partyType = o.optStr("partyType", "customer"),
        createdAt = o.optLong("createdAt") { System.currentTimeMillis() },
        preferredCurrency = o.optStr("preferredCurrency", "USD"),
        shareCode = o.optStr("shareCode", ""),
        isDeleted = o.optBool("isDeleted", false),
        deletedAt = o.longOrNull("deletedAt")
    )

    private fun parseDebt(o: JSONObject) = Debt(
        id = o.reqInt("id"),
        partyId = o.reqInt("partyId"),
        type = o.reqStr("type"),
        amount = o.reqDouble("amount"),
        currency = o.reqStr("currency"),
        date = o.optLong("date") { System.currentTimeMillis() },
        dueDate = o.longOrNull("dueDate"),
        note = o.strOrNull("note"),
        collateral = o.strOrNull("collateral"),
        collateralType = o.strOrNull("collateralType"),
        collateralReturnedAt = o.longOrNull("collateralReturnedAt"),
        originalExchangeRate = o.doubleOrNull("originalExchangeRate"),
        reminderDate = o.longOrNull("reminderDate"),
        attachmentPath = o.strOrNull("attachmentPath"),
        recordedBy = o.strOrNull("recordedBy"),
        isDeleted = o.optBool("isDeleted", false),
        deletedAt = o.longOrNull("deletedAt")
    )

    private fun parsePayment(o: JSONObject) = Payment(
        id = o.reqInt("id"),
        debtId = o.reqInt("debtId"),
        amount = o.reqDouble("amount"),
        date = o.optLong("date") { System.currentTimeMillis() },
        exchangeRate = o.doubleOrNull("exchangeRate"),
        recordedBy = o.strOrNull("recordedBy"),
        attachmentPath = o.strOrNull("attachmentPath")
    )

    private fun parseExpense(o: JSONObject) = Expense(
        id = o.reqInt("id"),
        amount = o.reqDouble("amount"),
        date = o.optLong("date") { System.currentTimeMillis() },
        categoryId = o.intOrNull("categoryId"),
        note = o.strOrNull("note")
    )

    private fun parseCategory(o: JSONObject) = Category(
        id = o.reqInt("id"),
        name = o.reqStr("name")
    )

    private fun parseSetting(o: JSONObject) = AppSetting(
        key = o.reqStr("key"),
        value = o.reqStr("value")
    )

    private fun parseTeamMember(o: JSONObject) = TeamMember(
        id = o.reqInt("id"),
        name = o.reqStr("name"),
        email = o.optStr("email", ""),
        role = o.optStr("role", "member"),
        isActive = o.optBool("isActive", false),
        createdAt = o.optLong("createdAt") { System.currentTimeMillis() }
    )

    // ---- guards -------------------------------------------------------------------

    /** Rejects documents nested deeper than [MAX_NESTING_DEPTH]. */
    private fun checkDepth(json: String) {
        var depth = 0
        var inString = false
        var escaped = false
        for (char in json) {
            if (escaped) {
                escaped = false
                continue
            }
            when {
                inString && char == '\\' -> escaped = true
                char == '"' -> inString = !inString
                inString -> Unit
                char == '{' || char == '[' -> {
                    depth++
                    if (depth > MAX_NESTING_DEPTH) {
                        throw BackupException(BackupError.INVALID_JSON)
                    }
                }
                char == '}' || char == ']' -> depth--
            }
        }
    }

    // States of an object scope while scanning raw text.
    private const val STATE_NONE = 0
    private const val STATE_NEED_KEY = 1
    private const val STATE_NEED_COLON = 2
    private const val STATE_NEED_VALUE = 3
    private const val STATE_DONE_VALUE = 4

    private class JsonScope(val isObject: Boolean) {
        var state: Int = if (isObject) STATE_NEED_KEY else STATE_NONE
        val keys = HashSet<String>()
    }

    /**
     * Rejects duplicate keys inside any object of the raw document. The
     * platform `org.json` silently keeps the last duplicate, which would let a
     * tampered file hide rows from the `counts` cross-check.
     */
    private fun rejectDuplicateKeys(text: String) {
        val stack = ArrayDeque<JsonScope>()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c <= ' ' -> i++
                c == '{' -> {
                    stack.addLast(JsonScope(isObject = true)); i++
                }
                c == '[' -> {
                    stack.addLast(JsonScope(isObject = false)); i++
                }
                c == '}' || c == ']' -> {
                    if (stack.removeLastOrNull() == null) {
                        throw BackupException(BackupError.INVALID_JSON)
                    }
                    val parent = stack.lastOrNull()
                    if (parent != null && parent.isObject && parent.state == STATE_NEED_VALUE) {
                        parent.state = STATE_DONE_VALUE
                    }
                    i++
                }
                c == '"' -> {
                    val parsed = readJsonString(text, i)
                        ?: throw BackupException(BackupError.INVALID_JSON)
                    val top = stack.lastOrNull()
                    if (top != null && top.isObject) {
                        when (top.state) {
                            STATE_NEED_KEY -> {
                                if (!top.keys.add(parsed.first)) {
                                    throw BackupException(BackupError.INVALID_JSON)
                                }
                                top.state = STATE_NEED_COLON
                            }
                            STATE_NEED_VALUE -> top.state = STATE_DONE_VALUE
                        }
                    }
                    i = parsed.second
                }
                c == ':' -> {
                    val top = stack.lastOrNull()
                    if (top != null && top.isObject && top.state == STATE_NEED_COLON) {
                        top.state = STATE_NEED_VALUE
                    }
                    i++
                }
                c == ',' -> {
                    val top = stack.lastOrNull()
                    if (top != null && top.isObject) top.state = STATE_NEED_KEY
                    i++
                }
                else -> {
                    val top = stack.lastOrNull()
                    if (top != null && top.isObject && top.state == STATE_NEED_VALUE) {
                        top.state = STATE_DONE_VALUE
                    }
                    i++
                }
            }
        }
    }

    /** Reads the string starting at [start] (the opening quote); null = malformed. */
    private fun readJsonString(text: String, start: Int): Pair<String, Int>? {
        val builder = StringBuilder()
        var i = start + 1
        while (i < text.length) {
            val c = text[i]
            when {
                c == '"' -> return builder.toString() to (i + 1)
                c == '\\' -> {
                    if (i + 1 >= text.length) return null
                    when (val escape = text[i + 1]) {
                        '"', '\\', '/' -> { builder.append(escape); i += 2 }
                        'b' -> { builder.append('\b'); i += 2 }
                        'f' -> { builder.append('\u000C'); i += 2 }
                        'n' -> { builder.append('\n'); i += 2 }
                        'r' -> { builder.append('\r'); i += 2 }
                        't' -> { builder.append('\t'); i += 2 }
                        'u' -> {
                            if (i + 5 >= text.length) return null
                            val code = text.substring(i + 2, i + 6).toIntOrNull(16) ?: return null
                            builder.append(code.toChar())
                            i += 6
                        }
                        else -> return null
                    }
                }
                else -> {
                    builder.append(c)
                    i++
                }
            }
        }
        return null
    }

    /** Formats an epoch millis timestamp as ISO-8601 UTC (no java.time: minSdk 24). */
    fun formatUtc(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(millis))
}
