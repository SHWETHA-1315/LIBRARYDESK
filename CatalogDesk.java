import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.security.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.*;
import java.awt.Desktop;

public class CatalogDesk {
  static final Path DATA=Path.of("data","catalog-v2.bin"), WEB=Path.of("web");
  static State db; static final Map<String,Account> sessions=new HashMap<>();
  record Account(String id,String name,String role,String salt,String hash) implements Serializable {}
  record Reminder(String id,String loan,String user,String title,String date,String due,String message) implements Serializable {}
  static final ZoneId ZONE=ZoneId.of("Asia/Kolkata");
  static LocalDate today(){return LocalDate.now(ZONE);}
  static String norm(String s){return s.trim().toUpperCase(Locale.ROOT);}
  static String hash(String password,String salt)throws Exception{
    PBEKeySpec spec=new PBEKeySpec(password.toCharArray(),Base64.getDecoder().decode(salt),120000,256);
    try{return Base64.getEncoder().encodeToString(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded());}finally{spec.clearPassword();}
  }
  static Account createAccount(String id,String name,String role,String password)throws Exception{
    check(id.matches("[A-Z0-9_-]{3,40}"),"Use 3–40 letters, numbers, hyphens or underscores in the ID.");
    check(password.length()>=8&&password.length()<=128,"Password must contain 8–128 characters.");
    check(db.accounts.stream().noneMatch(a->a.id().equals(id)),"This register number or ID already exists.");
    byte[] salt=new byte[16];new SecureRandom().nextBytes(salt);String b64=Base64.getEncoder().encodeToString(salt);
    return new Account(id,name,role,b64,hash(password,b64));
  }
  static boolean valid(Account a,String password)throws Exception{return password!=null&&password.length()<=128&&MessageDigest.isEqual(a.hash().getBytes(StandardCharsets.UTF_8),hash(password,a.salt()).getBytes(StandardCharsets.UTF_8));}
  static String password(Map<String,String> f){return f.getOrDefault("password","");}
  static boolean active(Loan l){return l.status.equals("ACTIVE")||l.status.equals("RETURN_PENDING");}
  static boolean generateReminders(LocalDate date){
    boolean changed=false;
    for(Loan l:db.loans){if(!active(l)||l.due.isBlank())continue;
      LocalDate due=LocalDate.parse(l.due);long remaining=ChronoUnit.DAYS.between(date,due);
      if(remaining<0||remaining>2)continue;
      String id=l.id+":"+date;
      if(db.reminders.stream().anyMatch(r->r.id().equals(id)))continue;
      String message=remaining==2?"Return in 2 days":remaining==1?"Return tomorrow":"Return today";
      db.reminders.add(new Reminder(id,l.id,l.user,book(l.book).title,date.toString(),l.due,message));changed=true;
    }
    return changed;
  }
  static synchronized void remindersNow()throws Exception{if(generateReminders(today()))save();}
  static String reminderJson(Reminder r){return obj("id",r.id(),"title",r.title(),"date",r.date(),"due",r.due(),"message",r.message(),"read",db.readReminders.contains(r.id()));}
  static String accountJson(Account a){return obj("id",a.id(),"name",a.name(),"role",a.role());}

