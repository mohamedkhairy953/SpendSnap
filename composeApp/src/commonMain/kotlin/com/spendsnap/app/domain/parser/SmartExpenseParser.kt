package com.spendsnap.app.domain.parser

import com.spendsnap.app.domain.model.ExpenseCategory
import com.spendsnap.app.domain.model.SupportedCurrency

data class ParsedExpense(
    val title: String,
    val amount: Double,
    val currency: SupportedCurrency,
    val category: ExpenseCategory,
    val rawInput: String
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

    private val trailingOrConnectorWords = setOf(
        "for", "on", "at", "about", "around", "was", "cost", "costs", "costing", "is",
        "with", "a", "an", "the", "my", "some",
        "ب", "بـ", "على", "في", "حوالي", "سعره", "بكام"
    )

    private val currencyTokens: List<Pair<Regex, SupportedCurrency>> = listOf(
        Regex("""(\$|(?<![\p{L}])(usd|dollars?|bucks?)(?![\p{L}]))""", RegexOption.IGNORE_CASE) to SupportedCurrency.USD,
        Regex("""(€|(?<![\p{L}])(eur|euros?)(?![\p{L}]))""", RegexOption.IGNORE_CASE) to SupportedCurrency.EUR,
        Regex("""(£|(?<![\p{L}])(gbp|pounds?\s*sterling)(?![\p{L}]))""", RegexOption.IGNORE_CASE) to SupportedCurrency.GBP,
        Regex("""(﷼|(?<![\p{L}])(sar|riyals?)(?![\p{L}])|ريال|ريالات)""", RegexOption.IGNORE_CASE) to SupportedCurrency.SAR,
        Regex("""((?<![\p{L}])(aed|dirhams?)(?![\p{L}])|درهم|دراهم)""", RegexOption.IGNORE_CASE) to SupportedCurrency.AED,
        Regex("""((?<![\p{L}])(egp|le|l\.e\.|pounds?)(?![\p{L}])|جنيه|جنيهات|ج\.م|مصري)""", RegexOption.IGNORE_CASE) to SupportedCurrency.EGP,
    )

    private val wordNumbers: Map<String, Double> = mapOf(
        "one" to 1.0, "two" to 2.0, "three" to 3.0, "four" to 4.0, "five" to 5.0,
        "six" to 6.0, "seven" to 7.0, "eight" to 8.0, "nine" to 9.0, "ten" to 10.0,
        "eleven" to 11.0, "twelve" to 12.0, "fifteen" to 15.0, "twenty" to 20.0,
        "twenty-five" to 25.0, "thirty" to 30.0, "forty" to 40.0, "fifty" to 50.0,
        "sixty" to 60.0, "seventy" to 70.0, "eighty" to 80.0, "ninety" to 90.0,
        "hundred" to 100.0, "thousand" to 1000.0
    )

    private val categoryKeywords: Map<ExpenseCategory, List<String>> = mapOf(
        ExpenseCategory.FOOD to listOf(
            "coffee", "latte", "espresso", "tea", "cafe", "starbucks", "dunkin", "breakfast",
            "lunch", "dinner", "burger", "pizza", "shawarma", "sushi", "chicken", "pasta",
            "sandwich", "snack", "cake", "dessert", "juice", "water", "drink", "restaurant",
            "food", "meal", "bakery", "ice cream", "koshary", "falafel", "taameya", "foul",
            "قهوة", "قهوه", "شاي", "نسكافيه", "فطار", "غداء", "غدا", "عشاء", "عشا",
            "مطعم", "برجر", "بيتزا", "شاورما", "كشري", "فول", "طعمية", "ساندوتش", "عصير", "أكل", "اكل", "حلويات"
        ),
        ExpenseCategory.GROCERIES to listOf(
            "grocery", "groceries", "supermarket", "market", "milk", "bread", "eggs", "cheese",
            "fruits", "vegetables", "meat", "fish", "rice", "oil", "sugar", "carrefour",
            "spinneys", "hyper", "seoudi", "kazyon", "bim", "produce", "dairy",
            "سوبر ماركت", "سوبرماركت", "بقالة", "خضار", "فاكهة", "فواكه", "لبن", "حليب",
            "عيش", "خبز", "بيض", "جبنة", "جبنه", "لحمة", "فراخ", "سمك", "رز", "زيت", "سكر", "كارفور"
        ),
        ExpenseCategory.TRANSPORT to listOf(
            "uber", "careem", "indrive", "didi", "taxi", "cab", "bus", "metro", "train",
            "subway", "fuel", "gas", "petrol", "benzin", "benzine", "parking", "toll",
            "flight", "ticket", "ride", "commute", "car wash", "maintenance", "tire",
            "أوبر", "اوبر", "كريم", "تاكسي", "مواصلات", "مترو", "أتوبيس", "اتوبيس",
            "ميكروباص", "بنزين", "سولار", "ركنة", "جراج", "تذكرة", "قطار", "طيران"
        ),
        ExpenseCategory.BILLS to listOf(
            "bill", "bills", "electricity", "electric", "water bill", "gas bill", "internet",
            "wifi", "we ", "vodafone", "orange", "etisalat", "phone", "mobile", "recharge",
            "rent", "subscription", "netflix", "spotify", "icloud", "youtube", "insurance",
            "installment", "utility", "utilities",
            "فاتورة", "فاتوره", "كهرباء", "كهربا", "مياه", "ميه", "غاز", "نت", "انترنت",
            "إيجار", "ايجار", "شحن", "رصيد", "فودافون", "أورنج", "اتصالات", "اشتراك", "قسط"
        ),
        ExpenseCategory.HEALTH to listOf(
            "pharmacy", "medicine", "meds", "doctor", "clinic", "hospital", "dentist",
            "lab", "test", "vitamin", "vitamins", "gym", "fitness", "therapy", "glasses",
            "صيدلية", "صيدليه", "دواء", "دوا", "علاج", "دكتور", "عيادة", "مستشفى", "تحليل", "أشعة", "جيم", "فيتامين"
        ),
        ExpenseCategory.SHOPPING to listOf(
            "shirt", "shoes", "clothes", "jacket", "pants", "jeans", "dress", "bag",
            "amazon", "noon", "jumia", "mall", "electronics", "charger", "cable", "headphones",
            "laptop", "phone case", "watch", "gift", "perfume", "cosmetics", "skincare",
            "book", "books", "furniture", "ikea",
            "ملابس", "هدوم", "تيشيرت", "بنطلون", "جزمة", "حذاء", "شنطة", "أمازون", "امازون",
            "نون", "مول", "شاحن", "سماعة", "هدية", "برفان", "عطر", "كتاب", "أثاث"
        ),
        ExpenseCategory.ENTERTAINMENT to listOf(
            "cinema", "movie", "movies", "concert", "game", "games", "playstation", "xbox",
            "steam", "bowling", "outing", "trip", "beach", "hotel", "club", "park", "event",
            "سينما", "فيلم", "ألعاب", "العاب", "بلايستيشن", "خروجة", "رحلة", "فندق", "نادي", "حفلة"
        )
    )

    fun parse(
        rawText: String,
        defaultCurrency: SupportedCurrency = SupportedCurrency.EGP,
        categoryOverride: ExpenseCategory? = null
    ): ParsedExpense? {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return null

        val normalizedDigits = normalizeArabicNumerals(trimmed)
        var detectedCurrency = defaultCurrency
        var workingText = normalizedDigits

        for ((regex, currency) in currencyTokens) {
            if (regex.containsMatchIn(workingText)) {
                detectedCurrency = currency
                workingText = regex.replace(workingText, " ")
                break
            }
        }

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
        val detectedCategory = categoryOverride ?: detectCategory("$trimmed $finalTitle")

        return ParsedExpense(
            title = finalTitle,
            amount = roundToTwoDecimals(amount),
            currency = detectedCurrency,
            category = detectedCategory,
            rawInput = trimmed
        )
    }

    fun detectCategory(text: String): ExpenseCategory {
        val lower = text.lowercase()
        var bestCategory = ExpenseCategory.OTHER
        var bestScore = 0

        for ((category, keywords) in categoryKeywords) {
            var score = 0
            for (keyword in keywords) {
                if (lower.contains(keyword)) {
                    score += if (keyword.length >= 5) 2 else 1
                }
            }
            if (score > bestScore) {
                bestScore = score
                bestCategory = category
            }
        }
        return bestCategory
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

        // Remove standalone Arabic prefix "ب" attached directly to nothing or trailing punctuation
        val joined = words.joinToString(" ").trim()
        if (joined.isEmpty()) return ""

        // Capitalize first Latin letter if applicable while leaving Arabic untouched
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
