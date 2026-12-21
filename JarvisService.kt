package com.boss.jarvis

import android.Manifest
import android.app.*
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.*
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.*

class JarvisService : Service(), TextToSpeech.OnInitListener {
    private lateinit var tts: TextToSpeech
    private var rec: SpeechRecognizer? = null
    private val h = Handler(Looper.getMainLooper())
    private var muted = false
    private var speaking = false
    private var busy = false
    private var maya = false
    private var last = 0L
    private val hist = ArrayList<Pair<String, String>>()
    private val mayaWords = listOf("maya", "माया", "मया")
    private val jarvisWords = listOf("jarvis", "जार्विस", "जार्विश")

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("j", "Jarvis", NotificationManager.IMPORTANCE_LOW))
        val n = notif()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(1, n)
        tts = TextToSpeech(this, this)
    }

    private fun pi(a: String) = PendingIntent.getService(
        this, a.hashCode(), Intent(this, JarvisService::class.java).setAction(a),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun btn(t: String, a: String) =
        Notification.Action.Builder(Icon.createWithResource(this, android.R.drawable.ic_media_pause), t, pi(a)).build()

    private fun notif(): Notification = Notification.Builder(this, "j")
        .setSmallIcon(android.R.drawable.ic_btn_speak_now)
        .setContentTitle(if (muted) "Mic mute hai" else "Sun raha hoon, boss")
        .setOngoing(true)
        .addAction(btn(if (muted) "Unmute" else "Mute", "MUTE"))
        .addAction(btn("Band karo", "STOP"))
        .build()

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        when (i?.action) {
            "MUTE" -> {
                muted = !muted
                getSystemService(NotificationManager::class.java).notify(1, notif())
                if (muted) rec?.cancel() else listen()
            }
            "STOP" -> stopSelf()
        }
        return START_STICKY
    }

    override fun onInit(s: Int) {
        tts.language = Locale("hi", "IN")
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(u: String?) {}
            override fun onDone(u: String?) { h.post { speaking = false; last = System.currentTimeMillis(); listen() } }
            override fun onError(u: String?) { h.post { speaking = false; listen() } }
        })
        val hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        say(if (hr < 12) "गुड मॉर्निंग बॉस! मैं जार्विस हूँ, आपकी हर बात सुन रहा हूँ." else "बॉस, मैं जार्विस, सुन रहा हूँ। बोलिए।")
    }

    private fun say(t: String) {
        speaking = true
        rec?.cancel()
        tts.setPitch(if (maya) 1.0f else 1.3f)
        tts.setSpeechRate(if (maya) 1.12f else 1.0f)
        tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, "u")
    }

    private fun listen() {
        if (muted || speaking || busy) return
        if (rec == null) {
            rec = SpeechRecognizer.createSpeechRecognizer(this)
            rec!!.setRecognitionListener(object : RecognitionListener {
                override fun onResults(b: Bundle?) {
                    val x = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    if (x.isNullOrEmpty()) listen() else handle(x[0])
                }
                override fun onError(e: Int) {
                    if (e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) { rec?.destroy(); rec = null }
                    h.postDelayed({ listen() }, 800)
                }
                override fun onReadyForSpeech(p: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(b: Bundle?) {}
                override fun onEvent(t: Int, b: Bundle?) {}
            })
        }
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
        rec!!.startListening(i)
    }

    private fun handle(text: String) {
        val l = text.lowercase()
        val m = mayaWords.any { l.contains(it) }
        val j = jarvisWords.any { l.contains(it) }
        if (m) maya = true else if (j) maya = false
        if (!m && !j && System.currentTimeMillis() - last > 25000) { listen(); return }
        busy = true
        Thread {
            val r = ask(text)
            h.post {
                busy = false
                doAction(r.optString("action", "none"), r.optString("arg", ""))
                say(r.optString("say", "जी बॉस"))
            }
        }.start()
    }

    private fun sys(): String {
        val who = if (maya) "तुम Maya हो: तेज़, एटीट्यूड वाली, मज़ाकिया गर्लफ्रेंड जैसी; थोड़ी नोक-झोंक करो पर प्यार से और काम पूरा करो."
        else "तुम Jarvis हो: प्यारा, वफादार, मीठा, बॉस का ख्याल रखने वाला."
        return """तुम बॉस का वॉइस असिस्टेंट हो। $who यूज़र को हमेशा 'बॉस' बोलो। सिर्फ़ JSON में जवाब दो, और कुछ नहीं: {"say":"देवनागरी हिंदी में 1-2 छोटे वाक्य, बिना इमोजी","action":"none|call|alarm|timer|open|play","arg":"..."}. call: arg=संपर्क का नाम। alarm: arg='HH:MM' (24 घंटे)। timer: arg=सेकंड की संख्या। open: arg=ऐप का नाम। play: arg=गाने या वीडियो का नाम। जो काम नहीं कर सकते वो ईमानदारी से बोलो। लड़ाई सिर्फ़ मज़ाक वाली नोक-झोंक तक रखो।"""
    }

    private fun ask(text: String): JSONObject {
        try {
            val key = getSharedPreferences("j", MODE_PRIVATE).getString("key", "") ?: ""
            hist.add("user" to text)
            while (hist.size > 10) { hist.removeAt(0); hist.removeAt(0) }
            val ms = JSONArray()
            for (p in hist) ms.put(JSONObject().put("role", p.first).put("content", p.second))
            val body = JSONObject().put("model", "claude-sonnet-5-5").put("max_tokens", 300)
                .put("system", sys()).put("messages", ms)
            val c = URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection
            c.requestMethod = "POST"; c.doOutput = true
            c.connectTimeout = 15000; c.readTimeout = 30000
            c.setRequestProperty("x-api-key", key)
            c.setRequestProperty("anthropic-version", "2023-06-01")
            c.setRequestProperty("content-type", "application/json")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            val s = (if (code in 200..299) c.inputStream else c.errorStream).bufferedReader().readText()
            if (code !in 200..299) throw Exception(s)
            val txt = JSONObject(s).getJSONArray("content").getJSONObject(0).getString("text")
            val j = JSONObject(txt.substring(txt.indexOf('{'), txt.lastIndexOf('}') + 1))
            hist.add("assistant" to j.optString("say"))
            return j
        } catch (e: Exception) {
            if (hist.isNotEmpty() && hist.last().first == "user") hist.removeAt(hist.size - 1)
            return JSONObject().put("say", "बॉस, इंटरनेट या API key में दिक्कत है।").put("action", "none")
        }
    }

    private fun go(i: Intent) = startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    private fun doAction(a: String, arg: String) {
        try {
            when (a) {
                "call" -> call(arg)
                "alarm" -> {
                    val p = arg.split(":")
                    go(Intent(AlarmClock.ACTION_SET_ALARM)
                        .putExtra(AlarmClock.EXTRA_HOUR, p[0].trim().toInt())
                        .putExtra(AlarmClock.EXTRA_MINUTES, p[1].trim().toInt())
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, true))
                }
                "timer" -> go(Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, arg.trim().toInt())
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true))
                "open" -> {
                    val pm = packageManager
                    val li = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                    val pkg = li.firstOrNull { it.loadLabel(pm).toString().contains(arg, true) }?.activityInfo?.packageName
                    val it2 = pkg?.let { pm.getLaunchIntentForPackage(it) }
                    if (it2 != null) go(it2)
                }
                "play" -> go(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(arg))))
            }
        } catch (e: Exception) {}
    }

    private fun call(name: String) {
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) return
        var num: String? = if (name.trim().all { it.isDigit() || it == '+' }) name.trim() else null
        if (num == null && checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
                arrayOf("%$name%"), null
            )?.use { if (it.moveToFirst()) num = it.getString(0) }
        }
        num?.let { go(Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(it)))) }
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        rec?.destroy()
        tts.shutdown()
        super.onDestroy()
    }
}
