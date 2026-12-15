import Foundation
import Security
import SwiftUI

struct Person: Codable, Identifiable { let id: Int; let login: String; let name: String; let avatar: String; let bio: String; let seen: Int }
struct LastMessage: Codable { let id: Int; let text: String; let kind: String; let created: Int }
struct Chat: Codable, Identifiable { let id: Int; let kind: String; let name: String; let peer: Int; let avatar: String; let seen: Int; let unread: Int; let last: LastMessage? }
struct Message: Codable, Identifiable { let id: Int; let chat: Int; let sender: Int; let sender_name: String; let text: String; let kind: String; let file_name: String; let created: Int; let edited: Int; let read: Int }
struct CallInfo: Codable, Identifiable { let id: Int; let caller: Int; let callee: Int; let caller_name: String; let callee_name: String; let video: Int; let status: String; let created: Int; let updated: Int }
struct Auth: Codable { let token: String; let user: Person }
struct ID: Codable { let id: Int }
struct Okay: Codable { let ok: Bool }
struct Attachment: Codable { let data: String; let file_name: String; let kind: String }
struct APIError: Error, LocalizedError { let text: String; let status: Int; var errorDescription: String? { text } }

enum SessionKey {
 static let query: [String: Any] = [kSecClass as String:kSecClassGenericPassword,kSecAttrService as String:"app.liniya.chat",kSecAttrAccount as String:"session"]
 static func read()->String? { var q=query;q[kSecReturnData as String]=true;q[kSecMatchLimit as String]=kSecMatchLimitOne;var item:CFTypeRef?;guard SecItemCopyMatching(q as CFDictionary,&item)==errSecSuccess,let d=item as? Data else{return nil};return String(data:d,encoding:.utf8) }
 static func save(_ value:String) { clear();var q=query;q[kSecValueData as String]=Data(value.utf8);q[kSecAttrAccessible as String]=kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly;SecItemAdd(q as CFDictionary,nil) }
 static func clear(){SecItemDelete(query as CFDictionary)}
}
enum API {
 static let base = "https://render-next-chat.onrender.com"
 static func request(_ path:String,token:String="",body:[String:Any]?=nil) async throws -> Data {
  guard let url=URL(string:base+path) else {throw APIError(text:"Неверный адрес",status:0)}
  var req=URLRequest(url:url,timeoutInterval:80);req.setValue("application/json",forHTTPHeaderField:"Accept");if !token.isEmpty{req.setValue("Bearer "+token,forHTTPHeaderField:"Authorization")}
  if let body { req.httpMethod="POST";req.setValue("application/json",forHTTPHeaderField:"Content-Type");req.httpBody=try JSONSerialization.data(withJSONObject:body) }
  let (data,response)=try await URLSession.shared.data(for:req)
  guard let res=response as? HTTPURLResponse else {throw APIError(text:"Нет ответа сервера",status:0)}
  guard (200..<300).contains(res.statusCode) else {let obj=(try? JSONSerialization.jsonObject(with:data)) as? [String:Any];throw APIError(text:obj?["detail"] as? String ?? "Ошибка сервера",status:res.statusCode)}
  return data
 }
 static func get<T:Decodable>(_ path:String,token:String="",body:[String:Any]?=nil) async throws -> T {try JSONDecoder().decode(T.self,from:await request(path,token:token,body:body))}
}
@MainActor final class Store:ObservableObject {
 @Published var me:Person?; @Published var chats:[Chat]=[]; @Published var calls:[CallInfo]=[]; @Published var error:String?;@Published var incoming:CallInfo?;@Published var active:CallInfo?;@Published var isCaller=false
 var token=SessionKey.read() ?? "";var busy=false;var ringing=0
 func restore()async{if token.isEmpty{return};do{me=try await API.get("/me",token:token)}catch{report(error)}}
 func login(_ l:String,_ p:String,_ n:String,register:Bool)async{guard !busy else{return};busy=true;defer{busy=false};do{let a:Auth=try await API.get(register ? "/register":"/login",body:["login":l,"password":p,"name":n]);token=a.token;SessionKey.save(token);me=a.user;await refresh()}catch{report(error)}}
 func report(_ e:Error){if let api=e as? APIError,api.status==401,!token.isEmpty{token="";me=nil;SessionKey.clear()};error=e.localizedDescription}
 func refresh()async{guard me != nil else{return};let t=token;do{let list:[Chat]=try await API.get("/chats",token:t);let cs:[CallInfo]=try await API.get("/calls",token:t);guard token==t else{return};chats=list;calls=cs;if let ring=cs.first(where:{$0.status=="ringing" && $0.callee==me?.id}){if active==nil && ring.id != ringing{ringing=ring.id;incoming=ring}}else{incoming=nil;ringing=0}}catch{if let api=error as? APIError,api.status==401{report(error)}}}
 func people(_ q:String)async throws->[Person]{var parts=URLComponents();parts.queryItems=[URLQueryItem(name:"q",value:q)];return try await API.get("/people"+(parts.string ?? ""),token:token)}
 func create(_ data:[String:Any])async throws->Chat{let id:ID=try await API.get("/chats",token:token,body:data);let list:[Chat]=try await API.get("/chats",token:token);chats=list;guard let c=list.first(where:{$0.id==id.id})else{throw APIError(text:"Чат не найден",status:404)};return c}
 func profile(_ data:[String:Any])async{do{me=try await API.get("/me",token:token,body:data)}catch{report(error)}}
 func signout()async{let t=token;token="";me=nil;chats=[];calls=[];SessionKey.clear();_ = try? await API.request("/logout",token:t,body:[:])}
 func dial(_ peer:Int,video:Bool)async{guard active==nil else{return};guard await MediaPermissions.allowed(video:video) else {error="Разрешите доступ к микрофону и камере в настройках.";return};do{let c:CallInfo=try await API.get("/calls",token:token,body:["peer":peer,"video":video]);isCaller=true;active=c}catch{report(error)}}
 func accept(_ c:CallInfo)async{incoming=nil;guard await MediaPermissions.allowed(video:c.video==1) else{await decline(c);error="Не предоставлены разрешения.";return};do{let a:CallInfo=try await API.get("/calls/\(c.id)/accept",token:token,body:[:]);isCaller=false;active=a}catch{report(error)}}
 func decline(_ c:CallInfo)async{incoming=nil;_ = try? await API.request("/calls/\(c.id)/end",token:token,body:[:])}
}
