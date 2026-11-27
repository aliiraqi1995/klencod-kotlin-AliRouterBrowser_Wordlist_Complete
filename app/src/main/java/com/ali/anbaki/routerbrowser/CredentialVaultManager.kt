package com.ali.anbaki.routerbrowser

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.LayoutInflater
import android.webkit.WebView
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject

class CredentialVaultManager(
    private val context: Context,
    private val getActiveWebView: () -> WebView?
) {

    data class SavedCredential(
        val id: String,
        val label: String,
        val url: String,
        val username: String,
        val password: String
    )

    private val prefs = context.getSharedPreferences("AliRouterVault", Context.MODE_PRIVATE)

    fun upsertCredential(label: String, url: String, username: String, password: String) {
        val cleanUrl = url.trim()
        val cleanPass = password.trim()
        if (cleanPass.isEmpty()) return

        val list = getAllCredentials()
        val existingIndex = list.indexOfFirst {
            it.url.equals(cleanUrl, ignoreCase = true) &&
                it.username == username.trim() &&
                it.password == cleanPass
        }

        val entry = SavedCredential(
            id = if (existingIndex >= 0) list[existingIndex].id else System.currentTimeMillis().toString(),
            label = label.trim().ifEmpty { cleanUrl.ifEmpty { "جهاز شبكة" } },
            url = cleanUrl,
            username = username.trim(),
            password = cleanPass
        )

        if (existingIndex >= 0) {
            list[existingIndex] = entry
        } else {
            list.add(0, entry)
        }
        saveAllCredentials(list)
    }

    fun getAllCredentials(): MutableList<SavedCredential> {
        val raw = prefs.getString("credentials_json", "[]") ?: "[]"
        val arr = JSONArray(raw)
        val out = mutableListOf<SavedCredential>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            out.add(
                SavedCredential(
                    id = obj.optString("id", i.toString()),
                    label = obj.optString("label", ""),
                    url = obj.optString("url", ""),
                    username = obj.optString("username", ""),
                    password = obj.optString("password", "")
                )
            )
        }
        return out
    }

    private fun saveAllCredentials(list: List<SavedCredential>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("label", item.label)
                put("url", item.url)
                put("username", item.username)
                put("password", item.password)
            })
        }
        prefs.edit().putString("credentials_json", arr.toString()).apply()
    }

    fun attachAutoFillAndCaptureHook(webView: WebView) {
        val js = """
            (function(){
                if (window.__aliVaultHookAttached) return;
                window.__aliVaultHookAttached = true;

                function hookDoc(doc) {
                    try {
                        if (!doc || !doc.addEventListener) return;
                        doc.addEventListener('submit', function(e) {
                            var form = e.target;
                            if (!form) return;
                            var passInput = form.querySelector('input[type="password"]');
                            if (!passInput) return;
                            var userInput = form.querySelector('input[type="text"], input:not([type="password"]):not([type="hidden"]):not([type="submit"]):not([type="button"])');
                            var u = userInput ? (userInput.value || '') : '';
                            var p = passInput.value || '';
                            if (p && window.AliVaultBridge && window.AliVaultBridge.onCredentialsSubmitted) {
                                window.AliVaultBridge.onCredentialsSubmitted(location.href || '', u, p);
                            }
                        }, true);
                    } catch (err) {}
                }

                hookDoc(document);
                try {
                    for (var i = 0; i < window.frames.length; i++) {
                        hookDoc(window.frames[i].document);
                    }
                } catch (err) {}
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    fun showAddOrEditCurrentCredentialDialog() {
        val currentUrl = getActiveWebView()?.url ?: ""
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(44, 24, 44, 12)
        }
        val etLabel = EditText(context).apply {
            hint = "اسم الجهاز أو ملاحظة"
            setText(currentUrl)
        }
        val etUser = EditText(context).apply {
            hint = "اسم المستخدم (اختياري)"
        }
        val etPass = EditText(context).apply {
            hint = "كلمة المرور"
        }

        box.addView(etLabel)
        box.addView(etUser)
        box.addView(etPass)

        AlertDialog.Builder(context)
            .setTitle("حفظ بيانات الدخول")
            .setView(box)
            .setPositiveButton("حفظ") { _, _ ->
                val pass = etPass.text.toString()
                if (pass.isBlank()) {
                    Toast.makeText(context, "أدخل كلمة المرور أولاً", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                upsertCredential(
                    label = etLabel.text.toString(),
                    url = currentUrl,
                    username = etUser.text.toString(),
                    password = pass
                )
                Toast.makeText(context, "تم حفظ بيانات الدخول", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    fun showSavedCredentialsListDialog() {
        val items = getAllCredentials()
        if (items.isEmpty()) {
            Toast.makeText(context, "لا توجد بيانات دخول محفوظة بعد", Toast.LENGTH_SHORT).show()
            return
        }

        val labels = items.map { c ->
            val uPart = if (c.username.isNotBlank()) "المستخدم: ${c.username} | " else ""
            "${c.label}
${uPart}الرمز: ${c.password}"
        }.toTypedArray()

        AlertDialog.Builder(context)
            .setTitle("كلمات الدخول المحفوظة (${items.size})")
            .setItems(labels) { _, which ->
                val chosen = items[which]
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("credential", chosen.password))
                Toast.makeText(
                    context,
                    "تم نسخ كلمة المرور: ${chosen.password}",
                    Toast.LENGTH_SHORT
                ).show()
            }
            .setNeutralButton("مسح الكل") { _, _ ->
                saveAllCredentials(emptyList())
                Toast.makeText(context, "تم مسح السجل المحفوظ", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }
}
