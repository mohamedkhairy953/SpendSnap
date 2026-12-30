package com.spendsnap.app.domain.parser

import com.spendsnap.app.domain.model.DefaultCategories
import com.spendsnap.app.domain.model.Expense
import com.spendsnap.app.domain.model.ExpenseCategory

data class ParsedExpense(
    val title: String,
    val amount: Double,
    val category: ExpenseCategory,
    val rawInput: String
)

data class CategorySuggestion(
    val category: ExpenseCategory,
    val willAutoCreate: Boolean = false
)

object SmartExpenseParser {

    private val numberRegex = Regex("""(?<![\p{L}\d])(\d{1,3}(?:,\d{3})+|\d+)(?:\.(\d{1,2}))?(?![\p{L}\d])""")

    private val leadingFillerRegex = Regex(
        pattern = """^(i\s+)?(just\s+)?(bought|spent|paid|got|ordered|purchased|had|buy|pay|spend)\s+""",
        option = RegexOption.IGNORE_CASE
    )

    private val arabicLeadingFillerRegex = Regex(
        pattern = """^(اشتريت|دفعت|صرفت|جبت|شريت|أكلت|اكلت|شربت)\s+"""
    )

    private val noiseCurrencyRegex = Regex(
        pattern = """(\$|€|£|﷼|(?<![\p{L}])(usd|eur|gbp|sar|aed|egp|le|l\.e\.|dollars?|bucks?|euros?|pounds?|riyals?|dirhams?)(?![\p{L}])|جنيه|جنيهات|ج\.م|مصري|ريال|ريالات|درهم|دراهم)""",
        option = RegexOption.IGNORE_CASE
    )

    private val trailingOrConnectorWords = setOf(
        "for", "on", "at", "about", "around", "was", "cost", "costs", "costing", "is",
        "with", "a", "an", "the", "my", "some",
        "ب", "بـ", "على", "في", "حوالي", "سعره", "بكام"
    )

    private val wordNumbers: Map<String, Double> = mapOf(
        "one" to 1.0, "two" to 2.0, "three" to 3.0, "four" to 4.0, "five" to 5.0,
        "six" to 6.0, "seven" to 7.0, "eight" to 8.0, "nine" to 9.0, "ten" to 10.0,
        "eleven" to 11.0, "twelve" to 12.0, "fifteen" to 15.0, "twenty" to 20.0,
        "twenty-five" to 25.0, "thirty" to 30.0, "forty" to 40.0, "fifty" to 50.0,
        "sixty" to 60.0, "seventy" to 70.0, "eighty" to 80.0, "ninety" to 90.0,
        "hundred" to 100.0, "thousand" to 1000.0
    )

    private val builtInCategoryKeywords: Map<String, List<String>> = mapOf(
        DefaultCategories.FOOD.id to listOf(
            "coffee", "latte", "espresso", "tea", "cafe", "starbucks", "dunkin", "breakfast",
            "lunch", "dinner", "burger", "pizza", "shawarma", "sushi", "chicken", "pasta",
            "sandwich", "snack", "cake", "dessert", "juice", "water", "drink", "restaurant",
            "food", "meal", "bakery", "ice cream", "koshary", "falafel", "taameya", "foul",
            "قهوة", "قهوه", "شاي", "نسكافيه", "فطار", "غداء", "غدا", "عشاء", "عشا",
            "مطعم", "برجر", "بيتزا", "شاورما", "كشري", "فول", "طعمية", "ساندوتش", "عصير", "أكل", "اكل", "حلويات"
        ),
        DefaultCategories.GROCERIES.id to listOf(
            "grocery", "groceries", "supermarket", "market", "milk", "bread", "eggs", "cheese",
            "fruits", "vegetables", "meat", "fish", "rice", "oil", "sugar", "carrefour",
            "spinneys", "hyper", "seoudi", "kazyon", "bim", "produce", "dairy",
            "سوبر ماركت", "سوبرماركت", "بقالة", "خضار", "فاكهة", "فواكه", "لبن", "حليب",
            "عيش", "خبز", "بيض", "جبنة", "جبنه", "لحمة", "فراخ", "سمك", "رز", "زيت", "سكر", "كارفور"
        ),
        DefaultCategories.TRANSPORT.id to listOf(
            "uber", "careem", "indrive", "didi", "taxi", "cab", "bus", "metro", "train",
            "subway", "fuel", "gas", "petrol", "benzin", "benzine", "parking", "toll",
            "flight", "ticket", "ride", "commute", "car wash", "maintenance", "tire",
            "أوبر", "اوبر", "كريم", "تاكسي", "مواصلات", "مترو", "أتوبيس", "اتوبيس",
            "ميكروباص", "بنزين", "سولار", "ركنة", "جراج", "تذكرة", "قطار", "طيران"
        ),
        DefaultCategories.BILLS.id to listOf(
            "bill", "bills", "electricity", "electric", "water bill", "gas bill", "internet",
            "wifi", "we ", "vodafone", "orange", "etisalat", "phone", "mobile", "recharge",
            "rent", "subscription", "netflix", "spotify", "icloud", "youtube", "insurance",
            "installment", "utility", "utilities",
            "فاتورة", "فاتوره", "كهرباء", "كهربا", "مياه", "ميه", "غاز", "نت", "انترنت",
            "إيجار", "ايجار", "شحن", "رصيد", "فودافون", "أورنج", "اتصالات", "اشتراك", "قسط"
        ),
        DefaultCategories.HEALTH.id to listOf(
            "pharmacy", "medicine", "meds", "doctor", "clinic", "hospital", "dentist",
            "lab", "test", "vitamin", "vitamins", "gym", "fitness", "therapy", "glasses",
            "صيدلية", "صيدليه", "دواء", "دوا", "علاج", "دكتور", "عيادة", "مستشفى", "تحليل", "أشعة", "جيم", "فيتامين"
        ),
        DefaultCategories.SHOPPING.id to listOf(
            "shirt", "shoes", "clothes", "jacket", "pants", "jeans", "dress", "bag",
            "amazon", "noon", "jumia", "mall", "electronics", "charger", "cable", "headphones",
            "laptop", "phone case", "watch", "gift", "perfume", "cosmetics", "skincare",
            "book", "books", "furniture", "ikea",
            "ملابس", "هدوم", "تيشيرت", "بنطلون", "جزمة", "حذاء", "شنطة", "أمازون", "امازون",
            "نون", "مول", "شاحن", "سماعة", "هدية", "برفان", "عطر", "كتاب", "أثاث"
        ),
        DefaultCategories.ENTERTAINMENT.id to listOf(
            "cinema", "movie", "movies", "concert", "game", "games", "playstation", "xbox",
            "steam", "bowling", "outing", "trip", "beach", "hotel", "club", "park", "event",
            "سينما", "فيلم", "ألعاب", "العاب", "بلايستيشن", "خروجة", "رحلة", "فندق", "نادي", "حفلة"
        )
    )

