package com.dairyfeed.billing.ui.i18n

enum class AppLanguage { EN, HI }

data class AppStrings(
    val feedSale: String, val milkSale: String, val distributorStock: String,
    val todaysSales: String, val moneyReceived: String, val moneyPending: String, val stockLeft: String,
    val newBill: String, val addPayment: String, val addCustomer: String,
    val recentEntries: String, val paid: String, val pending: String, val partPaid: String,
    val home: String, val customers: String, val distributors: String, val reports: String, val settings: String,
    val searchCustomerHint: String, val repeatYesterday: String, val morning: String, val evening: String,
    val paidNow: String, val fullPayment: String, val cash: String, val upi: String,
    val saveBill: String, val billSaved: String, val undo: String
)

fun getStrings(lang: AppLanguage): AppStrings = when (lang) {
    AppLanguage.EN -> AppStrings(
        "Feed Sale", "Milk Sale", "Distributor & Stock",
        "Today's Sales", "Money Received", "Money Pending", "Stock Left",
        "New Bill", "Add Payment", "Add Customer",
        "Recent Entries", "Paid", "Pending", "Part Paid",
        "Home", "Customers", "Distributors", "Reports", "Settings",
        "Search name, village or phone...", "Repeat Yesterday", "Morning", "Evening",
        "Paid Now", "Full Payment", "Cash", "UPI", "Save Bill", "Bill Saved!", "Undo"
    )
    AppLanguage.HI -> AppStrings(
        "चारा बिक्री", "दूध बिक्री", "स्टॉक और खरीद",
        "आज की बिक्री", "पैसा मिला", "बाकी पैसा", "बचा स्टॉक",
        "नया बिल", "पैसा जमा करें", "नया ग्राहक",
        "हाल के बिल", "जमा", "बाकी", "आधा बाकी",
        "होम", "ग्राहक", "विक्रेता", "रिपोर्ट", "सेटिंग्स",
        "नाम, गाँव या नंबर से खोजें...", "कल जैसा दोहराएं", "सुबह", "शाम",
        "अभी दिया", "पूरा भुगतान", "नकद", "यूपीआई", "बिल सहेजें", "बिल सहेजा गया!", "वापस लें"
    )
}