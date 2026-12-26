package com.paisaflow.app.data.sms

import com.paisaflow.app.data.model.FlowCategory
import com.paisaflow.app.data.model.TransactionType
import java.util.Locale

/**
 * Classifies transactions into Indian personal-finance categories using
 * user-learned merchant rules first, then merchant/UPI/body keyword heuristics.
 */
object TransactionCategorizer {

    private val categoryKeywords: List<Pair<FlowCategory, List<String>>> = listOf(
        FlowCategory.REFUND to listOf(
            "refund", "cashback", "cash back", "reversal", "reversed", "reward credited",
            "chargeback", "refunded"
        ),
        FlowCategory.SALARY to listOf(
            "salary", "payroll", "stipend", "bonus", "dividend", "interest credited",
            "int.pd", "int pd", "neft cr salary", "sal cr", "freelance", "reimbursement"
        ),
        FlowCategory.INVESTMENTS to listOf(
            "groww", "zerodha", "upstox", "kuvera", "indmoney", "angel one", "angelone",
            "mutual fund", "mf purchase", "sip", "coin", "bse star", "nse", "iccl",
            "ppf", "nps", "epfo", "fixed deposit", "recurring deposit", "smallcase",
            "etmoney", "paytm money", "scapia invest", "hdfc sec", "icici direct"
        ),
        FlowCategory.GROCERIES to listOf(
            "blinkit", "zepto", "instamart", "swiggy instamart", "bigbasket", "bbdaily",
            "dmart", "d-mart", "reliance fresh", "reliance smart", "smart bazaar",
            "more supermarket", "jiomart", "nature's basket", "spencer", "star bazaar",
            "kirana", "supermarket", "grocer", "vegetable", "sabzi", "milkbasket",
            "country delight", "amul", "mother dairy", "freshmart", "ratnadeep"
        ),
        FlowCategory.FOOD to listOf(
            "swiggy", "zomato", "dominos", "domino's", "pizza hut", "mcdonald", "kfc",
            "burger king", "subway", "starbucks", "cafe coffee day", "ccd", "barista",
            "third wave", "blue tokai", "chaayos", "chai point", "haldiram", "bikanervala",
            "barbeque nation", "eatsure", "behrouz", "faasos", "ovenstory", "box8",
            "restaurant", "cafe", "bakery", "bakers", "sweet", "biryani", "kitchen",
            "dhaba", "food", "dining", "bistro", "tea stall", "chai", "coffee",
            "tiffin", "canteen", "krispy kreme", "baskin", "ice cream", "magicpin"
        ),
        FlowCategory.TRANSPORT to listOf(
            "uber", "ola", "rapido", "namma yatri", "blu smart", "blusmart", "indrive",
            "irctc", "railways", "metro", "dmrc", "bmrc", "redbus", "abhibus",
            "makemytrip", "mmt", "goibibo", "easemytrip", "cleartrip", "ixigo",
            "indigo", "air india", "vistara", "spicejet", "akasa", "airport",
            "petrol", "diesel", "fuel", "hpcl", "bpcl", "iocl", "indianoil",
            "indian oil", "bharat petroleum", "hindustan petroleum", "shell", "nayara",
            "fastag", "nhai", "toll", "parking", "cab", "auto", "yulu", "bounce"
        ),
        FlowCategory.SHOPPING to listOf(
            "amazon", "flipkart", "myntra", "ajio", "nykaa", "meesho", "snapdeal",
            "tatacliq", "tata cliq", "croma", "reliance digital", "vijay sales",
            "apple store", "samsung", "decathlon", "zara", "h&m", "uniqlo", "westside",
            "pantaloons", "lifestyle", "shoppers stop", "max fashion", "zudio", "trends",
            "ikea", "pepperfry", "urban ladder", "lenskart", "titan", "tanishq",
            "caratlane", "firstcry", "mall", "retail", "store", "boutique", "fashion",
            "apparel", "footwear", "bata", "nike", "adidas", "puma"
        ),
        FlowCategory.BILLS to listOf(
            "airtel", "jio", "vodafone", "vi prepaid", "vi postpaid", "bsnl", "act fibernet",
            "excitel", "hathway", "tataplay", "tata play", "dish tv", "d2h", "sun direct",
            "electricity", "power", "bescom", "mseb", "mahavitaran", "tata power",
            "adani electricity", "bses", "tneb", "tpddl", "cesc", "uppcl", "water bill",
            "gas bill", "indane", "hp gas", "bharat gas", "mahanagar gas", "igl", "adani gas",
            "broadband", "recharge", "postpaid", "prepaid", "utility", "billdesk", "bbps",
            "insurance", "lic", "hdfc ergo", "icici lombard", "star health", "policybazaar",
            "acko", "digit", "emi", "loan", "credit card bill", "cred club", "cred"
        ),
        FlowCategory.ENTERTAINMENT to listOf(
            "netflix", "spotify", "hotstar", "disney", "prime video", "amazon prime",
            "sonyliv", "sony liv", "zee5", "jiocinema", "youtube", "apple tv", "apple music",
            "bookmyshow", "bms", "pvr", "inox", "cinepolis", "movie", "cinema", "theatre",
            "district", "insider", "steam", "playstation", "xbox", "google play",
            "apple.com/bill", "gaming", "club", "pub", "brewery", "bar"
        ),
        FlowCategory.HEALTH to listOf(
            "apollo", "1mg", "tata 1mg", "pharmeasy", "netmeds", "medplus", "truemeds",
            "pharmacy", "chemist", "medical", "medicine", "drug", "hospital", "clinic",
            "doctor", "dental", "diagnostic", "pathology", "thyrocare", "lal path",
            "metropolis", "health", "practo", "cult.fit", "cultfit", "cure.fit",
            "gym", "fitness", "healthians", "eye care"
        ),
        FlowCategory.RENT to listOf(
            "rent", "nobroker", "housing.com", "magicbricks", "mygate", "adda",
            "society", "maintenance", "landlord", "hostel", "pg ", "colive",
            "zolo", "stanza living", "brokerage", "deposit"
        )
    )

