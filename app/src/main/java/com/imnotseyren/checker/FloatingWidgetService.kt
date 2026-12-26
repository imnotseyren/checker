package com.imnotseyren.checker
import android.app.Service
import androidx.core.content.ContextCompat
import android.content.*
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.provider.Settings
import android.view.*
import android.widget.TextView
import kotlin.math.abs
class FloatingWidgetService:Service(){
 private lateinit var wm:WindowManager
 private var widget:View?=null
 private var bubble:View?=null
 private lateinit var params:WindowManager.LayoutParams
 private val receiver=object:BroadcastReceiver(){override fun onReceive(c:Context?,i:Intent?){showAnswer(i?.getStringExtra("answer")?:return)}}
 override fun onCreate(){super.onCreate();wm=getSystemService(WINDOW_SERVICE) as WindowManager;ContextCompat.registerReceiver(this,receiver,IntentFilter("com.imnotseyren.checker.SHOW_ANSWER"),ContextCompat.RECEIVER_NOT_EXPORTED);showWidget()}
 override fun onStartCommand(i:Intent?,f:Int,s:Int)=START_STICKY
 private fun showWidget(){
  if(!Settings.canDrawOverlays(this)||widget!=null)return
  val v=TextView(this).apply{text="C";textSize=20f;setTextColor(-1);gravity=Gravity.CENTER;background=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(0xFF8172FF.toInt(),0xFF3930A8.toInt())).apply{shape=GradientDrawable.OVAL;setStroke(2,0x887F75FF.toInt())};elevation=12f}
  params=WindowManager.LayoutParams(58,58,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT).apply{gravity=Gravity.TOP or Gravity.START;x=12;y=260}
  var sx=0f;var sy=0f;var ox=0;var oy=0;var moved=false
  v.setOnTouchListener{_,e->when(e.action){
   MotionEvent.ACTION_DOWN->{sx=e.rawX;sy=e.rawY;ox=params.x;oy=params.y;moved=false;true}
   MotionEvent.ACTION_MOVE->{val dx=(e.rawX-sx).toInt();val dy=(e.rawY-sy).toInt();if(abs(dx)>6||abs(dy)>6)moved=true;params.x=(ox+dx).coerceAtLeast(0);params.y=(oy+dy).coerceAtLeast(0);wm.updateViewLayout(v,params);true}
   MotionEvent.ACTION_UP->{if(!moved)startActivity(Intent(this,CapturePermissionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));true}
   else->false}}
  widget=v;wm.addView(v,params)
 }
 private fun showAnswer(answer:String){
  hideBubble()
  val card=TextView(this).apply{text=answer;textSize=13f;setTextColor(0xFFF4F5FF.toInt());setPadding(16,14,16,14);background=GradientDrawable().apply{setColor(0xF21A2030.toInt());cornerRadius=22f;setStroke(1,0x665F6B91)};elevation=18f}
  val p=WindowManager.LayoutParams(280,WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT).apply{gravity=Gravity.TOP or Gravity.START;x=(params.x+66).coerceAtMost(resources.displayMetrics.widthPixels-290).coerceAtLeast(4);y=params.y}
  bubble=card;wm.addView(card,p);card.postDelayed({hideBubble()},3000)
 }
 private fun hideBubble(){bubble?.let{try{wm.removeView(it)}catch(_:Exception){}};bubble=null}
 override fun onDestroy(){unregisterReceiver(receiver);hideBubble();widget?.let{try{wm.removeView(it)}catch(_:Exception){}};super.onDestroy()}
 override fun onBind(i:Intent?):IBinder?=null
}
