import json,time,pathlib,os
from playwright.sync_api import sync_playwright
pagefile=pathlib.Path('assets/index.html').read_text()
with sync_playwright() as api:
 b=api.chromium.launch(executable_path=os.getenv('CHROME'),args=['--no-sandbox','--disable-dev-shm-usage'])
 p=b.new_page(viewport={'width':390,'height':844},is_mobile=True,has_touch=True,locale='zh-CN')
 errors=[]
 p.on('pageerror',lambda e: errors.append(str(e)))
 p.route("https://shiju.invalid/",lambda r:r.fulfill(content_type="text/html",body=pagefile))
 p.add_init_script("""window.requests=[];window.urls=[];window.profile={name:'',history:[]};window.Phone={publishing(){return JSON.stringify(profile)},publish(s){requests.push(JSON.parse(s))},lookup(t){window.checked=t},connectBuffer(){window.connect=true},links:'',cloud(){return !!Phone.links},bind(){receive('login','正在连接 Google Drive…')},update(){window.updated=true},linked(){return Phone.links},open(url){urls.push(url);window.lastURL=url;receive('opened',url)},sync(){receive('done','')},decide(s){window.sent=JSON.parse(s);receive('saved',s)}}""")
 p.goto('https://shiju.invalid/'); p.set_default_timeout(12000)
 def shot(name):
  p.screenshot(path='/tmp/'+name+'.png')
 def ev(s):return p.evaluate(s)
 def recv(op,data):p.evaluate('([o,s])=>receive(o,s)',[op,json.dumps(data,ensure_ascii=False)])
 def click(s):p.locator(s).first.click()
 now=int(time.time()*1000)
 rows=[[str(2133831834480136412+i),'sample_0'+str(i),body,t,alt,{'at':now-1000000*(i+1),'views':4210+i,'likes':58+i,'blue':i==0}] for i,(body,t,alt) in enumerate([
 ('用了一个月的 AI 编程，现在已经看不懂自己项目的代码了。','问题不大，反正下次改代码的也不是你','昨天写的代码，今天就能体验接手老项目的感觉了'),
 ('不许低头。你系鞋带的第一下，到底是哪根压哪根？','这事儿我得问问我的手','你这一问给我整不会了'),
 ('在地图上捏一朵云，让它在任意地方下雨。','想去老家试试','这得先给沙漠安排上')]*3)]
 shot('empty')
 assert p.locator('#fallback').count()==0
 assert p.locator('#list .empty button').all_text_contents()==['登录 Google']
 assert '选择 01' not in pagefile and '选择 02' not in pagefile
 click('#list .empty .primary')
 assert p.locator('#bind').is_disabled()
 ev("receive('login','未找到同步内容，请换账号');receive('resume','')")
 assert '请换账号' in p.locator('#driveHint').inner_text()
 click('#setup button');click('#settings')
 assert '请换账号' in p.locator('#driveHint').inner_text()
 assert p.locator('#bind').inner_text()=='登录 Google'
 click('#bind');assert p.locator('#bind').is_disabled()
 ev("receive('login','已取消授权');receive('resume','')")
 assert p.locator('#driveHint').inner_text()=='已取消授权'
 assert p.locator('#bind').is_enabled()
 click('#bind');ev("Phone.links='feed posts decision';receive('login','');receive('bound','3')")
 assert not p.locator('#setup').is_visible()
 click('#settings')
 assert p.locator('#setup button:visible').all_text_contents()==['关闭','立即刷新','检查更新']
 click('#more summary');assert p.locator('#reauth').is_visible()
 assert p.locator('#alerts').is_visible()
 click('#setup button');click('#settings')
 assert not p.locator('#reauth').is_visible()
 assert '已连接 Google Drive' in p.locator('#driveHint').inner_text()
 ev("Phone.links=''")
 assert p.locator('#upgrade').inner_text()=='检查更新'
 click('#upgrade');assert ev('window.updated')==True
 ev("receive('checking','1')")
 assert p.locator('#upgrade').is_disabled() and p.locator('#upgrade').inner_text()=='检查中…'
 ev("receive('checking','')")
 assert p.locator('#upgrade').is_enabled() and p.locator('#upgrade').inner_text()=='检查更新'
 click('#setup button');click('#settings')
 assert p.locator('#setup button:visible').all_text_contents()==['关闭','登录 Google','检查更新']
 click('#more summary');click('#more button:visible')
 raw='https://jade-replies-7w2k.oddparrot32.chatgpt.site/#q='+p.evaluate('a=>encodeURIComponent(JSON.stringify(a))',[rows[0][:4]])
 p.fill('#raw',raw);click('#import'); assert ev('state.feed.length')==1
 assert p.locator('#list [data-op=swap]').count()==0
 recv('paste',{'type':'feed','rows':[rows[0][:4]]});click('#import')
 assert ev('state.feed.length')==1 and not p.locator('#input').is_visible()
 ev('localStorage.clear()');p.reload();ev("Phone.links='feed posts decision'")
 recv('feed',{'rows':rows});ev('$("toast").hidden=true');shot('feed')
 assert ev("state.feed.length")==9
 click('#list [data-op=swap]');p.locator('#list article textarea').first.fill("中文 & 100% <🙂>")
 click('#list [data-op=swap]');click('#list [data-op=swap]');click('#list [data-op=reply]')
 assert ev('new URL(lastURL).searchParams.get("text")')=='中文 & 100% <🙂>'
 assert ev('new URL(lastURL).searchParams.get("in_reply_to")')==rows[0][0]
 assert ev('state.feed[0].status')=='已打开'
 click('#toast');click('#list [data-op=skip]');recv('feed',{'rows':rows});assert p.locator('#list article').count()==8
 click('#history');click('#list [data-op=restore]');click('#history')
 assert p.locator('#list article').count()==9
 ev('scrollTo(0,730)'); top=ev('anchor()[0]');recv('feed',{'rows':[['222223333333333333','test','<foo>','内容']]})
 assert abs(top[1]-ev('anchor()[0][1]'))<2
 click('#notice');assert ev('scrollY')==0
 r={'id':'test-01','until':now+300000,'state':'open','recommend':1,'auto':1,'items':['我怀疑我根本不会系鞋带，会的是我的手。','瑞士马车模拟器，工作内容如下。\n拉客，送信，查明我爸为什么迟到了 47 次。','整个下载窗口里，我只想留着那个进度条。']}
 recv('posts',{'rounds':[r]});click('#postTab');shot('posts')
 p.locator('#list article textarea').first.fill('改稿');click('[data-choice]');click('#yes')
 assert ev('sent.text')=='改稿' and ev('sent.index')==1
 r['id']='test-skip';recv('posts',{'rounds':[r]})
 click('[data-i="0"][data-choice]');click('#yes'); assert ev('sent.index')==0
 r['id']='test-expired';r['until']=now-1; recv('posts',{'rounds':[r]});assert p.locator('[data-choice]').first.is_disabled()
 assert ev('state.feed.length')==10
 # Direct publishing after a local connection. Never contact a live channel.
 ev("window.profile.name='TestAccount';receive('publishing','');window.sent=null")
 r['until']=now+300000;r['id']='direct-2'
 recv('posts',{'rounds':[r]});ev("$('toast').hidden=true")
 p.locator('#list article textarea').first.fill('编辑以后再发 & <🙂>');shot('connected')
 ev("document.querySelector('[data-choice]').click();document.querySelector('[data-choice]').click()")
 assert ev('requests.length')==1 and ev('requests[0].original')==r['items'][0]
 assert ev("requests[0].round=='direct-2' && requests[0].text=='编辑以后再发 & <🙂>' && sent===null")
 ev("profile.history.push({...requests[0],ticket:'a',id:'fake',status:'sending'});receive('publishing','')")
 assert p.locator('[data-choice]').count()==0
 click('[data-ticket]');assert ev("window.checked")=='a'
 ev("profile.history[0].status='sent';receive('publishing','')")
 assert '已发布到 X' in p.locator('#list').inner_text()
 click('[data-write]');p.fill('#mine','独立手写');click('#publish')
 assert ev("requests.length===2&&requests[1].round===''&&requests[1].text==='独立手写'")
 ev("profile.history.push({...requests[1],ticket:'b',status:'unknown'});receive('publishing','')")
 assert ev("state.mine==='独立手写'") and '待核实' in p.locator('#list').inner_text()
 click('#history');assert p.locator('section').count()==2;click('#history')
 # 100 consecutive replies; the next card keeps its DOM identity.
 ev("localStorage.clear()");p.reload();ev("Phone.links='feed posts decision'")
 batch=[[str(2133831834480136412+i),'sample','原帖'+str(i),'评论 '+str(i)] for i in range(100)]
 recv('feed',{'rows':batch})
 ev("window.urls=[];window.nextNode=list.querySelectorAll('article')[1]")
 ev("list.querySelector('[data-op=reply]').click()")
 assert ev("nextNode===list.querySelector('article')")
 ev("for(let i=1;i<100;i++)list.querySelector('[data-op=reply]').click()")
 assert ev('urls.map(s=>new URL(s).searchParams.get("in_reply_to"))')==[x[0] for x in batch]
 assert ev('urls.map(s=>new URL(s).searchParams.get("text"))')==[x[3] for x in batch]
 assert ev('state.feed.every(r=>r.status==="已打开")')

 # Mixed feeds: explicit lane, plain legacy text, local edits and history.
 ev('localStorage.clear()');p.reload();ev("Phone.links='feed posts decision'")
 friends=rows[0][:5]+[dict(rows[0][5],lane='friends')]
 creators=rows[1][:5]+[dict(rows[1][5],lane='creators')]
 legacy=rows[2][:4];legacy[2]='蓝V交友，聊聊看什么书'
 recv('feed',{'rows':[friends,creators,legacy]})
 assert ev("friendsN.textContent==='2' && creatorsN.textContent==='1'")
 assert p.locator('#list article').count()==2
 click('#list [data-op=swap]');p.locator('#list article textarea').first.fill('另一句 & 100% 好🙂')
 # Real touch input, including both directions and no skip on the last lane.
 touch=p.context.new_cdp_session(p)
 def swipe(selector,dx,dy=0):
  box=p.locator(selector).first.bounding_box()
  x=box['x']+box['width']*(.8 if dx<0 else .2)
  y=box['y']+box['height']/2
  for i in range(7):
   touch.send('Input.dispatchTouchEvent',{'type':'touchStart' if not i else 'touchMove',
    'touchPoints':[{'x':x+dx*i/6,'y':y+dy*i/6}]})
  touch.send('Input.dispatchTouchEvent',{'type':'touchEnd','touchPoints':[]})
  p.locator('#strip.moving').wait_for(state='detached')
 ev("document.activeElement.blur();$('toast').hidden=true")
 ev("window.syncCount=0;Phone.sync=()=>{syncCount++;receive('done','')};void 0")
 swipe("#list article .body",3,112)
 assert ev("syncCount===1 && lane==='friends'")
 swipe("#list article .body",-75,60)
 assert ev("syncCount===1 && lane==='friends'")
 click('#postTab')
 assert p.locator('[data-write]').inner_text().strip()=='手机直发'
 swipe('#list',-128)
 assert ev("tab==='posts' && lane==='friends'")
 click('#feedTab')
 swipe('#list article .body',-25)
 p.locator('#list article textarea').first.focus();swipe('#list article textarea',-120)
 assert ev("lane==='friends'")
 swipe('#list article .body',-120)
 assert ev("lane==='creators'")
 swipe('#list article .body',-130)
 assert ev("lane==='creators' && state.feed.every(x=>!x.status)")
 swipe('#list article .body',120)
 assert ev("lane==='friends'")
 assert p.locator('#list article textarea').first.input_value()=='另一句 & 100% 好🙂'
 # Dragging reveals real adjacent cards, and cancel must roll both layers back.
 def drag(x,y,dx,dy=0,steps=5):
  for i in range(steps+1):
   touch.send('Input.dispatchTouchEvent',{'type':'touchMove' if i else 'touchStart',
    'touchPoints':[{'x':x+dx*i/steps,'y':y+dy*i/steps}]})
 def lift(cancel=False):
  touch.send('Input.dispatchTouchEvent',{'type':'touchCancel' if cancel else 'touchEnd','touchPoints':[]})
 def settled():
  p.locator("#strip.moving").wait_for(state="detached")
  assert ev("!slide")
 ev("document.activeElement.blur()")
 drag(285,220,-150,14)
 # Wait for Chrome to deliver the last coalesced touch move.
 for _ in range(30):
  if ev("slide && slide.offset < -120"):break
  p.wait_for_timeout(35)
 assert ev("lane==='friends' && slide.offset<-120 && thumb.getBoundingClientRect().left>55")
 assert ev("document.querySelector('.neighbor .name').textContent.includes('sample_01')")
 lift(True);settled()
 assert ev("lane==='friends' && !strip.style.transform")
 # A short deliberate flick may end before the browser delivers a move.
 ev('''(()=>{
   const target=list.querySelector('.body')
   for(const [type,x] of [['touchstart',170],['touchend',138]]){
    const t=new Touch({identifier:22,target,clientX:x,clientY:210})
    target.dispatchEvent(new TouchEvent(type,{bubbles:true,cancelable:true,touches:type==='touchend'?[]:[t],changedTouches:[t]}))
   }
 })()''')
 settled()
 assert ev("lane==='creators'")
 swipe('#list article .body',100)
 swipe('#list article textarea',-67,25);settled()
 assert ev("lane==='creators'")
 swipe('#list [data-op=skip]',92);settled()
 assert ev("lane==='friends'")
 swipe('#list [data-op=reply]',-66);settled()
 assert ev("lane==='creators' && !urls.length && state.feed.every(x=>!x.status)")
 swipe('#list [data-op=swap]',110);settled()
 assert ev("lane==='friends' && state.feed[0].second")
 # The browser may fire the next gesture before the last animation concludes.
 drag(290,218,-170);lift()
 assert ev("lane==='creators'")
 drag(75,215,140);lift();settled()
 assert ev("lane==='friends'")
 p.emulate_media(reduced_motion='reduce')
 swipe('#friends',-80)
 assert ev("lane==='creators' && !slide")
 click('#friends')
 p.emulate_media(reduced_motion='no-preference')
 click('#creators');settled()
 assert p.locator('#list article').count()==1
 assert p.locator('#list article').first.get_attribute('id')=='r'+creators[0]
 click('#list [data-op=reply]')
 assert ev('new URL(lastURL).searchParams.get("in_reply_to")')==creators[0]
 assert ev('new URL(lastURL).searchParams.get("text")')==creators[3]
 assert ev("friendsN.textContent==='2' && creatorsN.textContent==='0'")
 click('#history');assert p.locator('#list article').count()==1
 swipe('#list article .body',120)
 assert ev("lane==='friends' && hist")
 swipe('#list .empty',-120)
 assert ev("lane==='creators' && hist")
 click('#list [data-op=restore]');click('#history');click('#friends')
 p.reload()
 assert p.locator('#list article textarea').first.input_value()=='另一句 & 100% 好🙂'
 recv('feed',{'rows':[friends,creators,legacy]})
 assert ev('state.feed.length===3')
 click('#list [data-op=reply]')
 assert ev('new URL(lastURL).searchParams.get("in_reply_to")')==friends[0]
 assert ev('new URL(lastURL).searchParams.get("text")')=='另一句 & 100% 好🙂'
 click('#postTab');assert not p.locator('#lanes').is_visible()
 click('#feedTab');assert ev("friendsN.textContent==='1'")
 recv('feed',{'rows':[legacy+['',{'lane':'creators'}]]})
 assert ev("friendsN.textContent==='0' && creatorsN.textContent==='2'")
 click('#creators');settled();assert p.locator('#list article').count()==2

 p.emulate_media(color_scheme='dark');p.set_viewport_size({'width':320,'height':690})
 assert ev('document.documentElement.scrollWidth')<=320
 shot('dark')
 assert ev("getComputedStyle(document.body).backgroundColor")=='rgb(11, 11, 12)'
 p.emulate_media(color_scheme='light')
 assert ev("getComputedStyle(document.body).backgroundColor")=='rgb(245, 247, 252)'

 # Upgrade without losing edits or progress, including a silent refresh with no new IDs.
 oldrow=[rows[0][0],'demo','你们去哪跨年','在家等电视倒计时','看看晚会',{'at':now,'lane':'friends'}]
 p.evaluate("""a=>{localStorage.shiju=JSON.stringify({lane:'friends',feed:[
 {id:a[0],u:a[1],b:a[2],t:a[3],alt:a[4],at:a[5].at,received:a[5].at,status:'',m:a[5]}],
 rounds:[],edits:{},answers:{}})}""",oldrow)
 p.reload()
 assert p.locator('#list article textarea').first.input_value()==oldrow[3]
 edit=oldrow[:3]+['在家躺着','没想好',dict(oldrow[5],previous=[oldrow[3]],previousAlt=[oldrow[4]])]
 recv('feed',{'rows':[edit]})
 assert p.locator('#list article textarea').first.input_value()=='在家躺着'
 assert ev("state.feed[0].alt==='没想好' && state.feed.length===1")
 click('#list [data-op=swap]')
 p.locator('#list article textarea').first.fill('手动改的')
 recv('feed',{'rows':[oldrow]})
 assert ev("state.feed[0].second && state.feed[0].alt==='手动改的'")
 assert ev("state.feed[0].t")==oldrow[3]
 click('#list [data-op=skip]')
 recv('feed',{'rows':[edit]})
 assert ev("state.feed[0].status==='已跳过' && state.feed[0].alt==='手动改的'")
 assert ev("state.feed[0].t")==oldrow[3]
 ev("let legacyDraft=state.feed[0];legacyDraft.status='';legacyDraft.t='旧版手改';delete legacyDraft.tSynced;save()")
 recv('feed',{'rows':[edit]})
 assert ev("state.feed[0].t==='旧版手改'")
 p.reload()
 assert p.locator('#list article textarea').first.input_value()=='手动改的'
 # Short comments should fit compactly without shrinking the text or actions.
 ev('localStorage.clear()');p.reload()
 sample=[[str(2000000000000000000+i),'demo_user','聊香港维港跨年','散场咋回去啊','怎么回去',{'at':now,'lane':'friends'}] for i in range(4)]
 sample[-1][3]='换行后也要看得清楚。'*10
 for width,theme in [(360,'dark'),(390,'light'),(320,'dark')]:
  p.set_viewport_size({'width':width,'height':748})
  p.emulate_media(color_scheme=theme)
  ev('localStorage.clear()');p.reload();ev("Phone.links='feed posts decision'")
  recv('feed',{'rows':sample});click('#friends')
  cards=p.locator('#list article.comment')
  assert cards.count()==4
  h=cards.first.bounding_box()['height']
  print('Card height',width,theme,h)
  assert h<=174
  assert cards.first.evaluate("""a=>[...a.querySelectorAll('button')].every(b=>b.offsetHeight>=40)
   && getComputedStyle(a.querySelector('.body')).fontSize==='16px'
   && getComputedStyle(a.querySelector('textarea')).fontSize==='15px'""")
  assert cards.last.locator('textarea').evaluate('t=>t.scrollHeight<=t.clientHeight && t.clientHeight>80')
  assert ev('document.documentElement.scrollWidth')<=width
  if width==360:shot('shiju-compact')
 # Deep reading positions are per lane. A tap still edits and a swipe never sends.
 ev('localStorage.clear()');p.reload();ev("Phone.links='feed posts decision'")
 longfeed=[[str(2020000000000000000+i),'person_'+str(i),'讨论'+str(i),'看看','',{'lane':'friends' if i%2 else 'creators','at':now}] for i in range(100)]
 recv('feed',{'rows':longfeed})
 ev("scrollTo(0,2400);$('toast').hidden=true")
 drag(250,310,-145);lift();settled()
 assert ev("lane==='creators' && scrollY===0")
 ev('scrollTo(0,1234)')
 drag(70,352,105);lift();settled()
 assert ev("lane==='friends' && scrollY===2400")
 # The inactive pane must be invalidated when only that lane receives a new item.
 recv('feed',{'rows':[['2123456789012345678','new_author','刚发的','新推荐','',{'lane':'creators','at':now}]]})
 click('#creators');settled()
 assert ev("lane==='creators' && scrollY===1234 && !urls.length")
 assert p.locator("#list .name").first.inner_text()=="@new_author"
 ev('scrollTo(0,0)')
 p.locator('#list article textarea').first.tap()
 assert ev("document.activeElement===list.querySelector('textarea')")
 # Local approval never opens a URL, including after a sync or a restart.
 ev('localStorage.clear()');p.reload();ev("Phone.links='feed posts decision'")
 batch=[[str(2010000000000000000+i),'sample'+str(i),'测试摘要','短评'+str(i),'备用',{'lane':'friends' if i<5 else 'creators','at':now}] for i in range(6)]
 recv('feed',{'rows':batch})
 assert ev('lane')=='friends'
 click('#list [data-op=skip]')
 p.locator('#list textarea').first.fill(' ')
 p.locator('#list textarea').nth(1).fill('我手改的')
 click('#approve')
 assert ev('!approvedOnly && !urls.length && !requests.length')
 assert p.locator('#list article').count()==4
 assert ev("state.feed.filter(r=>r.approved).every(r=>r.m.lane==='friends')")
 click('#toast')
 assert ev('!approvedOnly && !state.feed.some(r=>r.approved)')
 click('#approve')
 recv('feed',{'rows':[[*batch[3][:3],'新版','',batch[3][5]],['2100000000000000101','new_user','新的一条','新草稿','',batch[2][5]]]})
 assert p.locator('#list article').count()==5
 assert p.locator('#list .name').first.inner_text()=='@new_user'
 assert ev("state.feed.find(r=>r.u==='sample3').t")==batch[3][3]
 assert ev("!state.feed[0].approved && !urls.length && !requests.length")
 assert ev("document.documentElement.scrollWidth<=innerWidth")
 p.reload()
 assert ev("!approvedOnly && !urls.length && !requests.length")
 click('#count')
 assert p.locator('#list textarea').first.input_value()=='我手改的'
 click('#list [data-op=reply]')
 assert ev("urls.length===1 && new URL(urls[0]).searchParams.get('text')==='我手改的'")
 assert p.locator('#list article').count()==2
 click('#count')
 assert p.locator('#list article').count()==4
 click('#history')
 assert p.locator('#approve').is_hidden()
 assert ev('!requests.length && urls.length===1')
 print('PASS: per-lane review, blank/skip exclusions, undo, persistence, sync, edits and manual URL')
 assert not errors,errors
 print('PASS: drag, cancel, reverse, scroll restoration, compact comments, simplified settings, touch navigation, comment lanes, direct publishing, status and draft handling, 100 replies, Google login UI, update button, comment file, import, duplicate filtering, edit, swap, URL, undo, skip, restore, scroll, persistence, selection, cancel, cutoff, narrow screen')
 ev("localStorage.clear()");p.reload()
 ev("""Phone.links='feed posts decision';window.reviewDoc={source:'demo',type:'review',mode:'off',items:{}};
 Phone.review=s=>{
  let d=JSON.parse(s)
  if(d.mode){reviewDoc.policy='tap-v1';reviewDoc.mode=d.mode;reviewDoc.items={};reviewDoc.since=Date.now()}
  for(const item of Object.values(d.items))item.at=Date.now()
  Object.assign(reviewDoc.items,d.items)
  receive('reviewSaved',JSON.stringify(reviewDoc))
 };receive('review',JSON.stringify(reviewDoc))""")
 recv('feed',{'rows':batch})
 click('#settings')
 assert p.locator('[data-mode=auto]').count()==0
 recv('review',{'source':'demo','mode':'auto','items':{batch[0][0]:{'op':'approve'}}})
 assert ev("!remote() && !state.feed.some(r=>r.remoteApproved)")
 recv('review',{'source':'demo','mode':'approved','items':{}})
 assert ev("!remote()")
 click('#dispatchMode [data-mode=approved]')
 click('#yes')
 assert ev("remote() && state.replyMode==='approved'")
 click('#setup button')
 click('#list [data-op=skip]')
 assert ev('Object.values(reviewDoc.items)[0].op==="skip"')
 p.locator('#list textarea').first.fill('编辑后发送')
 assert ev("Object.values(reviewDoc.items).some(x=>x.op==='hold')")
 click('#list [data-op=agree]')
 assert ev("Object.values(reviewDoc.items).some(x=>x.text==='编辑后发送')")
 click('#approve')
 assert ev("Object.values(reviewDoc.items).filter(x=>x.op==='approve'&&x.tap).length===1")
 click('#confirm button')
 click('#approve');click('#yes')
 assert ev("Object.values(reviewDoc.items).filter(x=>x.op==='approve').length===4&&!urls.length")
 assert ev('!approvedOnly')
 click('#toast')
 assert ev("Object.values(reviewDoc.items).filter(x=>x.op==='approve').length===1")
 click('#list [data-op=reply]')
 assert ev("urls.length===1&&Object.values(reviewDoc.items).some(x=>x.op==='manual')")
 recv('receipts',{'type':'receipts','items':{batch[1][0]:{'state':'sent'},batch[3][0]:{'state':'uncertain'}}})
 click('#history')
 assert '已发送' in p.locator('#list').inner_text() and '待核实' in p.locator('#list').inner_text()
 assert not errors,errors
 print('PASS: opt in, hold, approve one/lane, cancel, skip, manual and receipt states')
 # A fresh install that cannot see 04/05 must still be able to opt in.
 ev("localStorage.clear()");p.reload()
 ev("""Phone.links='feed posts decision';Phone.reviewSource=()=> 'feedA';
 Phone.review=s=>window.change=JSON.parse(s);receive('reviewOffline','选择模式后连接')""")
 p.set_viewport_size({'width':350,'height':730})
 click('#settings')
 assert p.locator('#dispatchMode button:enabled').count()==2
 assert '选择模式后连接' in p.locator('#dispatchHint').inner_text()
 click('[data-mode=approved]');click('#confirm button')
 assert ev("!window.change&&!remote()")
 click('[data-mode=approved]');click('#yes')
 assert ev("change.source==='feedA'&&change.mode==='approved'&&!remote()")
 assert p.locator('#dispatchMode button:enabled').count()==0
 ev("receive('reviewError','未能连接');")
 assert '未能连接' in p.locator('#dispatchHint').inner_text()
 click('[data-mode=approved]');click('#yes')
 assert ev("change.mode==='approved'")
 recv('reviewSaved',{'source':'feedA','mode':'approved','policy':'tap-v1','items':{},'since':now})
 recv('receipts',{'items':{},'issue':True,'pausedAt':now})
 assert '旧版' in p.locator('#dispatchHint').inner_text() and not p.locator('#resumeQueue').is_visible()
 recv('receipts',{'items':{},'issue':True,'pausedAt':now,'reason':'draft','pauseId':'123-45'})
 assert '草稿' in p.locator('#dispatchHint').inner_text()
 click('#resumeQueue');click('#yes')
 assert ev("change.resumeId==='123-45'&&!change.mode&&!Object.keys(change.items).length")
 recv('reviewSaved',{'source':'feedA','mode':'approved','policy':'tap-v1','items':{},'since':now,'resumeId':'123-45'})
 assert p.locator('#resumeQueue').is_hidden()
 recv('receipts',{'items':{},'issue':False})
 assert p.locator('#pauseInfo').is_hidden()
 ev("receive('receiptError','请刷新')")
 assert ev("online&&remote()&&!saving")
 assert '回执暂不可用' in p.locator('#dispatchHint').inner_text()
 click('[data-mode=off]')
 assert ev("change.mode==='off'")
 recv('reviewSaved',{'source':'feedA','mode':'off','items':{},'since':now+1})
 assert ev("!remote()&&!saving")
 assert not errors,errors
 print('PASS: cold start, enabled controls, cancel, confirmed setup, retry, independent receipts and shutdown')
 # Slow Drive, 64 approvals. No optimistic authorization or double submission.
 ev("localStorage.clear()");p.reload()
 ev("""Phone.links='feed posts decision';window.calls=[];window.pulls=0;
 Phone.syncComments=()=>{pulls++};Phone.review=s=>calls.push(JSON.parse(s));void 0""")
 p.set_viewport_size({'width':360,'height':800})
 many=[[str(2110100000000000000+i),'u'+str(i),'测试摘要','草稿'+str(i),'',{'lane':'friends','at':now}] for i in range(64)]
 q={'source':'demo','type':'review','policy':'tap-v1','since':now-10000,'mode':'approved','items':{}}
 recv('feed',{'rows':many});recv('review',q)
 click('#approve');click('#yes')
 assert ev("calls.length===1 && Object.keys(calls[0].items).length===64 && !state.feed.some(r=>r.approved)")
 assert p.locator('#approve').is_disabled() and '同步中' in p.locator('#approve').inner_text()
 assert p.locator('#list article[aria-busy=true]').count()==64
 assert ev("document.documentElement.scrollWidth<=innerWidth")
 ev("$('approve').click(); sync(true);sync(true)")
 assert ev("calls.length===1 && pulls===1 && refreshing")
 recv('review',q);recv('receipts',{'items':{}});ev("receive('done','')")
 assert ev("!!saving && !refreshing && !state.feed.some(r=>r.approved)")
 q['items']=ev('calls[0].items')
 for a in q['items'].values():a['at']=now
 recv('reviewSaved',q)
 assert ev("!saving && !approvedOnly && state.feed.every(r=>r.approved) && !urls.length")
 assert p.locator('#list article[aria-busy=true]').count()==0
 ev("window.second=list.querySelectorAll('article')[1]")
 recv('receipts',{'items':{many[0][0]:{'state':'sent'}}})
 assert ev("second===list.querySelector('article') && list.querySelectorAll('article').length===63")
 click('#list [data-op=hold]')
 ev("receive('reviewError','模拟超时')")
 assert ev("!saving && !online && !list.querySelector('[aria-busy=true]') && calls.length===2")
 assert not errors,errors
 print('PASS: delayed 64-item approval, deduplicated refresh, receipt-only DOM removal, error cleanup')
 b.close()
