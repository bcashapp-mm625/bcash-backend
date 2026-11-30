package com.example.expenses

object NetMsg {
    val DELAYS = longArrayOf(1500L, 4000L)

    /** رسالة مفهومة لمشاكل الشبكة. بياناتك محفوظة على الموبايل والمزامنة بتتعاد لوحدها. */
    fun friendly(e: Exception): String = when (e) {
        is java.net.UnknownHostException -> "مش قادر أوصل للسيرفر (مشكلة نت أو DNS). بياناتك محفوظة عندك والمزامنة هتتعاد لوحدها. لو الموضوع مستمر: افتح إعدادات الموبايل > الاتصال > DNS الخاص وخليه dns.google أو جرب شبكة تانية أو بيانات الموبايل."
        is java.net.ConnectException -> "الاتصال بالسيرفر فشل. اتأكد من النت وجرب تاني. بياناتك محفوظة عندك."
        is java.net.SocketTimeoutException -> "السيرفر اتأخر في الرد. جرب تاني كمان شوية. بياناتك محفوظة عندك."
        else -> "مش قادر أوصل للسيرفر: " + (e.message ?: "خطأ شبكة")
    }
}
