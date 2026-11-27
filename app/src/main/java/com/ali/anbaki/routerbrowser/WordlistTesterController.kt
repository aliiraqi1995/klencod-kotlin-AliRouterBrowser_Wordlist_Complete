package com.ali.anbaki.routerbrowser

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.WebView
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import java.io.BufferedReader
import java.io.InputStreamReader

class WordlistTesterController(
    private val activity: Activity,
    private val getActiveWebView: () -> WebView?,
    private val vaultManager: CredentialVaultManager,
    private val tvStatusBanner: TextView
) {

    companion object {
        const val REQ_PICK_USER_WORDLIST = 9001
        const val REQ_PICK_PASS_WORDLIST = 9002
    }

    private val handler = Handler(Looper.getMainLooper())
    private var isRunning = false
    private var stopRequested = false

    private var userUri: Uri? = null
    private var passUri: Uri? = null
    private var userList: List<String> = listOf("admin", "user", "root")
    private var passList: List<String> = emptyList()

    private var tvUserFileInfo: TextView? = null
    private var tvPassFileInfo: TextView? = null

    fun handleActivityResult(requestCode: Int, data: Intent?) {
        val uri = data?.data ?: return
        try {
            activity.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
        }

        val lines = readLinesFromUri(uri)
        if (requestCode == REQ_PICK_USER_WORDLIST) {
            userUri = uri
            userList = if (lines.isNotEmpty()) lines else listOf("admin")
            tvUserFileInfo?.text = "ملف المستخدمين: ${uri.lastPathSegment ?: uri} (${userList.size} سطر)"
        } else if (requestCode == REQ_PICK_PASS_WORDLIST) {
            passUri = uri
            passList = lines
            tvPassFileInfo?.text = "ملف كلمات المرور: ${uri.lastPathSegment ?: uri} (${passList.size} سطر)"
        }
    }

    private fun readLinesFromUri(uri: Uri): List<String> {
        return try {
            activity.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).useLines { seq ->
                    seq.map { it.trimEnd('') }
                        .filter { it.isNotEmpty() }
                        .distinct()
                        .toList()
                }
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun showWordlistDialog() {
        if (isRunning) {
            AlertDialog.Builder(activity)
                .setTitle("الاختبار قيد التشغيل")
                .setMessage("هل تريد إيقاف اختبار القوائم الحالي؟")
                .setPositiveButton("إيقاف الآن") { _, _ -> stopTest("تم إيقاف الاختبار يدوياً") }
                .setNegativeButton("متابعة", null)
                .show()
            return
        }

        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 24, 40, 12)
        }

        val tvModeTitle = TextView(activity).apply {
            text = "اختر عدد حقول الإدخال في الصفحة:"
            textSize = 14f
        }
        val rgMode = RadioGroup(activity).apply {
            orientation = RadioGroup.HORIZONTAL
        }
        val rbSingle = RadioButton(activity).apply {
            id = View.generateViewId()
            text = "حقل واحد (باسوورد)"
        }
        val rbDual = RadioButton(activity).apply {
            id = View.generateViewId()
            text = "حقلين (يوزر + باس)"
            isChecked = true
        }
        rgMode.addView(rbSingle)
        rgMode.addView(rbDual)

        val btnPickUser = Button(activity).apply {
            text = "اختيار ملف WORDLIST للمستخدم"
            setOnClickListener { pickFile(REQ_PICK_USER_WORDLIST) }
        }
        val userInfo = TextView(activity).apply {
            text = userUri?.let { "ملف المستخدمين: ${it.lastPathSegment} (${userList.size} سطر)" }
                ?: "الافتراضي: ${userList.joinToString(", ")} (${userList.size} سطر)"
            textSize = 12f
        }
        tvUserFileInfo = userInfo

        val btnPickPass = Button(activity).apply {
            text = "اختيار ملف WORDLIST لكلمة المرور"
            setOnClickListener { pickFile(REQ_PICK_PASS_WORDLIST) }
        }
        val passInfo = TextView(activity).apply {
            text = passUri?.let { "ملف كلمات المرور: ${it.lastPathSegment} (${passList.size} سطر)" }
                ?: "لم يتم اختيار ملف كلمات مرور بعد"
            textSize = 12f
        }
        tvPassFileInfo = passInfo

        val etDelay = EditText(activity).apply {
            hint = "مهلة الانتظار بالمللي ثانية (مثال: 2000)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText("2200")
        }

        box.addView(tvModeTitle)
        box.addView(rgMode)
        box.addView(btnPickUser)
        box.addView(userInfo)
        box.addView(btnPickPass)
        box.addView(passInfo)
        box.addView(etDelay)

        AlertDialog.Builder(activity)
            .setTitle("اختبار القوائم (Wordlist)")
            .setView(box)
            .setPositiveButton("بدء الاختبار") { _, _ ->
                val isDual = rbDual.isChecked
                val delayMs = (etDelay.text.toString().trim().toLongOrNull() ?: 2200L).coerceAtLeast(600L)
                startWordlistTest(isDual, delayMs)
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun pickFile(reqCode: Int) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "text/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("text/plain", "text/csv", "application/octet-stream", "*/*"))
        }
        activity.startActivityForResult(intent, reqCode)
    }

    fun startWordlistTest(isDualFields: Boolean, delayMs: Long) {
        val webView = getActiveWebView()
        if (webView == null) {
            Toast.makeText(activity, "لا توجد صفحة نشطة للاختبار", Toast.LENGTH_SHORT).show()
            return
        }
        if (passList.isEmpty()) {
            Toast.makeText(activity, "اختر ملف WORDLIST لكلمة المرور أولاً", Toast.LENGTH_SHORT).show()
            return
        }

        val users = if (isDualFields) {
            if (userList.isEmpty()) listOf("admin") else userList
        } else {
            listOf("")
        }

        val pairs = mutableListOf<Pair<String, String>>()
        for (u in users) {
            for (p in passList) {
                pairs.add(u to p)
            }
        }

        isRunning = true
        stopRequested = false
        updateBanner("بدء اختبار القوائم (${pairs.size} محاولة)...")

        runAttempt(webView, pairs, 0, isDualFields, delayMs)
    }

    private fun runAttempt(
        webView: WebView,
        pairs: List<Pair<String, String>>,
        index: Int,
        isDualFields: Boolean,
        delayMs: Long
    ) {
        if (stopRequested) {
            stopTest("تم إيقاف الاختبار")
            return
        }
        if (index >= pairs.size) {
            stopTest("انتهت القائمة (${pairs.size} محاولة) دون تطابق مؤكد")
            return
        }

        val currentWv = getActiveWebView()
        if (currentWv == null) {
            stopTest("تم إغلاق الصفحة النشطة")
            return
        }

        val (username, password) = pairs[index]
        val startUrl = currentWv.url ?: ""
        updateBanner("محاولة ${index + 1}/${pairs.size} — الرمز: $password")

        injectAndTriggerLogin(currentWv, isDualFields, username, password) { statusCode ->
            if (stopRequested) {
                stopTest("تم إيقاف الاختبار")
                return@injectAndTriggerLogin
            }

            if (statusCode == "NO_FIELDS") {
                updateBanner("لم يتم العثور على حقول تسجيل دخول — انتظار...")
            }

            // Wait enough time for older router interfaces (such as legacy TP-Link / frames / slow MCU) to respond
            handler.postDelayed({
                if (stopRequested) {
                    stopTest("تم إيقاف الاختبار")
                    return@postDelayed
                }
                verifyLoginSuccess(currentWv, startUrl, username, password) { isSuccess ->
                    if (isSuccess) {
                        val pageUrl = currentWv.url ?: startUrl
                        vaultManager.upsertCredential("", pageUrl, username, password)
                        isRunning = false
                        stopRequested = false
                        val uMsg = if (username.isNotBlank()) " | المستخدم: $username" else ""
                        updateBanner("نجاح! تم حفظ الرمز: $password$uMsg")
                        Toast.makeText(
                            activity,
                            "تم الدخول وحفظ كلمة المرور: $password",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        runAttempt(currentWv, pairs, index + 1, isDualFields, delayMs)
                    }
                }
            }, delayMs)
        }
    }

    /**
     * Searches both main document and frames/iframes, sets values with full DOM events
     * (focus, input, change, keydown, blur) so legacy router scripts & validators react properly,
     * and clicks/submits the login control.
     */
    private fun injectAndTriggerLogin(
        webView: WebView,
        isDualFields: Boolean,
        username: String,
        password: String,
        onDone: (String) -> Unit
    ) {
        val eu = username.replace("\", "\\").replace("'", "\'")
        val ep = password.replace("\", "\\").replace("'", "\'")
        val dualFlag = if (isDualFields) "true" else "false"

        val js = """
            (function(){
                var targetUser = '$eu';
                var targetPass = '$ep';
                var isDual = $dualFlag;

                function collectContexts() {
                    var list = [document];
                    try {
                        for (var i = 0; i < window.frames.length; i++) {
                            try {
                                if (window.frames[i].document) list.push(window.frames[i].document);
                            } catch (e) {}
                        }
                    } catch (e) {}
                    return list;
                }

                function isVisible(el) {
                    if (!el) return false;
                    var style = window.getComputedStyle ? window.getComputedStyle(el) : null;
                    if (style && (style.display === 'none' || style.visibility === 'hidden' || style.opacity === '0')) {
                        return false;
                    }
                    return true;
                }

                function setFieldValue(input, val) {
                    if (!input) return;
                    input.focus();
                    var proto = Object.getPrototypeOf(input);
                    var desc = Object.getOwnPropertyDescriptor(proto, 'value');
                    if (desc && desc.set) {
                        desc.set.call(input, val);
                    } else {
                        input.value = val;
                    }
                    ['input', 'change', 'keydown', 'keyup'].forEach(function(evName){
                        try {
                            var ev = new Event(evName, { bubbles: true, cancelable: true });
                            input.dispatchEvent(ev);
                        } catch (e) {}
                    });
                    input.blur();
                }

                function findLoginButton(doc, passEl) {
                    var candidates = Array.from(doc.querySelectorAll(
                        'button, input[type="submit"], input[type="button"], a[role="button"], a, div[onclick], span[onclick]'
                    )).filter(function(el){
                        if (!isVisible(el)) return false;
                        var txt = ((el.innerText || el.value || el.textContent || '') + ' ' + (el.id || '') + ' ' + (el.className || '')).toLowerCase();
                        return /login|log\s*in|signin|sign\s*in|submit|auth|enter|دخول|تسجيل/.test(txt);
                    });
                    if (candidates.length > 0) return candidates[0];

                    if (passEl && passEl.form) {
                        var formBtn = passEl.form.querySelector('button[type="submit"], input[type="submit"], button, input[type="button"]');
                        if (formBtn && isVisible(formBtn)) return formBtn;
                    }
                    return null;
                }

                var contexts = collectContexts();
                for (var c = 0; c < contexts.length; c++) {
                    var doc = contexts[c];
                    var passInputs = Array.from(doc.querySelectorAll('input[type="password"]')).filter(isVisible);
                    if (passInputs.length === 0) continue;

                    var passEl = passInputs[0];
                    var userEl = null;
                    if (isDual) {
                        var userCandidates = Array.from(doc.querySelectorAll(
                            'input[type="text"], input[type="email"], input:not([type])'
                        )).filter(function(el){
                            if (!isVisible(el)) return false;
                            if (el.type === 'hidden' || el.type === 'password' || el.type === 'submit' || el.type === 'button') return false;
                            return true;
                        });
                        if (userCandidates.length > 0) userEl = userCandidates[0];
                    }

                    if (userEl && isDual) {
                        setFieldValue(userEl, targetUser);
                    }
                    setFieldValue(passEl, targetPass);

                    var btn = findLoginButton(doc, passEl);
                    if (btn) {
                        try { btn.focus(); } catch (e) {}
                        try { btn.click(); } catch (e) {}
                    } else if (passEl.form) {
                        try {
                            if (typeof passEl.form.requestSubmit === 'function') {
                                passEl.form.requestSubmit();
                            } else {
                                passEl.form.submit();
                            }
                        } catch (e) {}
                    } else {
                        try {
                            var enterEv = new KeyboardEvent('keydown', { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true });
                            passEl.dispatchEvent(enterEv);
                        } catch (e) {}
                    }
                    return 'TRIGGERED';
                }
                return 'NO_FIELDS';
            })();
        """.trimIndent()

        webView.evaluateJavascript(js) { rawResult ->
            val cleaned = rawResult?.trim('"') ?: "UNKNOWN"
            onDone(cleaned)
        }
    }

    /**
     * Confirms login success by checking if password fields disappeared AND
     * no error message ("incorrect", "wrong", "invalid", "error", "fail") is visible,
     * OR URL changed away from login page while password input is no longer shown.
     */
    private fun verifyLoginSuccess(
        webView: WebView,
        startUrl: String,
        username: String,
        password: String,
        onResult: (Boolean) -> Unit
    ) {
        val currentUrl = webView.url ?: ""
        val urlChanged = currentUrl.isNotBlank() && currentUrl != startUrl

        val js = """
            (function(){
                function contexts() {
                    var list = [document];
                    try {
                        for (var i = 0; i < window.frames.length; i++) {
                            try { if (window.frames[i].document) list.push(window.frames[i].document); } catch (e) {}
                        }
                    } catch (e) {}
                    return list;
                }

                var hasVisiblePassword = false;
                var allText = '';
                var ctxs = contexts();
                for (var i = 0; i < ctxs.length; i++) {
                    var d = ctxs[i];
                    var pList = d.querySelectorAll('input[type="password"]');
                    for (var j = 0; j < pList.length; j++) {
                        var st = window.getComputedStyle ? window.getComputedStyle(pList[j]) : null;
                        if (!st || (st.display !== 'none' && st.visibility !== 'hidden')) {
                            hasVisiblePassword = true;
                            break;
                        }
                    }
                    if (d.body && d.body.innerText) {
                        allText += ' ' + d.body.innerText;
                    }
                }

                var lower = allText.toLowerCase();
                var hasErrorText = /incorrect|wrong\s*password|invalid|unauthorized|authentication\s*failed|try\s*again|خطأ|غير صحيح/.test(lower);
                return (!hasVisiblePassword && !hasErrorText) ? 'SUCCESS' : 'STILL_LOGIN';
            })();
        """.trimIndent()

        webView.evaluateJavascript(js) { res ->
            val state = res?.trim('"') ?: "STILL_LOGIN"
            val succeeded = state == "SUCCESS" || (urlChanged && state == "SUCCESS")
            if (succeeded) {
                onResult(true)
            } else {
                onResult(false)
            }
        }
    }

    fun stopTest(reason: String) {
        stopRequested = true
        isRunning = false
        handler.removeCallbacksAndMessages(null)
        updateBanner(reason)
        handler.postDelayed({
            if (!isRunning) {
                tvStatusBanner.visibility = View.GONE
            }
        }, 3500)
    }

    private fun updateBanner(text: String) {
        tvStatusBanner.text = text
        tvStatusBanner.visibility = View.VISIBLE
    }
}
