package com.paisapulse.transaction

import com.paisapulse.domain.model.Category

/**
 * Local, rule-based category engine. A category is only assigned when exactly one category
 * has the strongest keyword match; otherwise [Category.OTHER]. User corrections (merchant rules)
 * take priority and are applied by the caller.
 */
class CategoryClassifier(
    private val rules: Map<Category, List<String>> = DEFAULT_RULES,
) {
    private val compiled: Map<Category, List<Regex>> = rules.mapValues { (_, words) ->
        words.map { Regex("""\b${Regex.escape(it)}\b""") }
    }

    fun classify(merchant: String?): Category {
        if (merchant.isNullOrBlank()) return Category.OTHER
        val normalized = merchant.lowercase().replace(Regex("""[^a-z0-9]+"""), " ").trim()
        val scores = compiled.mapValues { (_, regs) -> regs.count { it.containsMatchIn(normalized) } }
            .filterValues { it > 0 }
        if (scores.isEmpty()) return Category.OTHER
        val best = scores.maxOf { it.value }
        val winners = scores.filterValues { it == best }.keys
        return if (winners.size == 1) winners.first() else Category.OTHER
    }

    companion object {
        val DEFAULT_RULES: Map<Category, List<String>> = mapOf(
            Category.FOOD to listOf(
                "swiggy", "zomato", "restaurant", "restaurants", "cafe", "chai", "tea", "coffee", "pizza", "burger",
                "kfc", "mcdonalds", "dominos", "biryani", "bakery", "bakers", "food", "foods", "eats", "dhaba",
                "kitchen", "canteen", "juice", "sweets", "starbucks", "haldiram", "eatery", "tiffin", "mess",
            ),
            Category.GROCERIES to listOf(
                "bigbasket", "blinkit", "zepto", "instamart", "dmart", "grocery", "groceries", "kirana",
                "supermarket", "jiomart", "vegetables", "vegetable", "fruits", "dairy", "milk", "provision",
                "provisions", "general store", "reliance fresh", "more retail", "nature s basket",
            ),
            Category.TRANSPORT to listOf(
                "uber", "ola", "rapido", "metro", "fuel", "petrol", "diesel", "hpcl", "bpcl", "iocl",
                "indian oil", "fastag", "parking", "cab", "taxi", "toll", "namma yatri", "bmtc", "best bus",
            ),
            Category.SHOPPING to listOf(
                "amazon", "flipkart", "myntra", "ajio", "meesho", "nykaa", "fashion", "mall", "decathlon",
                "lifestyle", "pantaloons", "croma", "reliance digital", "ikea", "tata cliq", "store", "clothing",
            ),
            Category.BILLS to listOf(
                "electricity", "bescom", "tneb", "msedcl", "tata power", "water", "gas", "broadband", "airtel",
                "jio", "vodafone", "bsnl", "recharge", "dth", "tata play", "insurance", "rent", "lic", "bill",
                "bills", "postpaid", "prepaid", "maintenance", "society",
            ),
            Category.ENTERTAINMENT to listOf(
                "netflix", "hotstar", "prime video", "spotify", "bookmyshow", "pvr", "inox", "cinema",
                "cinemas", "movie", "movies", "gaming", "youtube", "jiocinema", "sonyliv", "zee5", "concert",
            ),
            Category.HEALTH to listOf(
                "pharmacy", "apollo", "medplus", "1mg", "pharmeasy", "netmeds", "hospital", "clinic",
                "diagnostic", "diagnostics", "lab", "labs", "doctor", "medical", "medicals", "chemist",
                "dental", "health", "gym", "fitness", "cult",
            ),
            Category.EDUCATION to listOf(
                "school", "college", "university", "course", "courses", "udemy", "coursera", "byjus",
                "unacademy", "tuition", "academy", "books", "book", "exam", "fees", "institute", "classes",
            ),
            Category.TRAVEL to listOf(
                "irctc", "makemytrip", "goibibo", "cleartrip", "airline", "airlines", "indigo", "air india",
                "vistara", "akasa", "spicejet", "redbus", "oyo", "airbnb", "yatra", "ixigo", "resort", "travels",
            ),
        )
    }
}