    fun parse(
        rawText: String,
        availableCategories: List<ExpenseCategory> = DefaultCategories.all,
        existingExpenses: List<Expense> = emptyList(),
        categoryOverride: ExpenseCategory? = null
    ): ParsedExpense? {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return null

        val normalizedDigits = normalizeArabicNumerals(trimmed)
        val workingText = noiseCurrencyRegex.replace(normalizedDigits, " ")

        val amountMatch = numberRegex.find(workingText)
        val amount: Double
        val textWithoutAmount: String

        if (amountMatch != null) {
            val numericStr = amountMatch.value.replace(",", "")
            amount = numericStr.toDoubleOrNull() ?: return null
            if (amount <= 0.0) return null
            textWithoutAmount = workingText.removeRange(amountMatch.range)
        } else {
            val wordAmount = extractWordNumber(workingText) ?: return null
            amount = wordAmount.first
            textWithoutAmount = wordAmount.second
        }

        val cleanedTitle = cleanTitle(textWithoutAmount)
        val finalTitle = cleanedTitle.ifBlank {
            categoryOverride?.displayName ?: "Spending"
        }

        val detectedCategory = categoryOverride ?: resolveAutoCategory(
            title = finalTitle,
            rawText = trimmed,
            availableCategories = availableCategories,
            existingExpenses = existingExpenses
        )

        return ParsedExpense(
            title = finalTitle,
            amount = roundToTwoDecimals(amount),
            category = detectedCategory,
            rawInput = trimmed
        )
    }

    fun resolveAutoCategory(
        title: String,
        rawText: String,
        availableCategories: List<ExpenseCategory> = DefaultCategories.all,
        existingExpenses: List<Expense> = emptyList()
    ): ExpenseCategory {
        val normalizedTitle = DefaultCategories.normalizeKey(title)
        if (normalizedTitle.isNotEmpty()) {
            // 1. Exact lowercased match against existing categories (including custom & auto-created)
            availableCategories.firstOrNull { it.id == normalizedTitle }?.let { return it }

            // 2. Preview auto-created category if another saved expense already has the same lowercased name
            val hasSameNameBefore = existingExpenses.any {
                DefaultCategories.normalizeKey(it.title) == normalizedTitle
            }
            if (hasSameNameBefore) {
                return DefaultCategories.resolve(title, availableCategories)
            }
        }

        // 3. Fallback to keyword classification
        return detectCategory("$rawText $title", availableCategories)
    }

    fun detectCategory(
        text: String,
        availableCategories: List<ExpenseCategory> = DefaultCategories.all
    ): ExpenseCategory {
        val lower = text.lowercase()

        // Prefer custom categories whose exact name appears as a word/substring in the input
        availableCategories
            .filter { it.isCustom && it.id.length >= 2 }
            .sortedByDescending { it.id.length }
            .firstOrNull { lower.contains(it.id) }
            ?.let { return it }

        var bestCategoryId = DefaultCategories.OTHER.id
        var bestScore = 0

        for ((categoryId, keywords) in builtInCategoryKeywords) {
            var score = 0
            for (keyword in keywords) {
                if (lower.contains(keyword)) {
                    score += if (keyword.length >= 5) 2 else 1
                }
            }
            if (score > bestScore) {
                bestScore = score
                bestCategoryId = categoryId
            }
        }
        return DefaultCategories.resolve(bestCategoryId, availableCategories)
    }

