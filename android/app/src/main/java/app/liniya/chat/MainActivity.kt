package app.liniya.chat

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.content.res.ColorStateList
import android.graphics.drawable.RippleDrawable
import android.text.TextWatcher
import android.text.Editable
import android.text.TextUtils
import android.text.InputType
import android.graphics.drawable.GradientDrawable
import android.media.MediaRecorder
import android.media.MediaPlayer
import android.net.Uri
import android.os.*
import android.util.Base64
import android.view.*
import android.widget.*
import org.json.*
import java.io.File
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executors

class MainActivity: Activity() {
 val ink=0xfff2f5f8.toInt(); val accent=0xff6fe1cb.toInt(); val muted=0xff939eae.toInt(); val bg=0xff080a0f.toInt()
 val panel=0xff131820.toInt(); val elevated=0xff1a222d.toInt(); val line=0xff232c38.toInt(); val onAccent=0xff09241f.toInt()
 val incomingBubble=0xff18212b.toInt(); val outgoingBubble=0xff21433f.toInt(); val danger=0xffff6477.toInt()
 var query="";var filter="Все";var lastMessageId=0;var scrollToBottom=true;var smsReturnThread=false
 var recordChatId=0;var recordStarted=0L;var voiceControl:DarkIcon?=null
 var smsNumber="";var smsText=""
 
