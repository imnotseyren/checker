package com.imnotseyren.checker
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.*
class MainActivity : Activity() {
 private val prefs by lazy { getSharedPreferences("checker", MODE_PRIVATE) }
 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  val root=LinearLayout(this).apply { orientation=1; setPadding(28,42,28,28); setBackgroundColor(0xFF090B12.toInt()) }
  fun label(s:String,size:Float,color:Int)=TextView(this).apply { text=s; textSize=size; setTextColor(color) }
  root.addView(label("CHECKER",30f,0xFFFFFFFF.toInt()))
  root.addView(label("Your quick on-screen learning assistant",14f,0xFF9BA3B8.toInt()))
  val expl=label("FLOATING ASSISTANT\n\nPlace CHECKER over your apps. Tap its floating button to capture the visible screen, read the question and choices, and ask AI for an explanation.",15f,0xFFE2E6F0.toInt())
  expl.setPadding(0,34,0,18); root.addView(expl)
  root.addView(label("GEMINI API KEY",12f,0xFF9D91FF.toInt()))
  val key=EditText(this).apply { hint="Paste your API key"; setSingleLine(true); inputType=129; setTextColor(-1); setHintTextColor(0xFF687187.toInt()); setBackgroundColor(0xFF171B28.toInt()); setPadding(14,12,14,12); setText(prefs.getString("api_key","")) }
  root.addView(key)
  fun actionButton(s:String,fn:()->Unit)=Button(this).apply { text=s; isAllCaps=false; setTextColor(-1); setBackgroundColor(0xFF6255D9.toInt()); setOnClickListener{fn()} }
  root.addView(actionButton("SAVE API KEY"){prefs.edit().putString("api_key",key.text.toString().trim()).apply(); Toast.makeText(this,"API key saved on this device",0).show()})
  root.addView(actionButton("ENABLE FLOATING WIDGET"){
   if(!Settings.canDrawOverlays(this)){startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName")));Toast.makeText(this,"Allow display over other apps, then tap Enable again.",1).show()}
   else {startService(Intent(this,FloatingWidgetService::class.java));Toast.makeText(this,"CHECKER is ready. Switch to an app and tap C.",1).show()}
  })
  root.addView(label("Privacy: screenshots are not saved. OCR runs on-device; extracted screen text is sent to Google's Gemini API when a key is configured. Treat screen content and API keys as private.",12f,0xFF7F899F.toInt()))
  setContentView(ScrollView(this).apply{addView(root)})
 }
}