    fun suggestCategories(
        rawInput: String,
        availableCategories: List<ExpenseCategory> = DefaultCategories.all,
        existingExpenses: List<Expense> = emptyList(),
        limit: Int = 6
    ): List<CategorySuggestion> {
        val query = extractQueryFragment(rawInput)
        if (query.isEmpty()) return emptyList()

        val scored = LinkedHashMap<String, Pair<Int, CategorySuggestion>>()

        fun record(score: Int, suggestion: CategorySuggestion) {
            val existing = scored[suggestion.category.id]
            if (existing == null || score > existing.first) {
                scored[suggestion.category.id] = score to suggestion
            }
        }

        // 1. Match existing categories (custom & built-in) by name or shortName
        for (cat in availableCategories) {
            val key = cat.id
            val shortKey = DefaultCategories.normalizeKey(cat.shortName)
            val customBoost = if (cat.isCustom) 15 else 0
            when {
                key == query || shortKey == query -> record(120 + customBoost, CategorySuggestion(cat))
                key.startsWith(query) || shortKey.startsWith(query) -> record(95 + customBoost, CategorySuggestion(cat))
                key.contains(query) -> record(70 + customBoost, CategorySuggestion(cat))
            }
        }

        // 2. Match previously saved expense titles that would auto-create a category when repeated
        val seenNormalizedTitles = HashSet<String>()
        for (expense in existingExpenses) {
            val normTitle = DefaultCategories.normalizeKey(expense.title)
            if (normTitle.isEmpty() || !seenNormalizedTitles.add(normTitle)) continue
            if (availableCategories.any { it.id == normTitle }) continue

            val score = when {
                normTitle == query -> 110
                normTitle.startsWith(query) -> 85
                normTitle.contains(query) -> 60
                else -> 0
            }
            if (score > 0) {
                val previewCat = DefaultCategories.resolve(expense.title, availableCategories)
                record(score, CategorySuggestion(category = previewCat, willAutoCreate = true))
            }
        }

        // 3. Match built-in keywords (e.g. typing "lat" suggests Food & Drink via "latte")
        for ((categoryId, keywords) in builtInCategoryKeywords) {
            val keywordHit = keywords.any { kw ->
                kw.startsWith(query) || (query.length >= 3 && (kw.contains(query) || query.contains(kw)))
            }
            if (keywordHit) {
                val cat = DefaultCategories.resolve(categoryId, availableCategories)
                record(55, CategorySuggestion(cat))
            }
        }

        return scored.values
            .sortedWith(compareByDescending<Pair<Int, CategorySuggestion>> { it.first }
                .thenBy { it.second.category.displayName.lowercase() })
            .take(limit)
            .map { it.second }
    }

    internal fun extractQueryFragment(rawInput: String): String {
        val normalized = normalizeArabicNumerals(rawInput)
        val noCurrency = noiseCurrencyRegex.replace(normalized, " ")
        val noNumbers = numberRegex.replace(noCurrency, " ")
        return DefaultCategories.normalizeKey(cleanTitle(noNumbers))
    }

    internal fun normalizeArabicNumerals(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                '٠' -> sb.append('0')
                '١' -> sb.append('1')
                '٢' -> sb.append('2')
                '٣' -> sb.append('3')
                '٤' -> sb.append('4')
                '٥' -> sb.append('5')
                '٦' -> sb.append('6')
                '٧' -> sb.append('7')
                '٨' -> sb.append('8')
                '٩' -> sb.append('9')
                '٫' -> sb.append('.')
                '٬' -> sb.append(',')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun extractWordNumber(text: String): Pair<Double, String>? {
        val tokens = text.split(Regex("""\s+""")).filter { it.isNotBlank() }
        for (i in tokens.indices) {
            val clean = tokens[i].lowercase().trim(',', '.', '!', '?')
            val value = wordNumbers[clean]
            if (value != null) {
                val remaining = tokens.filterIndexed { idx, _ -> idx != i }.joinToString(" ")
                return value to remaining
            }
        }
        return null
    }

    private fun cleanTitle(raw: String): String {
        var s = raw
            .replace(Regex("""[,\-–—:;]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        s = leadingFillerRegex.replace(s, "").trim()
        s = arabicLeadingFillerRegex.replace(s, "").trim()

        val words = s.split(" ").filter { it.isNotBlank() }.toMutableList()
        while (words.isNotEmpty() && words.first().lowercase() in trailingOrConnectorWords) {
            words.removeAt(0)
        }
        while (words.isNotEmpty() && words.last().lowercase() in trailingOrConnectorWords) {
            words.removeAt(words.lastIndex)
        }

        val joined = words.joinToString(" ").trim()
        if (joined.isEmpty()) return ""

        val firstChar = joined[0]
        return if (firstChar in 'a'..'z') {
            firstChar.uppercaseChar() + joined.substring(1)
        } else {
            joined
        }
    }

    private fun roundToTwoDecimals(value: Double): Double =
        kotlin.math.round(value * 100.0) / 100.0
}
