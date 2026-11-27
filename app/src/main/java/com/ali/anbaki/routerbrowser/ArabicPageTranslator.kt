package com.ali.anbaki.routerbrowser

import android.webkit.WebView

object ArabicPageTranslator {

    fun translateCurrentPage(webView: WebView) {
        val dict = mapOf(
            "login" to "تسجيل الدخول",
            "log in" to "تسجيل الدخول",
            "username" to "اسم المستخدم",
            "password" to "كلمة المرور",
            "logout" to "تسجيل الخروج",
            "status" to "الحالة",
            "network" to "الشبكة",
            "wireless" to "اللاسلكي",
            "wifi" to "واي فاي",
            "wan" to "الإنترنت (WAN)",
            "lan" to "الشبكة المحلية (LAN)",
            "dhcp" to "توزيع IP (DHCP)",
            "security" to "الحماية",
            "settings" to "الإعدادات",
            "advanced" to "متقدم",
            "system tools" to "أدوات النظام",
            "reboot" to "إعادة تشغيل",
            "save" to "حفظ",
            "apply" to "تطبيق",
            "cancel" to "إلغاء",
            "refresh" to "تحديث",
            "connected" to "متصل",
            "disconnected" to "غير متصل",
            "ip address" to "عنوان IP",
            "subnet mask" to "قناع الشبكة",
            "default gateway" to "البوابة الافتراضية",
            "mac address" to "عنوان MAC",
            "channel" to "القناة",
            "ssid" to "اسم الشبكة (SSID)",
            "mode" to "الوضع",
            "bridge" to "جسر (Bridge)",
            "router" to "راوتر",
            "access point" to "نقطة وصول"
        )

        val entriesJs = dict.entries.joinToString(",") { (k, v) ->
            val ek = k.replace("\\", "\\\\").replace("'", "\\'")
            val ev = v.replace("\\", "\\\\").replace("'", "\\'")
            "'$ek':'$ev'"
        }

        val js = """
            (function(){
                var map = {$entriesJs};
                function translateDoc(doc) {
                    if (!doc || !doc.body) return;
                    doc.documentElement.setAttribute('dir', 'rtl');
                    var walker = doc.createTreeWalker(doc.body, NodeFilter.SHOW_TEXT, null, false);
                    var node;
                    while ((node = walker.nextNode())) {
                        var raw = node.nodeValue;
                        if (!raw) continue;
                        var trimmed = raw.trim().toLowerCase();
                        if (map[trimmed]) {
                            node.nodeValue = raw.replace(raw.trim(), map[trimmed]);
                        }
                    }
                    var inputs = doc.querySelectorAll('input[placeholder], button, label, a');
                    inputs.forEach(function(el){
                        var ph = (el.getAttribute('placeholder') || '').trim().toLowerCase();
                        if (map[ph]) el.setAttribute('placeholder', map[ph]);
                    });
                }
                translateDoc(document);
                try {
                    for (var i = 0; i < window.frames.length; i++) {
                        translateDoc(window.frames[i].document);
                    }
                } catch (e) {}
            })();
        """.trimIndent()

        webView.evaluateJavascript(js, null)
    }
}
