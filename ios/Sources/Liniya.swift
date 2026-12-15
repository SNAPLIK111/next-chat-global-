import SwiftUI
import PhotosUI
import AVFoundation
import UniformTypeIdentifiers
import MessageUI

let ink=Color(red:0.95,green:0.96,blue:0.98)
let accent=Color(red:0.44,green:0.88,blue:0.80)
let surface=Color(red:0.03,green:0.04,blue:0.06)
let panel=Color(red:0.075,green:0.095,blue:0.125)
let elevated=Color(red:0.12,green:0.16,blue:0.20)
let outgoing=Color(red:0.13,green:0.26,blue:0.25)
let onAccent=Color(red:0.035,green:0.14,blue:0.12)
func clock(_ t:Int)->String{Date(timeIntervalSince1970:Double(t)).formatted(date:.omitted,time:.shortened)}
struct Avatar:View {
 var name:String;var data:String="";var size:CGFloat=52
 var body:some View{Group{if let d=Data(base64Encoded:data),let im=UIImage(data:d){Image(uiImage:im).resizable().scaledToFill()}else{Text(String(name.prefix(1)).uppercased()).font(.system(size:size*0.43,weight:.semibold)).foregroundStyle(accent).frame(maxWidth:.infinity,maxHeight:.infinity).background(accent.opacity(0.13))}}.frame(width:size,height:size).clipShape(Circle())}
}
struct Primary:ButtonStyle{func makeBody(configuration:Configuration)->some View{configuration.label.font(.headline).frame(maxWidth:.infinity).padding(14).foregroundStyle(onAccent).background(accent.opacity(configuration.isPressed ? 0.75:1),in:RoundedRectangle(cornerRadius:16))}}
@main struct LiniyaApp:App{
 @StateObject var store=Store()
 var body:some Scene{WindowGroup{Root().environmentObject(store).tint(accent).preferredColorScheme(.dark)}}
}
struct Root:View{
 @EnvironmentObject var store:Store
 var body:some View{Group{if store.me==nil{Login()}else{Home()}}.task{await store.restore();while !Task.isCancelled{await store.refresh();try? await Task.sleep(nanoseconds:1_800_000_000)}}.alert("Линия",isPresented:Binding(get:{store.error != nil},set:{if !$0{store.error=nil}})){Button("OK"){store.error=nil}}message:{Text(store.error ?? "")}.alert("Входящий звонок",isPresented:Binding(get:{store.incoming != nil},set:{_ in})){if let c=store.incoming{Button("Принять"){Task{await store.accept(c)}};Button("Отклонить",role:.cancel){Task{await store.decline(c)}}}}message:{Text((store.incoming?.caller_name ?? "")+(store.incoming?.video==1 ? " · Видео":" · Аудио"))}.fullScreenCover(item:$store.active){c in CallScreen(info:c,token:store.token,caller:store.isCaller){store.active=nil}}
 }
}
struct Login:View{
 @EnvironmentObject var store:Store;@State var login="";@State var pass="";@State var name=""
 var body:some View{ScrollView{VStack(alignment:.leading,spacing:16){HStack(spacing:10){Image(systemName:"bubble.left.and.bubble.right.fill").font(.system(size:36));Text("ЛИНИЯ").font(.system(size:30,weight:.bold))}.foregroundStyle(accent);Text("Вход в мессенджер").font(.largeTitle.bold()).foregroundStyle(ink);TextField("Логин (латиница)",text:$login).textInputAutocapitalization(.never).autocorrectionDisabled().padding().background(panel,in:RoundedRectangle(cornerRadius:14));SecureField("Пароль",text:$pass).padding().background(panel,in:RoundedRectangle(cornerRadius:14));TextField("Ваше имя (для регистрации)",text:$name).padding().background(panel,in:RoundedRectangle(cornerRadius:14));Button("Войти"){Task{await store.login(login,pass,name,register:false)}}.buttonStyle(Primary());Button("Создать аккаунт"){Task{await store.login(login,pass,name,register:true)}}.frame(maxWidth:.infinity).padding()}.padding(24)}.background(surface.ignoresSafeArea())}
}
struct Home:View{
 @EnvironmentObject var store:Store
 @State var selected=0
 @State var current:Chat?
 @State var chooser=false
 @State var query=""
 @State var filter="Все"
 var filtered:[Chat]{
  store.chats.filter{c in
   let matches=query.isEmpty || c.name.localizedCaseInsensitiveContains(query) || (c.last?.text.localizedCaseInsensitiveContains(query) ?? false)
   return matches && (filter=="Все" || filter=="Новые" && c.unread>0 || filter=="Личные" && c.kind=="dm" || filter=="Группы" && c.kind=="group")
  }
 }
 var body:some View{
  TabView(selection:$selected){
   NavigationStack{
    VStack(spacing:12){
     HStack(spacing:12){
      Image(systemName:"bubble.left.and.bubble.right.fill").font(.system(size:23,weight:.semibold)).foregroundStyle(onAccent).frame(width:44,height:44).background(accent,in:RoundedRectangle(cornerRadius:15))
      VStack(alignment:.leading,spacing:2){Text("Линия").font(.title2.bold());Text("Сообщения").font(.caption).foregroundStyle(.secondary)}
      Spacer()
      Button{chooser=true}label:{Image(systemName:"square.and.pencil").font(.title3).frame(width:44,height:44).background(elevated,in:RoundedRectangle(cornerRadius:15))}
      Button{selected=3}label:{Avatar(name:store.me?.name ?? "",data:store.me?.avatar ?? "",size:40)}
     }.padding(.horizontal)
     HStack{Image(systemName:"magnifyingglass").foregroundStyle(.secondary);TextField("Поиск по чатам",text:$query);if !query.isEmpty{Button{query=""}label:{Image(systemName:"xmark.circle.fill")}};Button{chooser=true}label:{Image(systemName:"person.badge.plus")}}
      .padding(13).background(panel,in:RoundedRectangle(cornerRadius:18)).padding(.horizontal)
     HStack(spacing:6){ForEach(["Все","Новые","Личные","Группы"],id:\.self){item in
      Button{filter=item}label:{Text(item).font(.subheadline.weight(.semibold)).frame(maxWidth:.infinity).padding(.vertical,10).foregroundStyle(filter==item ? accent:.secondary).background(filter==item ? outgoing:panel,in:RoundedRectangle(cornerRadius:14))}
     }}.padding(.horizontal)
     ScrollView{LazyVStack(spacing:0){
      if filtered.isEmpty{ContentUnavailableViewCompat(title:store.chats.isEmpty ? "Пока нет чатов":"Ничего не найдено",subtitle:store.chats.isEmpty ? "Найдите собеседника по имени или логину.":"Попробуйте другой запрос или фильтр.");Button("Новый чат"){chooser=true}.buttonStyle(Primary()).padding(.horizontal,40)}
      ForEach(filtered){c in Button{current=c}label:{ChatRow(chat:c)}.buttonStyle(.plain);Divider().padding(.leading,72)}
     }.padding(.horizontal)}
    }.padding(.top,5).background(surface)
    .toolbar(.hidden,for:.navigationBar)
    .navigationDestination(isPresented:Binding(get:{current != nil},set:{if !$0{current=nil}})){if let c=current{ThreadView(chat:c).toolbar(.visible,for:.navigationBar)}}
    .sheet(isPresented:$chooser){PeoplePicker{chat in chooser=false;current=chat}}
   }.tabItem{Label("Чаты",systemImage:"bubble.left.and.bubble.right")}.tag(0)
   NavigationStack{
    ScrollView{LazyVStack(spacing:0){
     if store.calls.isEmpty{ContentUnavailableViewCompat(title:"История звонков пуста",subtitle:"Откройте чат, чтобы позвонить.")}
     ForEach(store.calls){c in let own=c.caller==store.me?.id;let peer=own ? c.callee:c.caller
      HStack{Avatar(name:own ? c.callee_name:c.caller_name,size:48);VStack(alignment:.leading,spacing:5){Text(own ? c.callee_name:c.caller_name).font(.headline);Text((own ? "Исходящий":"Входящий")+" · "+clock(c.created)).font(.caption).foregroundStyle(.secondary)};Spacer();Button{Task{await store.dial(peer,video:false)}}label:{Image(systemName:"phone").padding(10).background(elevated,in:RoundedRectangle(cornerRadius:12))};Button{Task{await store.dial(peer,video:true)}}label:{Image(systemName:"video").padding(10).background(elevated,in:RoundedRectangle(cornerRadius:12))}}.padding(.vertical,12);Divider().padding(.leading,60)
     }
    }.padding()}.background(surface).navigationTitle("Звонки")
   }.tabItem{Label("Звонки",systemImage:"phone")}.tag(1)
   NavigationStack{SMSView().navigationTitle("SMS")}.tabItem{Label("SMS",systemImage:"message")}.tag(2)
   NavigationStack{ProfileView().navigationTitle("Профиль")}.tabItem{Label("Профиль",systemImage:"person.crop.circle")}.tag(3)
  }.background(surface)
 }
}
struct SMSView:View {
 @EnvironmentObject var store:Store
 @State var number=""
 @State var message=""
 @State var sending=false
 var body:some View{
  ScrollView{VStack(alignment:.leading,spacing:16){
   HStack(spacing:14){Image(systemName:"message.fill").font(.system(size:26)).foregroundStyle(accent).frame(width:62,height:62).background(panel,in:RoundedRectangle(cornerRadius:20));VStack(alignment:.leading,spacing:4){Text("Новое SMS").font(.title2.bold());Text("Через мобильного оператора").foregroundStyle(.secondary).font(.subheadline)}}
   Text("НОМЕР ПОЛУЧАТЕЛЯ").font(.caption.bold()).foregroundStyle(.secondary)
   TextField("+7 900 000-00-00",text:$number).keyboardType(.phonePad).padding(14).background(panel,in:RoundedRectangle(cornerRadius:14))
   Text("СООБЩЕНИЕ").font(.caption.bold()).foregroundStyle(.secondary)
   TextField("Текст SMS",text:$message,axis:.vertical).lineLimit(4...8).padding(14).background(panel,in:RoundedRectangle(cornerRadius:14))
   Button("Продолжить в SMS"){
    let cleaned=number.replacingOccurrences(of:"[() -]",with:"",options:.regularExpression)
    guard cleaned.range(of:"^\\+?[0-9]{3,15}$",options:.regularExpression) != nil else{store.error="Введите номер телефона";return}
    guard !message.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty else{store.error="Введите текст сообщения";return}
    guard MFMessageComposeViewController.canSendText() else{store.error="SMS недоступны на этом устройстве";return};sending=true
   }.buttonStyle(Primary())
   Text("Откроется системный экран отправки. Подтвердите SMS там. Стоимость зависит от тарифа оператора.").font(.footnote).foregroundStyle(.secondary)
  }.padding()}.background(surface).sheet(isPresented:$sending){SMSSheet(text:message,number:number)}
 }
}
struct ContentUnavailableViewCompat:View{let title:String;let subtitle:String;var body:some View{VStack(spacing:10){Image(systemName:"bubble.left.and.bubble.right").font(.system(size:42)).foregroundStyle(accent);Text(title).font(.title3.bold());Text(subtitle).font(.subheadline).foregroundStyle(.secondary).multilineTextAlignment(.center)}.frame(maxWidth:.infinity).padding(30)}}
struct ChatRow:View{let chat:Chat;var body:some View{HStack(spacing:13){Avatar(name:chat.name,data:chat.avatar);VStack(alignment:.leading,spacing:5){Text(chat.name).font(.headline).foregroundStyle(ink);Text(chat.last.map{$0.kind=="text" ? $0.text:"Вложение"} ?? "Начните разговор").foregroundStyle(.secondary).font(.subheadline).lineLimit(1)};Spacer();VStack(alignment:.trailing,spacing:6){if let l=chat.last{Text(clock(l.created)).font(.caption).foregroundStyle(.secondary)};if chat.unread>0{Text("\(chat.unread)").font(.caption.bold()).foregroundStyle(.white).padding(6).background(accent,in:Circle())}}}.padding(.vertical,12).padding(.horizontal,3)}}
struct PeoplePicker:View{
 @EnvironmentObject var store:Store;@Environment(\.dismiss)var dismiss;@State var query="";@State var people:[Person]=[];@State var group=false;@State var name="";@State var chosen=Set<Int>();let onPick:(Chat)->Void
 var body:some View{NavigationStack{VStack{Picker("Тип",selection:$group){Text("Личный чат").tag(false);Text("Группа").tag(true)}.pickerStyle(.segmented).padding(.horizontal);if group{TextField("Название группы",text:$name).padding()};TextField("Имя или @логин",text:$query).padding(12).background(surface,in:RoundedRectangle(cornerRadius:12)).padding(.horizontal);List(people){p in Button{if group{if chosen.contains(p.id){chosen.remove(p.id)}else{chosen.insert(p.id)}}else{Task{await create(["peer":p.id])}}}label:{HStack{Avatar(name:p.name,data:p.avatar,size:44);VStack(alignment:.leading){Text(p.name).foregroundStyle(ink);Text("@"+p.login).font(.caption).foregroundStyle(.secondary)};Spacer();if group{Image(systemName:chosen.contains(p.id) ? "checkmark.circle.fill":"circle")}}}}.listStyle(.plain);if group{Button("Создать группу"){Task{await create(["kind":"group","name":name,"members":Array(chosen)])}}.buttonStyle(Primary()).padding()}}.navigationTitle("Новый чат").toolbar{ToolbarItem(placement:.cancellationAction){Button("Закрыть"){dismiss()}}}.task(id:query){do{try await Task.sleep(nanoseconds:250_000_000);people=try await store.people(query)}catch{}}}}
 func create(_ body:[String:Any])async{do{onPick(try await store.create(body))}catch{store.report(error)}}
}
struct ProfileView:View{
 @EnvironmentObject var store:Store;@State var name="";@State var bio="";@State var image:PhotosPickerItem?
 var body:some View{ScrollView{VStack(spacing:16){Avatar(name:store.me?.name ?? "",data:store.me?.avatar ?? "",size:96);Text("@"+(store.me?.login ?? "")).foregroundStyle(.secondary);PhotosPicker(selection:$image,matching:.images){Label("Сменить фото",systemImage:"camera")};TextField("Имя",text:$name).padding().background(panel,in:RoundedRectangle(cornerRadius:14));TextField("О себе",text:$bio).padding().background(panel,in:RoundedRectangle(cornerRadius:14));Button("Сохранить"){Task{await store.profile(["name":name,"bio":bio])}}.buttonStyle(Primary());Button("Выйти",role:.destructive){Task{await store.signout()}}}.padding()}.background(surface).onAppear{name=store.me?.name ?? "";bio=store.me?.bio ?? ""}.onChange(of:image){item in Task{if let d=try? await item?.loadTransferable(type:Data.self),let ui=UIImage(data:d),let scaled=ui.thumbnailJPEG(max:280){await store.profile(["avatar":scaled.base64EncodedString()])}}}}
}
extension UIImage{func thumbnailJPEG(max:CGFloat)->Data?{let ratio=min(max/size.width,max/size.height,1);let s=CGSize(width:size.width*ratio,height:size.height*ratio);return UIGraphicsImageRenderer(size:s).image{_ in draw(in:CGRect(origin:.zero,size:s))}.jpegData(compressionQuality:0.72)}}
