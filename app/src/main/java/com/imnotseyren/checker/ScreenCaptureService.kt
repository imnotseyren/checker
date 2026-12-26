package com.imnotseyren.checker
import android.app.*
import android.content.*
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.util.DisplayMetrics
import android.view.WindowManager
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
class ScreenCaptureService:Service(){
 companion object{const val EXTRA_RESULT_CODE="result_code";const val EXTRA_RESULT_DATA="result_data";private const val CHANNEL="checker_capture";private const val NOTIFY=41}
 private var projection:MediaProjection?=null
 private var reader:ImageReader?=null
 private var display:VirtualDisplay?=null
 private var handled=false
 private var releasing=false
 override fun onCreate(){super.onCreate();if(Build.VERSION.SDK_INT>=26)getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL,"Screen capture",NotificationManager.IMPORTANCE_LOW))}
 override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
  val code=intent?.getIntExtra(EXTRA_RESULT_CODE,Activity.RESULT_CANCELED)?:Activity.RESULT_CANCELED
  @Suppress("DEPRECATION") val data=if(Build.VERSION.SDK_INT>=33)intent?.getParcelableExtra(EXTRA_RESULT_DATA,Intent::class.java) else intent?.getParcelableExtra(EXTRA_RESULT_DATA)
  if(code!=Activity.RESULT_OK||data==null){stopSelf();return START_NOT_STICKY}
  val notification=Notification.Builder(this,CHANNEL).setContentTitle("CHECKER is reading the screen").setContentText("Android screen capture is active for this request").setSmallIcon(android.R.drawable.ic_menu_view).setOngoing(true).build()
  if(Build.VERSION.SDK_INT>=29)startForeground(NOTIFY,notification,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION) else startForeground(NOTIFY,notification)
  val manager=getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
  projection=manager.getMediaProjection(code,data)
  projection?.registerCallback(object:MediaProjection.Callback(){override fun onStop(){releaseCapture(false);stopSelf()}},Handler(mainLooper))
  capture();return START_NOT_STICKY
 }
 private fun capture(){
  val m=DisplayMetrics()
  @Suppress("DEPRECATION") (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(m)
  reader=ImageReader.newInstance(m.widthPixels,m.heightPixels,PixelFormat.RGBA_8888,2)
  display=projection?.createVirtualDisplay("CHECKER",m.widthPixels,m.heightPixels,m.densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader?.surface,null,null)
  reader?.setOnImageAvailableListener({r->
   if(handled)return@setOnImageAvailableListener
   val image=r.acquireLatestImage()?:return@setOnImageAvailableListener
   handled=true
   try{
    val plane=image.planes[0];val pixel=plane.pixelStride;val row=plane.rowStride
    val bitmap=android.graphics.Bitmap.createBitmap(row/pixel,image.height,android.graphics.Bitmap.Config.ARGB_8888)
    bitmap.copyPixelsFromBuffer(plane.buffer)
    val cropped=android.graphics.Bitmap.createBitmap(bitmap,0,0,m.widthPixels,m.heightPixels);bitmap.recycle();image.close()
    val recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    recognizer.process(InputImage.fromBitmap(cropped,0)).addOnSuccessListener{result->
     cropped.recycle()
     if(result.text.isBlank())publish("No readable question was found on this screen.")
     else GeminiAnswerer.answer(this,result.text){publish(it)}
    }.addOnFailureListener{cropped.recycle();publish("Text recognition failed. Please try again.")}.addOnCompleteListener{recognizer.close();releaseCapture();stopSelf()}
   }catch(e:Exception){try{image.close()}catch(_:Exception){};publish("Screen capture could not be processed.");releaseCapture();stopSelf()}
  },Handler(mainLooper))
 }
 private fun publish(text:String){startService(Intent(this,FloatingWidgetService::class.java));Handler(mainLooper).postDelayed({sendBroadcast(Intent("com.imnotseyren.checker.SHOW_ANSWER").setPackage(packageName).putExtra("answer",text))},250)}
 private fun releaseCapture(stopProjection:Boolean=true){if(releasing)return;releasing=true;try{display?.release()}catch(_:Exception){};display=null;try{reader?.close()}catch(_:Exception){};reader=null;val active=projection;projection=null;if(stopProjection)try{active?.stop()}catch(_:Exception){};releasing=false}
 override fun onDestroy(){releaseCapture();super.onDestroy()}
 override fun onBind(intent:Intent?):IBinder?=null
}