  static class Book implements Serializable {
    String id,title,author,category,isbn; int total;
    Book(String i,String t,String a,String c,String n,int q){id=i;title=t;author=a;category=c;isbn=n;total=q;}
  }
  static class Loan implements Serializable {
    String id,book,user,status,requested,issued="",due="",returned="";
    Loan(String b,String u){id=UUID.randomUUID().toString();book=b;user=u;status="ISSUE_PENDING";requested=today().toString();}
  }
  static class State implements Serializable {
    ArrayList<Book> books=new ArrayList<>(); ArrayList<Loan> loans=new ArrayList<>();
    ArrayList<Account> accounts=new ArrayList<>();ArrayList<Reminder> reminders=new ArrayList<>();HashSet<String> readReminders=new HashSet<>();
  }
  static void save() throws Exception {Files.createDirectories(DATA.getParent()); Path tmp=DATA.resolveSibling("catalog.tmp"); try(var o=new ObjectOutputStream(Files.newOutputStream(tmp))){o.writeObject(db);} try{Files.move(tmp,DATA,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException e){Files.move(tmp,DATA,StandardCopyOption.REPLACE_EXISTING);}}
  static void load() throws Exception {
    if(Files.exists(DATA)){try(var in=new ObjectInputStream(Files.newInputStream(DATA))){db=(State)in.readObject();}return;}
    db=new State();
    save();
  }
  static int occupied(String id){return (int)db.loans.stream().filter(l->l.book.equals(id)&&(l.status.equals("ACTIVE")||l.status.equals("RETURN_PENDING"))).count();}
  static int available(Book b){return b.total-occupied(b.id);}
  static Book book(String id){return db.books.stream().filter(b->b.id.equals(id)).findFirst().orElseThrow(()->new IllegalArgumentException("Book not found."));}
  static Loan loan(String id){return db.loans.stream().filter(l->l.id.equals(id)).findFirst().orElseThrow(()->new IllegalArgumentException("Request not found."));}
  static String name(String id){return db.accounts.stream().filter(a->a.id().equals(id)).map(Account::name).findFirst().orElse(id);}
  static String q(String s){return "\""+s.replace("\\","\\\\").replace("\"","\\\"").replace("\n","\\n").replace("\r","\\r").replace("\t","\\t")+"\"";}
  static String obj(Object... args){StringJoiner j=new StringJoiner(",","{","}");for(int i=0;i<args.length;i+=2){Object v=args[i+1];j.add(q(args[i].toString())+":"+(v instanceof Number||v instanceof Boolean?v.toString():q(String.valueOf(v))));}return j.toString();}
  static String bookJson(Book b){return obj("id",b.id,"title",b.title,"author",b.author,"category",b.category,"isbn",b.isbn,"total",b.total,"available",available(b));}
  static String loanJson(Loan l){return obj("id",l.id,"bookId",l.book,"title",book(l.book).title,"user",l.user,"student",name(l.user),"status",l.status,"requested",l.requested,"issued",l.issued,"due",l.due,"returned",l.returned);}
  static String dashboard(Account a){
    StringJoiner b=new StringJoiner(",","[","]"),l=new StringJoiner(",","[","]"),r=new StringJoiner(",","[","]"),u=new StringJoiner(",","[","]");
    db.books.forEach(x->b.add(bookJson(x)));db.loans.stream().filter(x->a.role().equals("admin")||x.user.equals(a.id())).forEach(x->l.add(loanJson(x)));
    if(a.role().equals("admin"))db.accounts.stream().filter(x->x.role().equals("student")).forEach(x->u.add(accountJson(x)));
    else db.reminders.stream().filter(x->x.user().equals(a.id())).forEach(x->r.add(reminderJson(x)));
    return "{\"account\":"+accountJson(a)+",\"books\":"+b+",\"loans\":"+l+",\"students\":"+u+",\"reminders\":"+r+",\"today\":"+q(today().toString())+"}";
  }
  static Map<String,String> form(HttpExchange x)throws IOException {Map<String,String> m=new HashMap<>();String s=new String(x.getRequestBody().readNBytes(65536),StandardCharsets.UTF_8);for(String p:s.split("&")){String[] a=p.split("=",2);if(a.length==2)m.put(URLDecoder.decode(a[0],StandardCharsets.UTF_8),URLDecoder.decode(a[1],StandardCharsets.UTF_8));}return m;}
  static String req(Map<String,String> m,String key){String v=m.getOrDefault(key,"").trim();if(v.isEmpty()||v.length()>250)throw new IllegalArgumentException("Please enter a valid "+key+".");return v;}
  static void check(boolean c,String msg){if(!c)throw new IllegalArgumentException(msg);}
  static void send(HttpExchange x,int code,String type,byte[] b)throws IOException{x.getResponseHeaders().set("Content-Type",type);x.getResponseHeaders().set("Cache-Control","no-store");x.sendResponseHeaders(code,b.length);try(var o=x.getResponseBody()){o.write(b);}}
  static void json(HttpExchange x,int code,String body)throws IOException{send(x,code,"application/json; charset=utf-8",body.getBytes(StandardCharsets.UTF_8));}
  static synchronized void handle(HttpExchange x)throws IOException {
    try {
      String path=x.getRequestURI().getPath(), method=x.getRequestMethod();
      String origin=x.getRequestHeaders().getFirst("Origin");
      if(origin!=null&&!origin.equals("http://localhost:"+x.getLocalAddress().getPort())&&!origin.equals("http://127.0.0.1:"+x.getLocalAddress().getPort())){json(x,403,obj("error","Origin not allowed."));return;}
      if(!path.startsWith("/api/")){String file=switch(path){case "/"->"index.html";case "/app.js"->"app.js";case "/style.css"->"style.css";default->null;};if(file==null){json(x,404,obj("error","Not found"));return;}String type=file.endsWith(".js")?"text/javascript":file.endsWith(".css")?"text/css":"text/html";send(x,200,type+"; charset=utf-8",Files.readAllBytes(WEB.resolve(file)));return;}
      if(path.equals("/api/setup-status")&&method.equals("GET")){json(x,200,obj("required",db.accounts.isEmpty()));return;}
      if(path.equals("/api/setup")&&method.equals("POST")){
        check(db.accounts.isEmpty(),"Setup already completed.");var f=form(x);
        db.accounts.add(createAccount(norm(req(f,"id")),req(f,"name"),"admin",password(f)));save();json(x,200,obj("ok",true));return;
      }
      if(path.equals("/api/login")&&method.equals("POST")){
        var f=form(x);Account a=db.accounts.stream().filter(u->u.id().equals(norm(f.getOrDefault("id","")))&&u.role().equals(f.get("role"))).findFirst().orElse(null);
        if(a==null||!valid(a,password(f))){json(x,401,obj("error","Incorrect ID or password."));return;}String token=UUID.randomUUID().toString();sessions.put(token,a);json(x,200,obj("token",token));return;
      }
      String token=x.getRequestHeaders().getFirst("X-Session");Account a=sessions.get(token);if(a==null){json(x,401,obj("error","Please sign in."));return;}
      if(path.equals("/api/state")&&method.equals("GET")){remindersNow();json(x,200,dashboard(a));return;}
      if(!method.equals("POST")){json(x,405,obj("error","Method not allowed"));return;}
      var f=form(x);
      if(path.equals("/api/logout")){sessions.remove(token);json(x,200,obj("ok",true));return;}
      if(path.equals("/api/reminder-read")){
        check(a.role().equals("student"),"Students only.");String id=req(f,"id");
        check(db.reminders.stream().anyMatch(r->r.id().equals(id)&&r.user().equals(a.id())),"Reminder not found.");db.readReminders.add(id);
      }else if(path.equals("/api/password")){
        check(valid(a,f.get("current")),"Incorrect current password.");
        String pw=password(f);check(pw.length()>=8&&pw.length()<=128,"Password must contain 8–128 characters.");
        byte[] salt=new byte[16];new SecureRandom().nextBytes(salt);String b64=Base64.getEncoder().encodeToString(salt);
        Account updated=new Account(a.id(),a.name(),a.role(),b64,hash(pw,b64));
        db.accounts.set(db.accounts.indexOf(a),updated);sessions.entrySet().removeIf(e->e.getValue().id().equals(a.id()));sessions.put(token,updated);
      }else if(path.equals("/api/issue")){
        check(a.role().equals("student"),"Students only.");Book b=book(req(f,"book"));check(available(b)>0,"No copies available.");
        check(db.loans.stream().noneMatch(l->l.user.equals(a.id())&&l.book.equals(b.id)&&Set.of("ACTIVE","RETURN_PENDING","ISSUE_PENDING").contains(l.status)),"You already have this book or a pending request.");
        db.loans.add(new Loan(b.id,a.id()));
      }else if(path.equals("/api/return")){
        Loan l=loan(req(f,"loan"));check(a.role().equals("student")&&l.user.equals(a.id())&&l.status.equals("ACTIVE"),"This book cannot be returned by this account.");l.status="RETURN_PENDING";l.requested=today().toString();
      }else{
        check(a.role().equals("admin"),"Administrator access required.");
        if(path.equals("/api/student")){
          db.accounts.add(createAccount(norm(req(f,"id")),req(f,"name"),"student",password(f)));
        }else if(path.equals("/api/decision")){
          Loan l=loan(req(f,"loan"));String decision=req(f,"decision");check(Set.of("approve","reject").contains(decision),"Invalid decision.");
          if(l.status.equals("ISSUE_PENDING")){if(decision.equals("approve")){check(available(book(l.book))>0,"No available copies. Reject the request or wait for a return.");l.status="ACTIVE";l.issued=today().toString();l.due=today().plusDays(15).toString();}else l.status="REJECTED";}
          else if(l.status.equals("RETURN_PENDING")){if(decision.equals("approve")){l.status="RETURNED";l.returned=today().toString();db.reminders.stream().filter(r->r.loan().equals(l.id)).forEach(r->db.readReminders.add(r.id()));}else l.status="ACTIVE";}
          else throw new IllegalArgumentException("This request was already processed.");
        }else if(path.equals("/api/book")){
          String id=f.getOrDefault("id","");String title=req(f,"title"),author=req(f,"author"),cat=req(f,"category"),isbn=req(f,"isbn");int total=Integer.parseInt(req(f,"total"));check(total>=0&&total<=10000,"Copies must be between 0 and 10000.");
          check(db.books.stream().noneMatch(b->(b.isbn.equalsIgnoreCase(isbn)||(b.title.equalsIgnoreCase(title)&&b.author.equalsIgnoreCase(author)))&&!b.id.equals(id)),"Book or catalog code already exists. Edit its copy count instead.");
          if(id.isBlank())db.books.add(new Book(UUID.randomUUID().toString(),title,author,cat,isbn,total));
          else{Book b=book(id);check(total>=occupied(id),"Total cannot be below checked-out copies.");b.title=title;b.author=author;b.category=cat;b.isbn=isbn;b.total=total;}
        }else {json(x,404,obj("error","Not found."));return;}
      }
      save();json(x,200,obj("ok",true));
    }catch(IllegalArgumentException e){json(x,400,obj("error",e.getMessage()==null?"Invalid input.":e.getMessage()));}catch(Exception e){e.printStackTrace();try{load();}catch(Exception ignored){}json(x,500,obj("error","Could not complete operation. Please try again."));}
  }
  static void selfTest(){
    db=new State();Book b=new Book("test","Test book","Author","Test","TEST",1);db.books.add(b);
    Loan l=new Loan(b.id,"REGTEST");l.status="ACTIVE";LocalDate issue=LocalDate.of(2027,1,1);l.issued=issue.toString();l.due=issue.plusDays(15).toString();db.loans.add(l);
    if(generateReminders(issue.plusDays(12)))throw new AssertionError("Too early");
    for(int i=13;i<=15;i++){if(!generateReminders(issue.plusDays(i)))throw new AssertionError("Missing day "+i);if(generateReminders(issue.plusDays(i)))throw new AssertionError("Duplicate");}
    if(db.reminders.size()!=3||generateReminders(issue.plusDays(16)))throw new AssertionError("Wrong schedule");
    l.status="RETURNED";db.reminders.clear();if(generateReminders(issue.plusDays(15)))throw new AssertionError("Returned loan reminder");
    System.out.println("PASS: day 13, 14 and 15; no early/late/duplicate or returned-book reminders.");
  }
  static void openApp(String url){
    try{
      if(System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win")){
        for(String root:List.of(System.getenv().getOrDefault("ProgramFiles(x86)",""),System.getenv().getOrDefault("ProgramFiles",""),System.getenv().getOrDefault("LOCALAPPDATA",""))){
          if(root.isBlank())continue;
          for(String rel:List.of("Microsoft/Edge/Application/msedge.exe","Google/Chrome/Application/chrome.exe")){
            Path exe=Path.of(root,rel);if(Files.isRegularFile(exe)){new ProcessBuilder(exe.toString(),"--app="+url).start();return;}
          }
        }
      }
      if(Desktop.isDesktopSupported()&&Desktop.getDesktop().isSupported(Desktop.Action.BROWSE))Desktop.getDesktop().browse(URI.create(url));
    }catch(Exception ignored){System.out.println("Open "+url+" manually.");}
  }
  public static void main(String[] args)throws Exception{
    if(Arrays.asList(args).contains("--self-test")){selfTest();return;}
    load();int port=8080;for(String arg:args)if(arg.matches("[0-9]+"))port=Integer.parseInt(arg);
    HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",port),0);server.createContext("/",CatalogDesk::handle);server.start();
    ScheduledExecutorService scheduler=Executors.newSingleThreadScheduledExecutor();scheduler.scheduleAtFixedRate(()->{try{remindersNow();}catch(Exception e){e.printStackTrace();}},0,1,TimeUnit.MINUTES);
    String url="http://localhost:"+port;System.out.println("LibraryDesk running at "+url+" (Ctrl+C to stop)");
    if(Arrays.asList(args).contains("--desktop"))openApp(url);
  }
}
