package nl.okkies.gamekings

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Base64
import android.view.Gravity
import android.widget.ImageView
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

object AiNet {
    private fun post(url: String, header: String, waarde: String, type: String, body: ByteArray): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10000
            c.readTimeout = 60000
            c.instanceFollowRedirects = false
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type",type)
            c.setRequestProperty(header,waarde)
            c.setFixedLengthStreamingMode(body.size)
            c.outputStream.use { it.write(body) }
            require(c.responseCode == 200)
            return c.inputStream.bufferedReader().use { JSONObject(it.readText()) }
        } finally { c.disconnect() }
    }

    fun gemini(key: String, zin: String, context:String="", index: Boolean=true): JSONObject {
        val delen = JSONArray().put(JSONObject().put("text", VraagPlan.prompt(zin,index)+"\nOpenbare afleveringsgegevens: "+JSONObject.quote(context)))
        val body = JSONObject().put("contents",JSONArray().put(JSONObject().put("parts",delen)))
            .put("generationConfig",JSONObject().put("responseMimeType","application/json"))
        val r = post("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent",
            "x-goog-api-key",key,"application/json",body.toString().toByteArray())
        val parts = r.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        return JSONObject(parts.getJSONObject(parts.length()-1).getString("text"))
    }

    fun foto(key: String, beeld: Bitmap): Bitmap {
        val grens = UUID.randomUUID().toString()
        val data = ByteArrayOutputStream()
        fun regel(s: String) = data.write((s+"\r\n").toByteArray())
        fun veld(naam: String, tekst: String) {
            regel("--$grens")
            regel("Content-Disposition: form-data; name=\"$naam\"")
            regel("")
            regel(tekst)
        }
        veld("prompt","Keep the exact product, colours and print from image 0. A tiny retro arcade on the moon, two excited cartoon penguins unveiling this oversized product as a trophy, confetti, playful studio lighting.")
        veld("width","768")
        veld("height","512")
        regel("--$grens")
        regel("Content-Disposition: form-data; name=\"input_image_0\"; filename=\"product.jpg\"")
        regel("Content-Type: image/jpeg")
        regel("")
        check(beeld.compress(Bitmap.CompressFormat.JPEG,92,data))
        regel("")
        regel("--$grens--")
        val id = key.substringBefore(':')
        require(id.matches(Regex("[0-9a-fA-F]{32}")))
        val r = post("https://api.cloudflare.com/client/v4/accounts/$id/ai/run/@cf/black-forest-labs/flux-2-klein-4b",
            "Authorization","Bearer "+key.substringAfter(':'),"multipart/form-data; boundary=$grens",data.toByteArray())
        val bytes = Base64.decode((r.optJSONObject("result") ?: r).getString("image"),Base64.DEFAULT)
        return requireNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size))
    }
}

class FotoActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val product = (application as GamekingsApp).product
        if (product == null || state != null || !Inlog(this).actief("merch")) { finish(); return }
        val status = kop("Je merchfoto wordt gemaakt…").apply { gravity = Gravity.CENTER; setBackgroundColor(Kleur.ACHTERGROND) }
        setContentView(status)
        (application as GamekingsApp).achtergrond.execute {
            val r = runCatching {
                VraagPlan.metSleutel(Voorkeuren(this).merch,Inlog(this).sleutel("merch")) { AiNet.foto(it,product) }
            }
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                r.onSuccess { bitmap ->
                    setContentView(ImageView(this).apply { setBackgroundColor(Kleur.ACHTERGROND); setImageBitmap(bitmap) })
                }.onFailure { status.text = "Foto maken mislukt. Controleer je sleutel en gratis daglimiet." }
            }
        }
    }
}