    fun categorize(
        merchant: String,
        body: String,
        type: TransactionType,
        customRules: Map<String, FlowCategory> = emptyMap()
    ): FlowCategory {
        val merchantKey = normalizeMerchantKey(merchant)
        if (merchantKey.isNotBlank()) {
            customRules[merchantKey]?.let { return it }
            customRules.entries.firstOrNull { (ruleKey, _) ->
                ruleKey.length >= 3 && merchantKey.contains(ruleKey)
            }?.let { return it.value }
        }

        val merchantLower = merchant.lowercase(Locale.ROOT)
        val bodyLower = body.lowercase(Locale.ROOT)
        val combined = "$merchantLower $bodyLower"

        // High-priority credit signals
        if (type == TransactionType.CREDIT) {
            if (containsAny(combined, categoryKeywordsFor(FlowCategory.REFUND))) {
                return FlowCategory.REFUND
            }
            if (containsAny(combined, categoryKeywordsFor(FlowCategory.SALARY))) {
                return FlowCategory.SALARY
            }
        }

        // Check merchant text first (higher precision than raw SMS body)
        for ((category, keywords) in categoryKeywords) {
            if (category == FlowCategory.SALARY && type == TransactionType.DEBIT) continue
            if (category == FlowCategory.REFUND && type == TransactionType.DEBIT) continue
            if (containsAny(merchantLower, keywords)) {
                return category
            }
        }

        // Then check full SMS body
        for ((category, keywords) in categoryKeywords) {
            if (category == FlowCategory.SALARY && type == TransactionType.DEBIT) continue
            if (category == FlowCategory.REFUND && type == TransactionType.DEBIT) continue
            if (containsAny(bodyLower, keywords)) {
                return category
            }
        }

        // UPI / NEFT / IMPS generic transfer heuristic
        if (type == TransactionType.DEBIT && containsAny(combined, listOf("upi", "neft", "imps", "rtgs", "sent to", "transfer"))) {
            return FlowCategory.TRANSFERS
        }
        if (type == TransactionType.CREDIT) {
            return if (containsAny(bodyLower, listOf("received", "credited", "deposited"))) {
                FlowCategory.TRANSFERS
            } else {
                FlowCategory.OTHER
            }
        }

        return FlowCategory.OTHER
    }

    private fun categoryKeywordsFor(category: FlowCategory): List<String> =
        categoryKeywords.firstOrNull { it.first == category }?.second.orEmpty()

    private fun containsAny(text: String, keywords: List<String>): Boolean {
        for (keyword in keywords) {
            if (keyword.length <= 3) {
                val pattern = Regex("(^|[^a-z0-9])${Regex.escape(keyword.trim())}([^a-z0-9]|$)")
                if (pattern.containsMatchIn(text)) return true
            } else if (text.contains(keyword)) {
                return true
            }
        }
        return false
    }

    fun normalizeMerchantKey(merchant: String): String =
        merchant.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .take(48)
}
