package app.liniya.chat

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

/** Small vector icons drawn natively; no image dependencies. */
class DarkIcon(context:Context,val glyph:String,var tone:Int):View(context){
 private val p=Paint(Paint.ANTI_ALIAS_FLAG).apply{strokeWidth=1.75f;style=Paint.Style.STROKE;strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND}
 override fun onDraw(canvas:Canvas){
  super.onDraw(canvas)
  val s=minOf(width,height)*0.52f/24f
  canvas.save();canvas.translate((width-24*s)/2f,(height-24*s)/2f);canvas.scale(s,s);p.color=tone
  fun line(a:Float,b:Float,c:Float,d:Float){canvas.drawLine(a,b,c,d,p)}
  fun path(vararg points:Float){val q=Path();q.moveTo(points[0],points[1]);for(i in 2 until points.size step 2)q.lineTo(points[i],points[i+1]);canvas.drawPath(q,p)}
  fun box(l:Float,t:Float,r:Float,b:Float,round:Float=3f){canvas.drawRoundRect(RectF(l,t,r,b),round,round,p)}
  when(glyph){
   "search"->{canvas.drawCircle(10f,10f,6f,p);line(14.5f,14.5f,21f,21f)}
   "back"->path(14f,5f,7f,12f,14f,19f)
   "plus"->{line(12f,5f,12f,19f);line(5f,12f,19f,12f)}
   "chat"->{path(4f,5f,20f,5f,20f,17f,10f,17f,4f,21f,4f,5f);line(8f,9f,16f,9f);line(8f,13f,14f,13f)}
   "sms"->{box(3f,4f,21f,17f);path(7f,17f,7f,21f,12f,17f);line(7f,9f,17f,9f);line(7f,12.5f,13f,12.5f)}
   "phone"->{val q=Path();q.moveTo(6f,3.8f);q.lineTo(9f,3.8f);q.lineTo(11f,8.5f);q.lineTo(8.5f,10.5f);q.cubicTo(10f,14f,12f,16f,15.5f,17f);q.lineTo(18f,14.5f);q.lineTo(21f,16.5f);q.lineTo(20.5f,20.5f);q.cubicTo(12f,23f,1f,11f,3.5f,5f);q.close();canvas.drawPath(q,p)}
   "video"->{box(3f,6f,15f,18f);path(15f,10f,21f,7f,21f,17f,15f,14f)}
   "profile"->{canvas.drawCircle(12f,8f,3.8f,p);val q=Path();q.moveTo(4f,21f);q.cubicTo(4f,12f,20f,12f,20f,21f);canvas.drawPath(q,p)}
   "send"->{path(3f,7f,21f,3f,16f,21f,11f,13f,3f,7f);line(11f,13f,21f,3f)}
   "mic"->{box(9f,3f,15f,14f,3f);canvas.drawArc(RectF(6f,6f,18f,18f),0f,180f,false,p);line(12f,18f,12f,21f);line(9f,21f,15f,21f)}
   "clip"->{val q=Path();q.moveTo(8f,11f);q.lineTo(14f,5f);q.cubicTo(19f,0f,25f,7f,20f,12f);q.lineTo(11f,21f);q.cubicTo(6f,25f,0f,19f,4f,15f);q.lineTo(14f,5f);canvas.drawPath(q,p)}
   "edit"->{path(4f,16f,16f,4f,20f,8f,8f,20f,4f,20f,4f,16f);line(14f,6f,18f,10f)}
   "stop"->box(6f,6f,18f,18f,2f)
   "more"->{p.style=Paint.Style.FILL;for(x in listOf(5f,12f,19f))canvas.drawCircle(x,12f,1.5f,p);p.style=Paint.Style.STROKE}
   "photo"->{box(3f,4f,21f,20f);canvas.drawCircle(8f,9f,2f,p);path(4f,18f,11f,12f,15f,16f,18f,13f,21f,16f)}
   "file"->{path(6f,3f,14f,3f,20f,9f,20f,21f,6f,21f,6f,3f);path(14f,3f,14f,9f,20f,9f)}
   "play"->path(7f,4f,20f,12f,7f,20f,7f,4f)
   "end"->{path(4f,14f,4f,9f,8f,7f,16f,7f,20f,9f,20f,14f,16f,14f,15f,11f,9f,11f,8f,14f,4f,14f)}
  }
  canvas.restore()
 }
}
