"""Run only against a fresh temporary instance; never against real library data."""
import json, sys, urllib.request, urllib.parse, urllib.error, datetime
base=sys.argv[1] if len(sys.argv)>1 else 'http://127.0.0.1:8765'
def call(path,token='',data=None,expected=200):
    req=urllib.request.Request(base+'/api/'+path,data=urllib.parse.urlencode(data).encode() if data is not None else None,headers={'X-Session':token,'Content-Type':'application/x-www-form-urlencoded'})
    try:
        with urllib.request.urlopen(req) as r: code=r.status;payload=json.load(r)
    except urllib.error.HTTPError as e:code=e.code;payload=json.load(e)
    assert code==expected,(path,code,payload)
    return payload
def login(id,pw,role):return call('login',data={'id':id,'password':pw,'role':role})['token']
def state(t):return call('state',t)
assert call('setup-status')['required']
call('setup',data={'id':'librarian','name':'Test Admin','password':'testAdmin!23'})
assert not call('setup-status')['required']
call('setup',data={'id':'secondadmin','name':'Wrong','password':'testAdmin!23'},expected=400)
admin=login('librarian','testAdmin!23','admin')
assert not state(admin)['books'] and not state(admin)['students'] and not state(admin)['loans']
call('login',data={'id':'ST001','password':'student123','role':'student'},expected=401)
def register(id):return call('student',admin,{'id':id,'name':'Test Student','password':'testStudent!23'})
register('20270001');register('20270002')
call('student',admin,{'id':'20270001','name':'Duplicate','password':'testStudent!23'},400)
student=login('20270001','testStudent!23','student');other=login('20270002','testStudent!23','student')
assert not state(student)['students']
call('student',student,{'id':'X123','name':'Unauthorized','password':'testStudent!23'},400)
call('state',expected=401)
book={'title':'Test Book','author':'Test Author','category':'Engineering','isbn':'TEST-1','total':7}
call('book',admin,book)
call('book',admin,{**book,'isbn':'OTHER'},400)
b=state(admin)['books'][0];bid=b['id']
def available():return state(admin)['books'][0]['available']
assert available()==7
call('issue',student,{'book':bid});lid=state(admin)['loans'][0]['id']
assert available()==7 and not state(other)['loans']
call('issue',student,{'book':bid},400)
call('decision',admin,{'loan':lid,'decision':'approve'})
assert available()==6
loan=state(student)['loans'][0]
assert (datetime.date.fromisoformat(loan['due'])-datetime.date.fromisoformat(loan['issued'])).days==15
assert not state(student)['reminders']
call('return',other,{'loan':lid},400)
call('return',student,{'loan':lid})
assert available()==6
call('decision',admin,{'loan':lid,'decision':'approve'})
assert available()==7 and state(student)['loans'][0]['status']=='RETURNED'
call('password',student,{'current':'testStudent!23','password':'changedPassword!'})
call('login',data={'id':'20270001','password':'testStudent!23','role':'student'},expected=401)
login('20270001','changedPassword!','student')
print('PASS: empty setup, no demo credentials, unique register numbers and books, role isolation, 15-day due date, 7→6→7, history and password changes.')
