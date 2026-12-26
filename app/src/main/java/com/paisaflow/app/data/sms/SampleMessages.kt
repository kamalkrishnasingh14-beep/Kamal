package com.paisaflow.app.data.sms

data class SampleSms(
    val label: String,
    val sender: String,
    val body: String
)

object SampleMessages {
    val samples = listOf(
        SampleSms(
            label = "Swiggy UPI",
            sender = "AD-HDFCBK",
            body = "Sent Rs.485.00 from HDFC Bank A/C XX1234 to SWIGGY on 26/12/26. UPI Ref 634289104215. Avl Bal Rs.42,310.50"
        ),
        SampleSms(
            label = "Salary Credit",
            sender = "JD-SBIINB",
            body = "Dear Customer, your A/c X5678 is credited by Rs.85,000.00 on 25Dec26 by NEFT Salary Credit. Avl Bal Rs.1,18,450.25"
        ),
        SampleSms(
            label = "Amazon Card",
            sender = "VM-ICICIB",
            body = "Alert: INR 2,799.00 spent on ICICI Bank Credit Card XX4321 at AMAZON INDIA on 24-Dec-26. Avl Limit INR 87,201.00"
        ),
        SampleSms(
            label = "Zepto Grocery",
            sender = "AX-AXISBK",
            body = "INR 642.50 debited from Axis Bank A/c no. XX8901 via UPI to zepto@okaxis. Ref no. 712345678901. Avl Bal: INR 14,820.00"
        ),
        SampleSms(
            label = "Uber Ride",
            sender = "VK-KOTAKB",
            body = "Rs.318.00 debited from Kotak A/c XX3344 via UPI/62900412/Uber India. Avl Bal Rs.9,412.00"
        ),
        SampleSms(
            label = "Groww SIP",
            sender = "AD-HDFCBK",
            body = "Rs.5,000.00 debited from A/c XX1234 towards Groww Mutual Fund SIP on 20-Dec-26. Ref 882134560123."
        ),
        SampleSms(
            label = "Cashback",
            sender = "VM-PAYTMB",
            body = "Congratulations! Cashback of Rs.150.00 credited to your Paytm Wallet from Order #99102. Avl Bal Rs.1,150.00"
        ),
        SampleSms(
            label = "Airtel Bill",
            sender = "AX-AXISBK",
            body = "Payment of Rs.799.00 made to Airtel Postpaid from A/c XX8901 on 18-Dec-26. Ref 442910384712."
        )
    )
}