 lateinit var root:LinearLayout; lateinit var storage:SessionStorage
 val main=Handler(Looper.getMainLooper()); val net=Executors.newSingleThreadExecutor(); val mediaNet=Executors.newSingleThreadExecutor()
 var token=""; var me=JSONObject(); var page="login"; var chat=JSONObject(); var conversations=listOf<JSONObject>(); var messages=listOf<JSONObject>()
 var listBody:LinearLayout?=null; var edit:EditText?=null; var chatScroll:ScrollView?=null; var latest=""; var polling=false; var closed=false
 var pendingFile:JSONObject?=null; var recorder:MediaRecorder?=null; var audioFile:File?=null; var attachmentBytes:ByteArray?=null
 var call:NativeCall?=null; var incomingId=0; var pendingPermission:(()->Unit)?=null; var incomingDialog:AlertDialog?=null
 val tick=object:Runnable{override fun run(){if(!closed){if(token.isNotEmpty())poll();main.postDelayed(this,1800)}}}
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);storage=SessionStorage(this);token=storage.read()?:"";showLogin();if(token.isNotEmpty())work({API.obj("/me",token)}){me=it;showChats()};main.post(tick)}
 fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
 fun rounded(color:Int,r:Int=18)=GradientDrawable().apply{setColor(color);cornerRadius=dp(r).toFloat()}
 fun col()=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
 fun row()=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
 fun label(s:String,size:Float=16f,color:Int=ink,bold:Boolean=false)=TextView(this).apply{text=s;textSize=size;setTextColor(color);if(bold)setTypeface(null,Typeface.BOLD)}
 fun ripple(color:Int,r:Int=16)=RippleDrawable(ColorStateList.valueOf(0x24ffffff),rounded(color,r),rounded(Color.WHITE,r))
 fun button(s:String,primary:Boolean=false,onClick:()->Unit)=TextView(this).apply{
  text=s;textSize=14f;gravity=Gravity.CENTER;minHeight=dp(46);setPadding(dp(15),dp(11),dp(15),dp(11));setTypeface(null,Typeface.BOLD)
  setTextColor(if(primary)onAccent else accent);background=ripple(if(primary)accent else elevated,14);isClickable=true;isFocusable=true;setOnClickListener{onClick()}
 }
 fun icon(name:String,description:String,primary:Boolean=false,size:Int=44,onClick:()->Unit)=DarkIcon(this,name,if(primary)onAccent else accent).apply{
  layoutParams=LinearLayout.LayoutParams(dp(size),dp(size));background=ripple(if(primary)accent else elevated,16);contentDescription=description;isClickable=true;isFocusable=true;setOnClickListener{onClick()}
 }
 fun iconStatic(name:String,color:Int=muted,size:Int=42)=DarkIcon(this,name,color).apply{layoutParams=LinearLayout.LayoutParams(dp(size),dp(size))}
 fun field(hint:String)=EditText(this).apply{
  this.hint=hint;textSize=16f;setTextColor(ink);setHintTextColor(muted);setSingleLine(true);setPadding(dp(16),dp(12),dp(16),dp(12));background=rounded(panel,17);minHeight=dp(48)
 }
 fun watch(e:EditText,block:(String)->Unit){e.addTextChangedListener(object:TextWatcher{override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){};override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){block(s?.toString()?:"")};override fun afterTextChanged(s:Editable?){} })}
 fun gap(p:LinearLayout,w:Int=8){val v=View(this);p.addView(v,LinearLayout.LayoutParams(dp(w),1))}
 fun separator(p:LinearLayout){val v=View(this);v.setBackgroundColor(line);p.addView(v,LinearLayout.LayoutParams(-1,dp(1)).apply{leftMargin=dp(66)})}
 fun centerText(s:String,size:Float=16f,color:Int=muted,bold:Boolean=false)=label(s,size,color,bold).apply{gravity=Gravity.CENTER}
 fun empty(p:LinearLayout,title:String,sub:String,action:String?=null,run:(()->Unit)?=null){
  val inner=col().apply{gravity=Gravity.CENTER;setPadding(dp(22),dp(38),dp(22),dp(22))}
  val mark=iconStatic("chat",accent,70);mark.background=rounded(panel,24);inner.addView(mark);space(inner,18)
  add(inner,centerText(title,19f,ink,true));space(inner,7);add(inner,centerText(sub,14f,muted));if(action!=null&&run!=null){space(inner,22);add(inner,button(action,true,run))};add(p,inner)
 }
 
 fun add(parent:LinearLayout,v:View,weight:Float=0f){parent.addView(v,if(parent.orientation==LinearLayout.VERTICAL)LinearLayout.LayoutParams(-1,if(weight>0)0 else -2,weight) else LinearLayout.LayoutParams(if(weight>0)0 else -2,-2,weight))}
 fun space(p:LinearLayout,h:Int=12){add(p,View(this).apply{layoutParams=LinearLayout.LayoutParams(-1,dp(h))});p.getChildAt(p.childCount-1).layoutParams.height=dp(h)}
 fun base(p:String){
  if(page=="thread"&&p!="thread"&&recorder!=null)cancelRecord()
  page=p;root=col().apply{setBackgroundColor(bg);setPadding(dp(16),dp(8),dp(16),0);isFocusableInTouchMode=true};setContentView(root);root.requestFocus()
  latest="";listBody=null;chatScroll=null;edit=null;voiceControl=null
  window.statusBarColor=bg;window.navigationBarColor=0xff0e1117.toInt()
 }
 fun bar(title:String,back:(()->Unit)?=null,actions:((LinearLayout)->Unit)?=null){
  val r=row().apply{minimumHeight=dp(64)}
  if(back!=null){r.addView(icon("back","Назад",false,42,back));gap(r,12)}
  val t=label(title,27f,ink,true);t.ellipsize=TextUtils.TruncateAt.END;t.maxLines=1;add(r,t,1f)
  actions?.invoke(r);add(root,r);space(root,8)
 }
 
 fun scroll(p:LinearLayout):LinearLayout{val l=col();val s=ScrollView(this).apply{isFillViewport=true;addView(l)};add(p,s,1f);chatScroll=s;return l}
 fun toast(s:String){Toast.makeText(this,s,Toast.LENGTH_SHORT).show()}
 fun <T> work(f:()->T, quiet:Boolean=false, done:(T)->Unit={}){net.execute{try{val result=f();main.post{if(!closed)done(result)}}catch(e:Exception){main.post{if(!closed&&!quiet){if(e is ApiError&&e.status==401&&token.isNotEmpty()){token="";storage.clear();showLogin()};toast(e.message?:"Нет связи с сервером")}}}}}
 fun showLogin(){
  base("login");val body=scroll(root);space(body,36)
  val mark=iconStatic("chat",onAccent,76);mark.background=rounded(accent,25);body.addView(mark)
  space(body,24);add(body,label("Линия",38f,ink,true));space(body,4);add(body,label("Вход в мессенджер",17f,muted));space(body,32)
  val l=field("Логин").apply{inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS}
  val p=field("Пароль").apply{inputType=129};val n=field("Ваше имя");n.visibility=View.GONE
  add(body,label("ЛОГИН",11f,muted,true));space(body,8);add(body,l);space(body,15);add(body,label("ПАРОЛЬ",11f,muted,true));space(body,8);add(body,p);space(body,12);add(body,n);space(body,12)
  var register=false
  val title=button("Войти",true){val data=j("login" to l.text.toString(),"password" to p.text.toString(),"name" to n.text.toString());work({API.obj(if(register)"/register" else "/login","",data)}){token=it.getString("token");storage.save(token);me=it.getJSONObject("user");showChats()}}
  add(body,title);space(body,10)
  val change=button("Создать аккаунт"){register=!register;n.visibility=if(register)View.VISIBLE else View.GONE;title.text=if(register)"Зарегистрироваться" else "Войти";(body.getChildAt(body.childCount-1) as? TextView)?.text=if(register)"Уже есть аккаунт" else "Создать аккаунт"}
  add(body,change)
 }
 fun tabs(selected:String){
  val r=row().apply{background=rounded(0xff0e1117.toInt(),22);setPadding(dp(3),dp(6),dp(3),dp(6))}
  listOf("Чаты" to "chat","Звонки" to "phone","SMS" to "sms","Профиль" to "profile").forEach{(v,g)->
   val active=v==selected;val tab=col().apply{gravity=Gravity.CENTER;setPadding(0,dp(2),0,dp(3));background=ripple(if(active)0xff203630.toInt() else 0xff0e1117.toInt(),18);isClickable=true;isFocusable=true;contentDescription=v;setOnClickListener{when(v){"Чаты"->showChats();"Звонки"->showCalls();"SMS"->showSms();else->showProfile()}}}
   val symbol=iconStatic(g,if(active)accent else muted,38);tab.addView(symbol);tab.addView(centerText(v,11f,if(active)accent else muted,true));r.addView(tab,LinearLayout.LayoutParams(0,dp(66),1f).apply{leftMargin=dp(2);rightMargin=dp(2)})
  };space(root,7);add(root,r);space(root,7)
 }
 fun avatar(name:String,data:String="",size:Int=48):View{
  val image=ImageView(this)
  if(data.isNotEmpty())try{val b=Base64.decode(data,Base64.DEFAULT);val bitmap=BitmapFactory.decodeByteArray(b,0,b.size);if(bitmap!=null){image.setImageBitmap(bitmap);image.scaleType=ImageView.ScaleType.CENTER_CROP;image.background=rounded(accent,size);image.clipToOutline=true;image.layoutParams=LinearLayout.LayoutParams(dp(size),dp(size));return image}}catch(_:Exception){}
  val colors=intArrayOf(0xff23635c.toInt(),0xff324c7c.toInt(),0xff65447b.toInt(),0xff73513c.toInt(),0xff4d566c.toInt())
  val color=colors[(name.hashCode() and Int.MAX_VALUE)%colors.size]
  val letters=name.trim().split(Regex("""\s+""")).take(2).mapNotNull{it.firstOrNull()}.joinToString("").uppercase().ifEmpty{"?"}
  return label(letters,(size*0.34f).coerceAtLeast(15f),ink,true).apply{gravity=Gravity.CENTER;background=rounded(color,size);layoutParams=LinearLayout.LayoutParams(dp(size),dp(size))}
 }
 
 fun time(t:Long)=if(t==0L)"" else SimpleDateFormat("HH:mm",Locale.getDefault()).format(Date(t*1000))
 fun showChats(){
  base("chats");query=""
  val header=row().apply{minimumHeight=dp(64)}
  val brand=iconStatic("chat",onAccent,42);brand.background=rounded(accent,15);header.addView(brand);gap(header,11)
  val title=col();add(title,label("Линия",25f,ink,true));add(title,label("Сообщения",12f,muted));add(header,title,1f)
  header.addView(icon("edit","Новый чат",false,46){choosePeople(false)});gap(header,8)
  val av=avatar(me.optString("name"),me.optString("avatar"),38);av.setOnClickListener{showProfile()};header.addView(av);add(root,header);space(root,9)
  val sr=row().apply{background=rounded(panel,18)}
  sr.addView(iconStatic("search",muted,43));val search=field("Поиск по чатам").apply{background=null;setPadding(0,dp(10),dp(8),dp(10));imeOptions=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH}
  add(sr,search,1f);sr.addView(icon("plus","Найти людей",false,45){choosePeople(false,search.text.toString())});add(root,sr);space(root,14)
  val chips=row();val names=listOf("Все","Новые","Личные","Группы");val filters=mutableListOf<TextView>()
  fun repaint(){filters.forEachIndexed{i,v->val chosen=names[i]==filter;v.background=ripple(if(chosen)0xff203630.toInt() else panel,14);v.setTextColor(if(chosen)accent else muted)}}
  names.forEach{item->val v=label(item,13f,muted,true).apply{gravity=Gravity.CENTER;setPadding(dp(6),dp(11),dp(6),dp(11));minHeight=dp(40);setOnClickListener{filter=item;repaint();renderChats()}};filters.add(v);chips.addView(v,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=dp(3);rightMargin=dp(3)})}
  repaint();add(root,chips);space(root,12)
  listBody=scroll(root);tabs("Чаты");watch(search){query=it;renderChats()};search.setOnEditorActionListener{_,_,_->choosePeople(false,search.text.toString());true};renderChats()
  work({API.list("/chats",token)},true){conversations=it;if(page=="chats")renderChats()}
 }
 fun lastText(last:JSONObject?):String=if(last==null)"Начните разговор" else when(last.optString("kind")){"text"->last.optString("text");"audio"->"Голосовое сообщение";"image"->"Фотография";else->"Документ"}
 fun renderChats(){
  val body=listBody?:return;val fingerprint=filter+"|"+query+"|"+conversations.toString();if(fingerprint==latest)return;latest=fingerprint
  val oldScroll=chatScroll?.scrollY?:0;body.removeAllViews()
  val shown=conversations.filter{c->(query.isBlank()||c.optString("name").contains(query,true)||lastText(c.optJSONObject("last")).contains(query,true))&&when(filter){"Новые"->c.optInt("unread")>0;"Личные"->c.optString("kind")=="dm";"Группы"->c.optString("kind")=="group";else->true}}
  if(shown.isEmpty()){if(conversations.isEmpty())empty(body,"Пока нет чатов","Найдите собеседника по имени или логину.","Новый чат"){choosePeople(false)} else empty(body,"Ничего не найдено","Попробуйте другой запрос или фильтр.","Сбросить"){filter="Все";showChats()};return}
  shown.forEach{c->
   val r=row().apply{setPadding(dp(3),dp(11),dp(3),dp(11));minimumHeight=dp(80);background=ripple(bg,15);setOnClickListener{openChat(c)}}
   val holder=FrameLayout(this);holder.addView(avatar(c.optString("name"),c.optString("avatar"),54),FrameLayout.LayoutParams(dp(54),dp(54)))
   if(c.optString("kind")=="dm"&&System.currentTimeMillis()/1000-c.optLong("seen")<65){val dot=View(this);dot.background=GradientDrawable().apply{setColor(accent);cornerRadius=dp(12).toFloat();setStroke(dp(3),bg)};holder.addView(dot,FrameLayout.LayoutParams(dp(15),dp(15),Gravity.BOTTOM or Gravity.END))}
   r.addView(holder,LinearLayout.LayoutParams(dp(54),dp(54)));gap(r,13)
   val v=col();val name=label(c.optString("name"),16f,ink,true).apply{maxLines=1;ellipsize=TextUtils.TruncateAt.END};add(v,name);space(v,5)
   val last=c.optJSONObject("last");add(v,label(lastText(last),14f,muted).apply{maxLines=1;ellipsize=TextUtils.TruncateAt.END});add(r,v,1f);gap(r,8)
   val side=col().apply{gravity=Gravity.END};add(side,centerText(time(last?.optLong("created")?:0L),11f,muted));space(side,6)
   val unread=c.optInt("unread");if(unread>0){val badge=centerText(if(unread>99)"99+" else unread.toString(),12f,onAccent,true).apply{background=rounded(accent,14);minWidth=dp(25);setPadding(dp(7),dp(4),dp(7),dp(4))};side.addView(badge)}
   add(r,side);add(body,r);separator(body)
  }
  chatScroll?.post{chatScroll?.scrollTo(0,oldScroll)}
 }
 
 fun choosePeople(group:Boolean,initial:String=""){base("people");bar(if(group)"Новая группа" else "Новый чат",{showChats()}){if(!group)add(it,button("Группа"){choosePeople(true)})};val search=field("Имя или @логин");search.setText(initial);add(root,search);val name=field("Название группы");if(group){space(root);add(root,name)};val body=scroll(root);val chosen=mutableSetOf<Int>();fun load(q:String){work({API.list("/people?q="+URLEncoder.encode(q.trim().removePrefix("@"),"UTF-8"),token)}){people->if(page!="people")return@work;body.removeAllViews();people.forEach{p->val r=row();r.setPadding(0,dp(11),0,dp(11));r.addView(avatar(p.optString("name"),p.optString("avatar")));add(r,label("  "+p.optString("name")+"\n  @"+p.optString("login"),16f),1f);if(group){val cb=CheckBox(this);cb.isChecked=p.optInt("id") in chosen;cb.setOnCheckedChangeListener{_,b->if(b)chosen.add(p.optInt("id")) else chosen.remove(p.optInt("id"))};add(r,cb)}else{r.setOnClickListener{createChat(j("peer" to p.optInt("id")))}};add(body,r)}}};search.setOnEditorActionListener{_,_,_->load(search.text.toString());true};add(root,button("Найти"){load(search.text.toString())});if(group){space(root);add(root,button("Создать группу",true){createChat(j("kind" to "group","name" to name.text.toString(),"members" to JSONArray(chosen.toList())))})};load(initial)}
 fun createChat(data:JSONObject){work({val id=API.obj("/chats",token,data).getInt("id");API.list("/chats",token).first{it.getInt("id")==id}}){openChat(it)}}
 fun openChat(c:JSONObject){
  if(recorder!=null)cancelRecord();chat=c;messages=emptyList();lastMessageId=0;scrollToBottom=true;base("thread")
  val h=row().apply{minimumHeight=dp(64)}
  h.addView(icon("back","Назад",false,40){showChats()});gap(h,9);h.addView(avatar(c.optString("name"),c.optString("avatar"),43));gap(h,10)
  val details=col();add(details,label(c.optString("name"),17f,ink,true).apply{maxLines=1;ellipsize=TextUtils.TruncateAt.END})
  val status=if(c.optString("kind")=="group")"Группа" else if(System.currentTimeMillis()/1000-c.optLong("seen")<65)"В сети" else "Личный чат"
  add(details,label(status,12f,if(status=="В сети")accent else muted));add(h,details,1f)
  if(c.optInt("peer")>0){h.addView(icon("phone","Аудиозвонок",false,40){startCall(c.optInt("peer"),false)});gap(h,6);h.addView(icon("video","Видеозвонок",false,40){startCall(c.optInt("peer"),true)})}
  add(root,h);space(root,8)
  listBody=scroll(root);chatScroll?.clipToPadding=false;chatScroll?.setPadding(0,dp(4),0,dp(6))
  val composer=row().apply{background=rounded(panel,24);setPadding(dp(5),dp(5),dp(5),dp(5))}
  val input=field("Написать сообщение").apply{background=null;setSingleLine(false);maxLines=4;inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE;setPadding(dp(8),dp(10),dp(4),dp(10))}
  edit=input;composer.addView(icon("clip","Вложения",false,44){attachmentMenu()});add(composer,input,1f)
  val voice=icon("mic","Голосовое сообщение",false,44){if(recorder==null)permissions(false){record()}else finishRecord()};voiceControl=voice
  composer.addView(voice);gap(composer,5)
  val sendButton=icon("send","Отправить",true,46){val t=input.text.toString().trim();if(t.isNotEmpty()){send(j("text" to t)){if(edit===input&&input.text.toString().trim()==t)input.text.clear()};scrollToBottom=true}}
  composer.addView(sendButton);sendButton.visibility=View.GONE;watch(input){sendButton.visibility=if(it.isBlank())View.GONE else View.VISIBLE};add(root,composer);space(root,7);refreshThread()
 }
 
 fun refreshThread(){val id=chat.optInt("id");work({val m=API.list("/chats/$id/messages",token);API.obj("/chats/$id/read",token,j());m},true){if(page=="thread"&&chat.optInt("id")==id){messages=it;renderMessages()}}}
 fun renderMessages(){
  val body=listBody?:return;val signature=messages.toString();if(signature==latest)return;latest=signature
  val oldScroll=chatScroll?.scrollY?:0;val last=messages.lastOrNull()?.optInt("id")?:0;val follow=scrollToBottom||lastMessageId!=last&&(chatScroll?.canScrollVertically(1)!=true)
  lastMessageId=last;scrollToBottom=false;body.removeAllViews()
  if(messages.isEmpty()){empty(body,"Начните разговор","Отправьте первое сообщение.");return}
  var previousDay=""
  messages.forEach{m->
   val date=SimpleDateFormat("d MMMM",Locale("ru")).format(Date(m.optLong("created")*1000))
   if(date!=previousDay){val header=row().apply{gravity=Gravity.CENTER};val tag=label(date,12f,muted,true).apply{background=rounded(panel,12);setPadding(dp(11),dp(5),dp(11),dp(5))};header.addView(tag);add(body,header);space(body,14);previousDay=date}
   val own=m.optInt("sender")==me.optInt("id");val r=row().apply{gravity=if(own)Gravity.END else Gravity.START;setPadding(dp(2),0,dp(2),0)}
   val b=col().apply{background=rounded(if(own)outgoingBubble else incomingBubble,18);setPadding(dp(13),dp(10),dp(13),dp(8))}
   if(!own&&chat.optString("kind")=="group"){add(b,label(m.optString("sender_name"),12f,accent,true));space(b,3)}
   val kind=m.optString("kind")
   if(kind=="text"){add(b,label(m.optString("text"),16f,ink).apply{maxWidth=dp(270);setLineSpacing(dp(2).toFloat(),1f)})}
   else{
    val fileRow=row();val sym=when(kind){"audio"->"play";"image"->"photo";else->"file"};fileRow.addView(iconStatic(sym,accent,38).apply{background=rounded(elevated,12)});gap(fileRow,9)
    val title=when(kind){"audio"->"Голосовое";"image"->"Фотография";else->m.optString("file_name")}
    val v=col();add(v,label(title,15f,ink,true).apply{maxWidth=dp(190);maxLines=2;ellipsize=TextUtils.TruncateAt.END});add(v,label(if(kind=="audio")"Нажмите для прослушивания" else "Нажмите, чтобы открыть",11f,muted));fileRow.addView(v);b.addView(fileRow)
   }
   space(b,5);val stamp=time(m.optLong("created"))+(if(m.optInt("edited")!=0)" · изм." else "")+(if(own)if(m.optInt("read")==1)"   ✓✓" else "   ✓" else "")
   add(b,label(stamp,10f,if(own)0xffa4d5ca.toInt() else muted).apply{gravity=Gravity.END})
   b.setOnClickListener{if(kind!="text")viewAttachment(m)};b.setOnLongClickListener{messageMenu(m);true}
   r.addView(b,LinearLayout.LayoutParams(-2,-2));add(body,r);space(body,7)
  }
  chatScroll?.post{if(follow)chatScroll?.fullScroll(View.FOCUS_DOWN) else chatScroll?.scrollTo(0,oldScroll)}
 }
 fun send(data:JSONObject,done:(()->Unit)?=null){
  val id=chat.optInt("id");work({API.obj("/chats/$id/messages",token,data)}){if(page=="thread"&&chat.optInt("id")==id){scrollToBottom=true;done?.invoke();refreshThread()}}
 }
 
 fun messageMenu(m:JSONObject){
  val own=m.optInt("sender")==me.optInt("id");val text=m.optString("kind")=="text"
  val choices=mutableListOf<String>();if(text)choices.add("Копировать");if(own&&text)choices.add("Изменить");if(own)choices.add("Удалить");if(!text)choices.add("Открыть")
  AlertDialog.Builder(this).setItems(choices.toTypedArray()){_,i->when(choices[i]){
   "Копировать"->{val clipboard=getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager;clipboard.setPrimaryClip(ClipData.newPlainText("Сообщение",m.optString("text")));toast("Скопировано")}
   "Открыть"->viewAttachment(m)
   "Изменить"->{val e=field("Сообщение");e.setText(m.optString("text"));AlertDialog.Builder(this).setTitle("Изменить сообщение").setView(e).setPositiveButton("Сохранить"){_,_->work({API.obj("/messages/"+m.optInt("id")+"/edit",token,j("text" to e.text.toString()))}){refreshThread()}}.setNegativeButton("Отмена",null).show()}
   "Удалить"->AlertDialog.Builder(this).setTitle("Удалить сообщение?").setMessage("Сообщение исчезнет из диалога у всех участников.").setPositiveButton("Удалить"){_,_->work({API.obj("/messages/"+m.optInt("id")+"/delete",token,j())}){refreshThread()}}.setNegativeButton("Отмена",null).show()
  }}.show()
 }
 fun attachmentMenu(){val options=arrayOf("Фотография","Документ",if(recorder==null)"Записать голосовое" else "Отправить запись","SMS через оператора");AlertDialog.Builder(this).setItems(options){_,i->when(i){0->pick("image/*",10);1->pick("*/*",11);2->if(recorder==null)permissions(false){record()}else finishRecord();3->{smsText=edit?.text?.toString()?:"";showSms(true)}}}.show()}
 
 fun pick(type:String,code:Int){startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{this.type=type;addCategory(Intent.CATEGORY_OPENABLE)},code)}
 fun readLimited(uri:Uri,limit:Int):ByteArray {return contentResolver.openInputStream(uri)!!.use{val out=java.io.ByteArrayOutputStream();val buf=ByteArray(8192);while(true){val n=it.read(buf);if(n<0)break;if(out.size()+n>limit)throw Exception("Файл слишком большой");out.write(buf,0,n)};out.toByteArray()}}
 override fun onActivityResult(req:Int,result:Int,data:Intent?){super.onActivityResult(req,result,data);if(result!=RESULT_OK)return;val u=data?.data?:return;if(req==13){try{contentResolver.openOutputStream(u)?.use{it.write(attachmentBytes?:byteArrayOf())};attachmentBytes=null;toast("Файл сохранён")}catch(e:Exception){toast("Не удалось сохранить файл")};return};try{val b=readLimited(u,8*1024*1024);val finalBytes=if(req==12){val bitmap=BitmapFactory.decodeByteArray(b,0,b.size)?:throw Exception("Неверное фото");val ratio=minOf(280f/bitmap.width,280f/bitmap.height,1f);val small=android.graphics.Bitmap.createScaledBitmap(bitmap,(bitmap.width*ratio).toInt().coerceAtLeast(1),(bitmap.height*ratio).toInt().coerceAtLeast(1),true);java.io.ByteArrayOutputStream().apply{small.compress(android.graphics.Bitmap.CompressFormat.JPEG,75,this)}.toByteArray()}else b;val str=Base64.encodeToString(finalBytes,Base64.NO_WRAP);if(req==12){work({API.obj("/me",token,j("avatar" to str))}){me=it;showProfile()}}else{val name=contentResolver.query(u,null,null,null,null)?.use{if(it.moveToFirst())it.getString(it.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME)) else "file"}?:"file";send(j("kind" to if(req==10)"image" else "file","data" to str,"file_name" to name))}}catch(e:Exception){toast(e.message?:"Не удалось открыть файл")}}
 fun record(){
  if(page!="thread")return
  try{val f=File(cacheDir,"voice-"+System.currentTimeMillis()+".m4a");audioFile=f;recordChatId=chat.optInt("id");recordStarted=System.currentTimeMillis()
   recorder=MediaRecorder().apply{setAudioSource(MediaRecorder.AudioSource.MIC);setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);setAudioEncoder(MediaRecorder.AudioEncoder.AAC);setOutputFile(f.absolutePath);prepare();start()}
   voiceControl?.tone=danger;voiceControl?.invalidate();edit?.hint="Запись… нажмите микрофон"
   toast("Запись началась")
  }catch(e:Exception){cancelRecord();toast("Не удалось записать звук")}
 }
 fun cancelRecord(){try{recorder?.release()}catch(_:Exception){};recorder=null;audioFile?.delete();audioFile=null;recordChatId=0;voiceControl?.tone=accent;voiceControl?.invalidate();edit?.hint="Написать сообщение"}
 fun finishRecord(){
  try{recorder?.stop();val f=audioFile?:return;val b=f.readBytes();if(b.size>8*1024*1024)throw Exception("Запись слишком большая");if(recordChatId==chat.optInt("id")&&page=="thread")send(j("kind" to "audio","data" to Base64.encodeToString(b,Base64.NO_WRAP),"file_name" to "voice.m4a"))}
  catch(e:Exception){toast(e.message?:"Ошибка записи")}finally{cancelRecord()}
 }
 
 fun viewAttachment(m:JSONObject){work({API.obj("/messages/"+m.optInt("id")+"/attachment",token)}){a->try{val b=Base64.decode(a.optString("data"),Base64.DEFAULT);when(a.optString("kind")){"image"->{val v=ImageView(this);v.setImageBitmap(BitmapFactory.decodeByteArray(b,0,b.size));v.adjustViewBounds=true;AlertDialog.Builder(this).setView(v).setPositiveButton("Закрыть",null).show()};"audio"->{val f=File(cacheDir,"play.m4a");f.writeBytes(b);MediaPlayer().apply{setDataSource(f.absolutePath);setOnCompletionListener{it.release()};prepare();start()}};else->{attachmentBytes=b;startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply{type="application/octet-stream";putExtra(Intent.EXTRA_TITLE,a.optString("file_name","file"))},13)}}}catch(e:Exception){toast("Не удалось открыть вложение")}}}
 fun showProfile(){
  base("profile");bar("Профиль");val content=scroll(root)
  val hero=col().apply{gravity=Gravity.CENTER;setPadding(dp(18),dp(22),dp(18),dp(22));background=rounded(panel,24)}
  hero.addView(avatar(me.optString("name"),me.optString("avatar"),92));space(hero,12);add(hero,centerText(me.optString("name"),24f,ink,true));space(hero,4);add(hero,centerText("@"+me.optString("login"),14f,accent));space(hero,14);add(hero,button("Изменить фотографию"){pick("image/*",12)});add(content,hero);space(content,22)
  add(content,label("Имя",13f,muted,true));space(content,6);val name=field("Имя");name.setText(me.optString("name"));add(content,name);space(content,14)
  add(content,label("О себе",13f,muted,true));space(content,6);val bio=field("О себе");bio.setText(me.optString("bio"));add(content,bio);space(content,16)
  add(content,button("Сохранить",true){work({API.obj("/me",token,j("name" to name.text.toString(),"bio" to bio.text.toString()))}){me=it;toast("Сохранено");showProfile()}})
  space(content,18);add(content,label("Аккаунт",15f,muted,true));space(content,9)
  add(content,button("Выйти из аккаунта"){AlertDialog.Builder(this).setTitle("Выйти?").setPositiveButton("Выйти"){_,_->val old=token;token="";storage.clear();work({API.obj("/logout",old,j())},true);showLogin()}.setNegativeButton("Отмена",null).show()}.apply{setTextColor(danger)})
  tabs("Профиль")
 }
 fun showSms(fromThread:Boolean=false){
  smsReturnThread=fromThread;base("sms");bar("SMS",if(fromThread)({openChat(chat)}) else null)
  val body=scroll(root);val head=row();val sym=iconStatic("sms",accent,62);sym.background=rounded(panel,20);head.addView(sym);gap(head,13);val txt=col();add(txt,label("Новое SMS",21f,ink,true));add(txt,label("Через мобильного оператора",13f,muted));add(head,txt,1f);add(body,head);space(body,24)
  add(body,label("НОМЕР ПОЛУЧАТЕЛЯ",11f,muted,true));space(body,8)
  val number=field("+7 900 000-00-00").apply{inputType=InputType.TYPE_CLASS_PHONE;setText(smsNumber)};add(body,number);watch(number){smsNumber=it}
  space(body,16);add(body,label("СООБЩЕНИЕ",11f,muted,true));space(body,8)
  val message=field("Текст SMS").apply{setSingleLine(false);inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE;minLines=4;maxLines=8;gravity=Gravity.TOP or Gravity.START;setText(smsText)}
  add(body,message);watch(message){smsText=it};space(body,15)
  add(body,button("Продолжить в SMS",true){val target=number.text.toString().trim().replace(Regex("[() -]"),"");val msg=message.text.toString();if(!target.matches(Regex("""\+?[0-9]{3,15}"""))){toast("Введите номер телефона");return@button};if(msg.isBlank()){toast("Введите текст сообщения");return@button};try{startActivity(Intent(Intent.ACTION_SENDTO,Uri.fromParts("smsto",target,null)).putExtra("sms_body",msg))}catch(_:Exception){toast("На устройстве нет приложения для SMS")}})
  space(body,11);add(body,label("Откроется системное приложение SMS. Подтвердите отправку там. Стоимость зависит от тарифа оператора.",13f,muted))
  if(!fromThread)tabs("SMS")
 }
 fun showCalls(){
  base("calls");bar("Звонки",null){it.addView(icon("plus","Новый звонок"){choosePeople(false)})}
  listBody=scroll(root);tabs("Звонки");work({API.list("/calls",token)},true){if(page=="calls")renderCalls(it)}
 }
 fun renderCalls(items:List<JSONObject>){
  val b=listBody?:return;val sig=items.toString();if(sig==latest)return;latest=sig;b.removeAllViews()
  if(items.isEmpty()){empty(b,"История пуста","Позвоните собеседнику из чата.","Открыть чаты"){showChats()};return}
  items.forEach{c->
   val own=c.optInt("caller")==me.optInt("id");val peer=if(own)c.optInt("callee") else c.optInt("caller");val name=if(own)c.optString("callee_name") else c.optString("caller_name")
   val r=row().apply{setPadding(dp(3),dp(11),dp(3),dp(11))};r.addView(avatar(name,"",50));gap(r,12)
   val v=col();add(v,label(name,16f,ink,true));space(v,4);add(v,label((if(own)"↗ Исходящий" else "↙ Входящий")+(if(c.optInt("video")==1)" · Видео" else "")+" · "+time(c.optLong("created")),12f,muted));add(r,v,1f)
   r.addView(icon("phone","Аудиозвонок",false,40){startCall(peer,false)});gap(r,7);r.addView(icon("video","Видеозвонок",false,40){startCall(peer,true)});add(b,r);separator(b)
  }
 }
 
 fun permissions(video:Boolean,next:()->Unit){val wanted=mutableListOf(Manifest.permission.RECORD_AUDIO);if(video)wanted+=Manifest.permission.CAMERA;val missing=wanted.filter{checkSelfPermission(it)!=PackageManager.PERMISSION_GRANTED};if(missing.isEmpty())next()else{pendingPermission=next;requestPermissions(missing.toTypedArray(),40)}}
 override fun onRequestPermissionsResult(code:Int,p:Array<out String>,results:IntArray){super.onRequestPermissionsResult(code,p,results);val next=pendingPermission;pendingPermission=null;if(results.isNotEmpty()&&results.all{it==PackageManager.PERMISSION_GRANTED})next?.invoke()else {toast("Необходим доступ к микрофону и камере");if(incomingId!=0)work({API.obj("/calls/$incomingId/end",token,j())},true)}}
 fun startCall(peer:Int,video:Boolean){if(call!=null)return;permissions(video){work({API.obj("/calls",token,j("peer" to peer,"video" to video))}){launchCall(it,true)}}}
 fun launchCall(info:JSONObject,caller:Boolean){incomingDialog?.dismiss();incomingDialog=null;val leave=if(page=="thread")chat else null;base("activecall");val nc=NativeCall(this,token,info,caller){call=null;if(leave!=null)openChat(leave)else showChats()};call=nc;root.addView(nc.view,LinearLayout.LayoutParams(-1,-1));nc.start()}
 fun poll(){if(polling)return;polling=true;val p=page;val id=chat.optInt("id");val t=token;net.execute{try{val calls=API.list("/calls",t);val chats=if(p=="chats")API.list("/chats",t)else emptyList();val msg=if(p=="thread"){val data=API.list("/chats/$id/messages",t);API.obj("/chats/$id/read",t,j());data}else emptyList();main.post{if(token!=t)return@post;if(page=="chats"&&p=="chats"){conversations=chats;renderChats()};if(page=="thread"&&p=="thread"&&chat.optInt("id")==id){messages=msg;renderMessages()};if(page=="calls")renderCalls(calls);val ring=calls.firstOrNull{it.optString("status")=="ringing"&&it.optInt("callee")==me.optInt("id")};if(ring==null){incomingDialog?.dismiss();incomingDialog=null;incomingId=0}else if(call==null&&ring.optInt("id")!=incomingId){incomingId=ring.optInt("id");incomingDialog=AlertDialog.Builder(this).setTitle(if(ring.optInt("video")==1)"Видеозвонок" else "Входящий звонок").setMessage(ring.optString("caller_name")).setCancelable(false).setPositiveButton("Принять"){_,_->permissions(ring.optInt("video")==1){work({API.obj("/calls/"+ring.optInt("id")+"/accept",t,j())}){launchCall(it,false)}}}.setNegativeButton("Отклонить"){_,_->work({API.obj("/calls/"+ring.optInt("id")+"/end",t,j())},true)}.show()}}}catch(_:Exception){}finally{main.post{polling=false}}}}
 override fun onBackPressed(){when(page){"activecall"->call?.end();"sms"->if(smsReturnThread)openChat(chat)else showChats();"thread","people","calls","profile"->showChats();else->super.onBackPressed()}}
 override fun onDestroy(){closed=true;main.removeCallbacks(tick);cancelRecord();call?.dispose();net.shutdown();mediaNet.shutdown();super.onDestroy()}
}
