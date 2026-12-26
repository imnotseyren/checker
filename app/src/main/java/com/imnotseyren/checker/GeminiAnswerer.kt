package com.imnotseyren.checker
import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors
object GeminiAnswerer{
 private val worker=Executors.newSingleThreadExecutor()
 fun answer(context:Context,screenText:String,callback:(String)->Unit){
  val key=context.getSharedPreferences("checker",Context.MODE_PRIVATE).getString("api_key","")?.trim().orEmpty()
  if(key.isBlank()){callback("Add your Gemini API key in CHECKER settings, then try again.");return}
  worker.execute{
   var result="Gemini request failed. Check your connection and API key."
   try{
    val prompt="Analyze this screen text. Identify TOPIC, QUESTION, CHOICES, ANSWER, and a brief WHY. Do not guess if no clear question exists. Use simple language.\n\nSCREEN TEXT:\n$screenText"
    val endpoint="https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key="+URLEncoder.encode(key,"UTF-8")
    val c=URL(endpoint).openConnection() as HttpURLConnection
    c.requestMethod="POST";c.connectTimeout=12000;c.readTimeout=25000;c.doOutput=true;c.setRequestProperty("Content-Type","application/json")
    val payload=JSONObject().put("contents",JSONArray().put(JSONObject().put("parts",JSONArray().put(JSONObject().put("text",prompt)))))
    c.outputStream.use{it.write(payload.toString().toByteArray(Charsets.UTF_8))}
    val status=c.responseCode;val stream=if(status in 200..299)c.inputStream else c.errorStream
    val raw=stream.bufferedReader().use{it.readText()}
    if(status in 200..299){result=JSONObject(raw).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text").trim()}
    else result="Gemini error ($status). Check API key permissions."
    c.disconnect()
   }catch(e:Exception){result="Couldn't reach Gemini. Check your internet connection and API key."}
   Handler(Looper.getMainLooper()).post{callback(result)}
  }
 }
}
