<template>
<div class="preview board" @click="menu=false" @keydown.esc="menu=false">
  <header>
    <div class="page mast">
      <button class="logo" aria-label="拾集首页" @click="home"><svg viewBox="0 0 40 40" aria-hidden="true"><path d="M6 12h28l3 24H3Z" fill="currentColor"/><path d="M12 14Q12-6 24 4Q28 7 28 14" stroke="currentColor" fill="none" stroke-width="3"/><path d="M12 21q8 14 16 0" fill="none" stroke="var(--paper)" stroke-width="3"/></svg>拾集</button>
      <span class="campus"><i class="el-icon-location-outline"></i> 三峡大学</span>
      <form class="search" role="search" @submit.prevent="search">
        <i class="el-icon-search"></i>
        <input aria-label="搜索商品" v-model="filters.keyword" placeholder="搜教材、耳机、自行车…" type="search" @search="!filters.keyword&&search()">
        <button class="primary">搜索</button>
      </form>
      <div class="right">
        <button v-if="me.role==='ADMIN'" @click="open('admin')" class="head-action workspace">管理工作台</button>
        <button v-if="me.loggedIn" class="head-action" @click="mailView=null;open('inbox')" aria-label="消息">
          <i class="el-icon-bell"></i><span>消息</span><b v-if="unread">{{unread>99?'99+':unread}}</b>
        </button>
        <button v-if="me.role==='ADMIN'" class="publish" @click="open('inspection')">商品巡查</button>
        <button v-else @click="publish" class="publish"><i class="el-icon-plus"></i> 发布闲置</button>
        <div class="account-menu" @keydown.esc.stop="menu=false;$refs.userButton.focus()" @click.stop @focusout="leaveMenu">
          <button ref="userButton" class="user" :aria-label="me.loggedIn?me.nickname+' 的个人中心':'登录 / 注册'" :aria-expanded="String(menu)" @click="me.role==='USER'?menu=!menu:open('account')">
            <img v-if="me.avatarUrl" :src="me.avatarUrl" alt=""><i v-else aria-hidden="true" class="el-icon-user"></i>
            <span>{{me.loggedIn?me.nickname:'登录 / 注册'}}</span>
            <i v-if="me.role==='USER'" class="el-icon-arrow-down"></i>
          </button>
          <nav class="popover" v-if="menu" @click="menu=false">
            <button @click="open('account')"><i class="el-icon-setting"></i>个人中心</button>
            <button @click="profile(me.id)"><i class="el-icon-user"></i>个人主页</button>
            <button @click="orderId=null;open('orders')"><i class="el-icon-tickets"></i>我的订单</button>
            <button v-for="(name,key) in pages" :key="key" @click="go(key)"><i :class="pageIcons[key]"></i>{{name}}</button>
            <button @click="target=null;open('cases')"><i class="el-icon-document-checked"></i>我的审核</button>
          </nav>
        </div>
      </div>
    </div>
  </header>
  <div class="page">
    <main>
      <section class="intro" v-if="scope==='market'&&channel">
        <div class="greeting">
          <div class="headline">
            <h1>同学，来逛摊！</h1>
            <svg class="smile" viewBox="0 0 110 95" aria-hidden="true">
              <g stroke="currentColor" stroke-width="3" stroke-linecap="round"><circle cx="51" cy="50" r="36" fill="#ffdb50"/><path d="M39 38v8m23-8v8M31 55q21 34 40 0M88 20l9-9M94 30l12-3M78 13l2-10" fill="none"/></g>
            </svg>
          </div>
          <p>校园二手布告栏 <span>·</span> 校内面交</p>
        </div>
        <img src="/campus.svg" alt="">
      </section>
      <section v-if="scope==='seller' && seller" class="storefront">
        <button class="link" @click="go('market')">‹ 返回集市</button>
        <div class="identity">
          <img v-if="seller.avatarUrl" class="face" :src="seller.avatarUrl" alt="">
          <span v-else class="face">{{seller.nickname.slice(0,1)}}</span>
          <h2>{{seller.nickname}}</h2><small>{{seller.verified?'校园已认证':'未认证'}}</small>
        </div>
        <p>{{seller.bio || '还没有填写个人简介'}}</p>
        <div class="scores"><span v-for="(name,key) in scores" :key="key">{{name}} · {{seller.credit[key].count?seller.credit[key].average+' 分（'+seller.credit[key].count+'）':'暂无评价'}}</span></div>
        <button class="link" @click="open('reviews')">查看历史评价</button>
      </section>

      <nav v-if="me.role==='USER'" class="shortcuts" aria-label="我的集市">
        <button v-for="(name,key) in pages" :key="key" :aria-pressed="scope===key" @click="go(key)"><i :class="pageIcons[key]"></i>{{name}}</button>
        <button @click="orderId=null;open('orders')"><i class="el-icon-tickets"></i>我的订单</button>
      </nav>
      <template v-if="scope==='market'">
        <div class="toolbar">
          <nav class="channels" aria-label="商品排序">
            <button v-for="(label,k) in channels" :key="k" :aria-pressed="channel===k" @click="switchChannel(k)">
              <i :class="channelIcons[k]"></i>{{label}}
            </button>
          </nav>
          <div class="filters" aria-label="按场景浏览">
            <button v-for="(label,i) in labels" :key="label" :aria-pressed="group===i" @click="group=i;search()">{{label}}</button>
          </div>
          <button class="filter-btn" @click="advanced=!advanced" :aria-expanded="String(advanced)">
            <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M3 7h6m5 0h7M3 17h11m5 0h2"/><circle cx="11" cy="7" r="2.5"/><circle cx="16" cy="17" r="2.5"/></svg>筛选
          </button>
        </div>
        <form v-if="advanced" class="criteria" @submit.prevent="search" @keydown.esc="advanced=false">
          <label>商品分类<select v-model="filters.categoryId"><option value="">全部分类</option><option v-for="c in categories" :key="c.id" :value="c.id">{{c.name}}</option></select></label>
          <label>成色<select v-model="filters.conditionCode"><option value="">全部成色</option><option v-for="c in conditions" :key="c">{{c}}</option></select></label>
          <label>最低价（元）<input type="number" min="0" step=".01" v-model="filters.minPrice" placeholder="不限"></label>
          <label>最高价（元）<input type="number" min="0" step=".01" v-model="filters.maxPrice" placeholder="不限"></label>
          <button class="link" type="button" @click="reset">清空筛选</button>
          <button class="primary">应用筛选</button>
          <p role="alert" v-if="filterError">{{filterError}}</p>
        </form>
        <div class="results" v-if="!channel">
          <button class="link" @click="reset">‹ 返回集市</button>
          <b>{{summary}}</b><span v-if="!loading&&!error">{{total}} 件商品</span>
        </div>
      </template>
      <div class="empty" v-if="error" role="alert">{{error}} <button class="link" @click="init">重新加载</button></div>
      <div v-else-if="loading&&!items.length" class="goods" role="status" aria-label="加载商品中">
        <div class="placeholder" v-for="n in 8" :key="n"></div>
      </div>
      <div class="empty" v-else-if="!items.length"><i class="el-icon-box"></i>
        {{emptyText}}<button class="link" @click="reset">回到全部摊位</button>
      </div>
      <div v-else class="goods" :class="{pending:loading}" :aria-busy="String(loading)" :key="renderKey">
        <article class="listing" ref="cards" v-for="(item,index) in items" :data-position="index+1" :key="item.id" :style="{'--i':Math.min(index,7)}">
          <button class="item-link" @click="show(item)" :disabled="loading">
            <photo :item="item"/>
            <div class="caption">
              <h3 :title="item.title">{{item.title||'商品暂不可用'}}</h3>
              <div class="price-row">
                <strong v-if="item.price"><span>¥</span>{{money(item.price)}}</strong>
                <span class="location"><i class="el-icon-location-outline"></i>{{item.area||'已隐藏'}}</span>
              </div>
              <small v-if="item.heat!=null">近 7 天热度 · {{item.heat}}</small>
              <small v-if="item.viewedAt">浏览于 {{time(item.viewedAt)}}</small>
            </div>
            <span class="sticker" v-if="item.availability!=='AVAILABLE'">{{status(item)}}</span>
            <span class="condition" v-else-if="item.conditionCode">{{item.conditionCode}}</span>
          </button>
          <button class="heart" v-if="scope!=='products'&&me.role!=='ADMIN'&&(item.title||item.favorited)"
            :aria-pressed="String(!!item.favorited)" :aria-label="(item.favorited?'取消收藏':'收藏')+(item.title||'此商品')"
            :disabled="busy||loading" @click="favorite(item)">
            <svg viewBox="0 0 24 24" width="20" height="20" stroke="currentColor" stroke-width="1.9" stroke-linejoin="round">
              <path d="M12 21C10 19 2 14 2 8.5A5.5 5.5 0 0 1 12 5.2 5.5 5.5 0 0 1 22 8.5C22 14 14 19 12 21Z"/>
            </svg>
          </button>
        </article>
      </div>
      <nav v-if="total>12" class="tabs pager">
        <button :disabled="page===1||loading" @click="turn(page-1)">上一页</button>{{page}} / {{Math.ceil(total/12)}}
        <button :disabled="page*12>=total||loading" @click="turn(page+1)">下一页</button>
      </nav>
    </main>
  </div>
  <dialog ref="panel" :class="{productDetail:panel==='detail',editor:panel==='edit'}" aria-label="拾集" @click.self="dismiss" @cancel.prevent="dismiss" @close="onClose">
    <admin-panel ref="admin" v-if="panel==='admin'" :me="me" @updated="load()"/>
    <button v-if="mailView && ['orders','cases','account','detail'].includes(panel)" class="link back-mail" @click="canLeave()&&open('inbox')"><i class="el-icon-arrow-left"></i> 返回消息中心</button>
    <inbox v-if="panel==='inbox'" :initial="mailView" @count="unread=$event" @jump="jump"/>
    <my-cases ref="cases" v-if="panel==='cases'" :target="target" @sync="poll"/>
    <reviews v-if="panel==='reviews'" :profile="seller" @credit="seller.credit=$event"/>
    <inspection v-if="panel==='inspection'" @updated="load()"/>
    <section v-if="panel==='hidden'">
      <h2>商品暂不可用</h2><p>重新上架后可在收藏中查看。</p>
      <button class="link" :disabled="busy" @click="favorite(selected)">取消收藏</button>
      <p role="alert" v-if="actionError">{{actionError}}</p>
    </section>
    <orders ref="orders" @profile="profile" @revisit="revisit" v-if="panel==='orders'" :initial-id="orderId" :from-mail="!!mailView" @updated="load()"/>
    <account-panel ref="account" v-if="panel==='account'" :key="me.id||'guest'" :me="me" :intent="intent" @changed="changed"/>
    <product-form ref="editor" v-if="panel==='edit'" :product="selected" :categories="categories" :conditions="conditions" @saved="saved"/>
    <div class="detail-layout" v-if="panel==='detail' && selected">
      <div class="gallery" @keydown.left.prevent="stepImage(-1)" @keydown.right.prevent="stepImage(1)" @touchstart.passive="touchX=$event.touches[0].clientX" @touchend.passive="swipe($event)">
        <photo :key="image" :item="{coverKey:selected.imageKeys[image]}"/>
        <div v-if="selected.imageKeys.length>1" class="thumbs">
          <button class="arrow" aria-label="上一张图片" @click="stepImage(-1)"><i class="el-icon-arrow-left"></i></button>
          <button v-for="(key,i) in selected.imageKeys" :key="i" ref="thumbnails" :aria-pressed="String(image===i)" :aria-label="'查看图片 '+(i+1)" @click="image=i"><photo :item="{coverKey:key}"/></button>
          <button class="arrow" aria-label="下一张图片" @click="stepImage(1)"><i class="el-icon-arrow-right"></i></button>
        </div>
      </div>
      <section>
        <h2>{{selected.title}}</h2>
        <div class="detail-price"><strong>¥{{money(selected.price)}}</strong><span>{{selected.conditionCode}}</span><small>{{selected.viewCount}} 次浏览</small></div>
        <button class="share" v-if="scope!=='products'" @click="share">复制商品链接</button>
        <small v-if="shared" role="status">{{shared}}</small>
        <button class="identity seller-link" @click="canLeave()&&storefront(selected.seller)">
          <img v-if="selected.seller.avatarUrl" :src="selected.seller.avatarUrl" alt="" class="face">
          <span v-else class="face">{{selected.sellerName.slice(0,1)}}</span>
          <b>{{selected.sellerName}}</b><small v-if="selected.seller.verified">校园已认证</small><span>›</span>
        </button>
        <p class="meta"><i class="el-icon-location-outline"></i> {{selected.area}}</p>
        <p class="desc">{{selected.description}}</p>
        <p v-if="selected.edition">版次 · {{selected.edition}}</p>
        <p v-if="selected.model">型号 · {{selected.model}}</p>
        <p v-if="selected.faultText">故障说明 · {{selected.faultText}}</p>
        <div v-if="scope==='products'&&selected.auditStatus!=='NORMAL'" class="review-note">
          <b>{{selected.auditStatus==='PENDING'?'已提交复核，等待管理员处理':canResubmit?'修改已保存，可提交复核':'商品已下架'}}</b>
          <p v-if="selected.auditReason" class="desc">审核意见 · {{selected.auditReason}}</p>
          <span v-if="selected.tradeStatus!=='FREE'">当前交易状态下无法修改或送审。</span>
          <span v-else-if="selected.auditStatus==='BLOCKED'&&!canResubmit">请按审核意见修改商品并保存，再提交复核。</span>
        </div>
        <button class="link" v-if="me.tradeRestricted" @click="viewPenalties">交易受限，查看处罚与申诉</button>
        <h3>面交安排</h3>
        <p v-if="selected.availability!=='AVAILABLE'&&selected.auditStatus==='NORMAL'">{{status(selected)}}</p>
        <p v-else-if="!selected.slots.length">暂无可约时间</p>
        <label class="slot" v-for="s in selected.slots" :key="s.id">
          <input v-if="canBook" type="radio" name="slot" v-model="slot" :value="s.id" @change="requestNo='';actionError=''">
          <span>{{s.place}}<br>{{time(s.startAt)}} 至 {{s.startAt.slice(0,10)===s.endAt.slice(0,10)?s.endAt.slice(11,16):time(s.endAt)}}</span>
        </label>
        <div class="panel-actions" v-if="scope==='products' && selected.tradeStatus==='FREE' && selected.auditStatus==='BLOCKED'">
          <button v-if="canResubmit" class="primary" @click="resubmit" :disabled="busy">提交复核</button>
          <button :class="canResubmit?'link':'primary'" :disabled="busy" @click="open('edit')">修改商品</button>
        </div>
        <div v-else-if="scope==='products' && selected.tradeStatus==='FREE' && selected.auditStatus==='NORMAL'">
          <button class="primary" @click="open('edit')">编辑商品</button>
          <button v-if="selected.allowedActions.includes('PAUSE')||selected.allowedActions.includes('RELIST')" class="link" @click="pause" :disabled="busy">{{selected.pauseReason==='NONE'?'暂停预约':'重新上架'}}</button>
        </div>
        <div class="detail-actions" v-else-if="scope!=='products' && me.role!=='ADMIN'">
          <button v-if="canBook" class="primary" :disabled="busy" @click="book">{{!me.loggedIn?'登录后预约':!me.verified?'认证后预约':'立即预约'}}</button>
          <button class="link" :disabled="busy" @click="favorite(selected)">{{selected.favorited?'取消收藏':'收藏商品'}}</button>
        </div>
        <report-form ref="detail" v-if="me.role==='USER'&&selected.sellerId!==me.id" :product-id="selected.id" @open="target={targetType:'REPORT',targetId:$event};open('cases')"/>
        <p v-if="actionError" role="alert">{{actionError}}</p>
      </section>
    </div>
    <button class="close" aria-label="关闭" @click="dismiss">×</button>
  </dialog>
  <transition name="toast"><div class="notice" v-if="notice" role="status">{{notice}}</div></transition>
</div>
</template>

<script>
import AdminPanel from './components/AdminPanel.vue'
import Inbox from './components/Inbox.vue'
import MyCases from './components/MyCases.vue'
import Reviews from './components/Reviews.vue'
import ReportForm from './components/ReportForm.vue'
import Photo from './components/Photo.vue'
import Inspection from './components/Inspection.vue'
import Orders from './components/Orders.vue'
import AccountPanel from './components/AccountPanel.vue'
import ProductForm from './components/ProductForm.vue'
import {api} from './api/client'
import 'element-ui/lib/theme-chalk/icon.css'
import './style.css'
import './market.css'
import './panels.css'

const defaults=()=>({keyword:'',categoryId:'',conditionCode:'',minPrice:'',maxPrice:''})
const uniqueId=()=>Array.from(crypto.getRandomValues(new Uint8Array(16)),n=>n.toString(16).padStart(2,'0')).join('')
export default {
  components:{AdminPanel,Inbox,MyCases,Reviews,ReportForm,Photo,AccountPanel,ProductForm,Orders,Inspection},
  computed:{
    canResubmit(){return this.selected?.allowedActions?.includes('RESUBMIT')},
    summary(){
      const q=this.query
      return [q.keyword&&'“'+q.keyword+'”',this.categories.find(c=>c.id===q.categoryId)?.name,q.conditionCode,
        q.minPrice&&'¥'+q.minPrice+' 起',q.maxPrice&&'最高 ¥'+q.maxPrice].filter(Boolean).join(' · ')
    },
    emptyText(){
      if(this.scope==='market'&&!this.channel)return '没有找到符合条件的商品，试试减少筛选条件。'
      if(this.scope==='market'&&this.channel==='PERSONAL')return '暂无可推荐商品。'
      return ({history:'还没有浏览记录。',favorites:'还没有收藏，点击商品上的爱心即可收藏。',products:'还没有发布闲置。'})[this.scope]||'这里还没有商品。'
    },
    canBook(){return this.selected && this.selected.sellerId!==this.me.id && this.selected.availability==='AVAILABLE' && this.me.role!=='ADMIN' && !this.me.tradeRestricted && (!this.me.verified || this.selected.allowedActions.includes('BOOK'))}
  },
  data:()=>({
    menu:false,filterError:'',renderKey:0,touchX:0,
    pageIcons:{market:'el-icon-shop',favorites:'el-icon-star-off',history:'el-icon-time',products:'el-icon-s-goods'},
    channelIcons:{PERSONAL:'el-icon-magic-stick',LATEST:'el-icon-time',HOT:'el-icon-sunny'},
    unread:0,mailView:null,intent:'',target:null,channel:'PERSONAL',channels:{PERSONAL:'为你推荐',LATEST:'最新发布',HOT:'热门好物'},
    shared:'',seller:null,scores:{overall:'综合信用',buyer:'买家信用',seller:'卖家信用'},
    labels:['全部摊位','自习室','宿舍里','去户外','兴趣角'],
    pages:{market:'逛集市',favorites:'我的收藏',history:'浏览历史',products:'我的发布'},
    conditions:['全新','99新','95新','9成新','8成新','7成新','其他'],
    me:{},categories:[],scope:'market',group:0,advanced:false,filters:defaults(),query:{},
    page:1,total:0,items:[],loading:true,busy:false,error:'',actionError:'',notice:'',
    panel:'',selected:null,image:0,sequence:0,slot:null,requestNo:'',orderId:null
  }),
  watch:{'me.id'(){this.unread=0;this.poll()}},
  created(){
    this.pollTimer=setInterval(this.poll,30000)
    document.addEventListener('visibilitychange',this.poll)
    this.init();window.addEventListener('session-lost',this.sessionLost)},
  beforeDestroy(){clearInterval(this.pollTimer);document.removeEventListener('visibilitychange',this.poll);window.removeEventListener('session-lost',this.sessionLost);this.observer?.disconnect();clearTimeout(this.timer)},
  methods:{
    leaveMenu(e){
      if(e.relatedTarget&&!e.currentTarget.contains(e.relatedTarget))this.menu=false
    },
    stepImage(delta){
      const count=this.selected.imageKeys.length
      this.image=(this.image+delta+count)%count
      this.$refs.thumbnails?.[this.image]?.scrollIntoView({block:'nearest',inline:'nearest'})
    },
    swipe(e){
      const dx=e.changedTouches[0].clientX-this.touchX
      if(Math.abs(dx)>50)this.stepImage(-Math.sign(dx))
    },
    home(){this.group=0;this.switchChannel('PERSONAL');window.scrollTo(0,0)},
    async turn(n){await this.load(n);document.querySelector('main').scrollIntoView({block:'start'})},
    async poll(){
      const id=this.me.id
      if(!id||document.hidden)return
      try{
        const data=this.panel==='inbox'?null:await api('/notifications/unread-count')
        if(this.me.id===id){
          const profile=await api('/me')
          if(this.me.id!==id)return
          if(profile.id!==id){this.sessionLost();return}
          if(this.me.id===id)this.me.tradeRestricted=profile.tradeRestricted
        }
        if(data&&id===this.me.id&&this.panel!=='inbox')this.unread=data.total
      }catch(e){if(this.panel==='inbox')this.tell(e.message)}
    },
    async profile(id){
      try{this.storefront(await api('/users/'+id))}catch(e){this.close();this.tell(e.message)}
    },
    jump(n,view){
      this.mailView=view
      if(n.targetType==='ORDER'){this.orderId=String(n.targetId);this.open('orders')}
      else if(n.targetType==='PRODUCT'){this.scope='products';this.load(1);this.show({id:n.targetId,title:'我的商品'})}
      else if(['REPORT','PENALTY'].includes(n.targetType)){this.target=n;this.open('cases')}
      else this.open('account')
    },
    async resubmit(){
      this.busy=true
      try{
        await api('/products/'+this.selected.id+'/resubmit','POST',{version:this.selected.version})
        this.close();this.load();this.tell('已提交复核')
      }catch(e){this.actionError=e.message}finally{this.busy=false}
    },
    money(value){return String(value).replace(/\.00$/,'')},
    time(value){return value.slice(0,16).replace('T',' ')},
    status(item){
      if(!item.title)return '暂不可用'
      if(item.availability==='UNAVAILABLE')return '暂不可预约'
      if(item.auditStatus==='PENDING')return '等待复核'
      if(item.auditStatus==='BLOCKED')return '违规下架'
      if(item.tradeStatus==='SOLD')return '已售'
      if(item.tradeStatus==='RESERVED')return '已预约'
      return item.availability==='NO_SLOTS'?'暂无可约时间':'暂停预约'
    },
    tell(msg){this.notice=msg;clearTimeout(this.timer);this.timer=setTimeout(()=>this.notice='',3000)},
    open(panel){
      this.menu=false;this.panel=panel;this.actionError=''
      const dialog=this.$refs.panel
      if(!dialog.open)dialog.showModal()
      this.$nextTick(()=>{
        dialog.scrollTop=0
        dialog.querySelector('section')?.scrollTo(0,0)
        const preferred=panel==='inbox'?'.mail-tabs [aria-pressed=true]':
          panel==='account'&&this.intent&&this.me.loggedIn&&!this.me.verified?'.verification input':
          panel==='account'||panel==='edit'?'input:not([type=file])':'.close'
        dialog.querySelector(preferred)?.focus({preventScroll:true})
      })
    },
    canLeave(){
      const panel=this.$refs[this.panel==='edit'?'editor':this.panel]
      return !panel?.canLeave||panel.canLeave()
    },
    dismiss(){if(this.canLeave())this.close()},
    close(){this.$refs.panel.close()},
    onClose(){if(!this.$refs.panel.open){this.panel='';this.selected=null;this.mailView=null;this.intent=''}},
    async share(){
      const url=new URL('/',location.origin)
      url.searchParams.set('product',this.selected.id)
      try{await navigator.clipboard.writeText(url.href);this.shared='链接已复制'}
      catch{this.shared=url.href}
    },
    async sessionLost(){
      if(this.recovering)return
      this.recovering=true
      this.close()
      this.me={};this.items=[];this.seller=null;this.scope='market';this.mailView=null;this.intent=''
      this.panel='';this.selected=null;this.target=null;this.orderId=null;this.slot=null;this.requestNo='';this.sequence++
      this.tell('会话已变化，请重新确认登录状态')
      try{await this.init()}finally{this.recovering=false}
    },
    async init(){
      try{
        this.me=await api('/me')
        this.categories=(await api('/categories')).categories
        if(!this.me.loggedIn)this.scope='market'
        await this.load()
        const url=new URL(location.href)
        const id=url.searchParams.get('product')
        if(id && /^\d+$/.test(id)){
          url.searchParams.delete('product')
          history.replaceState(null,'',url)
          await this.show({id,title:'商品详情'})
        }
      }catch(e){this.error=e.message}
    },
    changed(me,msg){
      if(this.me.id!==me.id){
        this.items=[];this.orderId=null;this.target=null;this.mailView=null
        if(this.scope!=='seller'||!me.loggedIn)this.seller=null
      }
      this.me=me
      const intent=this.intent
      if(me.loggedIn && intent && me.role==='USER' && !me.verified){
        this.load(1);this.$nextTick(()=>this.open('account'));return
      }
      this.intent=''
      if(me.loggedIn && intent==='publish' && me.role==='USER'){
        this.load(1);this.publish()
      }else if(me.loggedIn && this.selected){
        this.load(1);this.show(this.selected)
      }else{this.close();this.go('market')}
      this.tell(msg)
    },
    go(scope){if(scope!==this.scope)this.items=[];this.scope=scope;this.advanced=false;this.load(1);window.scrollTo(0,0)},
    switchChannel(k){this.channel=k;this.filters=defaults();this.search()},
    reset(){this.channel='LATEST';this.filters=defaults();this.group=0;this.scope='market';this.search()},
    search(){
      const {minPrice,maxPrice}=this.filters
      if(minPrice!==''&&maxPrice!==''&&Number(minPrice)>Number(maxPrice)){
        this.filterError='最高价不能低于最低价';this.advanced=true;this.scope='market';return
      }
      if(this.scope!=='market')this.items=[]
      this.filterError='';this.advanced=false;this.scope='market'
      this.filters.keyword=this.filters.keyword.trim()
      if(Object.values(this.filters).some(v=>v!==''))this.channel=''
      else if(!this.channel)this.channel='LATEST'
      this.query={...this.filters,scene:this.group}
      this.load(1)
      window.scrollTo(0,0)
    },
    trackVisible(seq){
      if(seq!==this.sequence || !window.IntersectionObserver)return
      const batchNo=uniqueId()
      const cards=this.$refs.cards||[]
      this.observer=new IntersectionObserver(entries=>{
        if(seq!==this.sequence)return
        const items=[]
        for(const entry of entries){
          if(!entry.isIntersecting || entry.intersectionRatio<0.5)continue
          const i=Number(entry.target.dataset.position)-1
          if(i<0||!this.items[i])continue
          items.push({productId:this.items[i].id,position:i+1})
          this.observer.unobserve(entry.target)
        }
        if(items.length)api('/exposures','POST',{batchNo,items,channel:this.scope==='market'&&this.channel||'MARKET'}).catch(()=>{})
      },{threshold:0.5})
      cards.forEach(card=>this.observer.observe(card))
    },
    async load(page=this.page){
      this.observer?.disconnect()
      const seq=++this.sequence
      this.error=''
      this.loading=true
      const market=this.scope==='market' || this.scope==='seller'
      const params=new URLSearchParams({page,size:12})
      if(this.scope==='seller')params.set('sellerId',this.seller.id)
      else if(market)for(const [key,val] of Object.entries(this.query))if(val!=='')params.set(key,val)
      try{
        const feed=this.scope==='market'&&this.channel
        if(feed)params.set('channel',this.channel)
        const result=await api((feed?'/feed':market?'/products':'/me/'+this.scope)+'?'+params)
        if(seq!==this.sequence)return
        if(page>1&&!result.items.length)return this.load(page-1)
        this.items=result.items.map(item=>({...item,favorited:!!Number(item.favorited)}))
        this.renderKey++
        this.total=result.total
        this.page=page
        if(market)this.$nextTick(()=>this.trackVisible(seq))
      }catch(e){if(seq===this.sequence)this.error=e.message}
      finally{if(seq===this.sequence)this.loading=false}
    },
    storefront(profile){
      this.seller=profile
      this.close()
      this.go('seller')
    },
    async revisit(id){
      try{
        const p=await api('/products/'+id)
        this.scope='market'
        this.load(1)
        await this.show(p)
      }catch(e){this.close();this.tell(e.message)}
    },
    async show(item){
      if(this.busy)return
      if(!item.title){
        if(this.scope==='favorites'){this.selected=item;this.open('hidden')}
        else this.tell('商品暂不可用')
        return
      }
      this.busy=true
      const mine=this.scope==='products'
      const seq=this.sequence
      try{
        const p=await api((mine?'/me':'')+'/products/'+item.id)
        if(seq!==this.sequence)return
        this.shared=''
        this.selected=p
        this.slot=null
        this.requestNo=''
        this.image=0
        this.open('detail')
        if(!mine)p.viewCount=(await api('/products/'+item.id+'/views','POST')).viewCount
      }catch(e){
        if(e.code==='UNAVAILABLE'){this.close();this.load()}
        this.tell(e.message)
      }
      finally{this.busy=false}
    },
    async book(){
      if(!this.me.verified){this.intent='book';this.open('account');return}
      if(this.me.tradeRestricted){this.actionError='当前账号限制交易';return}
      if(!this.slot){
        this.actionError='请先选择面交时段'
        this.$refs.panel.querySelector('.slot input')?.focus()
        return
      }
      if(!this.requestNo)this.requestNo=uniqueId()
      this.busy=true
      try{
        const result=await api('/orders','POST',{productId:this.selected.id,slotId:this.slot,version:this.selected.version,requestNo:this.requestNo})
        this.orderId=result.orderId
        this.selected=null
        this.open('orders')
        this.load()
      }catch(e){
        if(['PRODUCT_CHANGED','SLOT_CLOSED'].includes(e.code)){
          this.slot=null;this.requestNo='';this.close();this.tell(e.message);this.load()
        }else this.actionError=e.message
      }finally{this.busy=false}
    },
    async favorite(p){
      if(this.busy)return
      if(!this.me.loggedIn){this.open('account');return}
      this.busy=true
      const id=this.me.id
      try{
        const {favorited}=await api('/me/favorites/'+p.id,p.favorited?'DELETE':'PUT')
        if(id!==this.me.id)return
        p.favorited=favorited
        const card=this.items.find(i=>i.id===p.id)
        if(card)card.favorited=favorited
        if(this.panel==='hidden')this.close()
        if(!this.$refs.panel.open)this.tell(favorited?'已加入我的收藏':'已取消收藏')
        if(this.scope==='favorites')this.load()
      }catch(e){if(this.panel)this.actionError=e.message;else this.tell(e.message)}
      finally{this.busy=false}
    },
    viewPenalties(){
      if(!this.canLeave())return
      this.target={targetType:'PENALTY'}
      this.open('cases')
    },
    publish(){
      if(!this.me.loggedIn||!this.me.verified){this.intent='publish';this.open('account');return}
      if(this.me.tradeRestricted)return this.viewPenalties()
      this.selected=null
      this.open('edit')
    },
    async saved(){
      if(this.panel==='edit'&&this.selected?.auditStatus==='BLOCKED'){
        const item=this.selected
        this.load(1)
        await this.show(item)
        if(this.panel==='edit'){
          this.close()
          this.tell('修改已保存，请从我的发布重新打开商品并提交复核')
        }
        return
      }
      this.close();this.go('products');this.tell('商品已保存')
    },
    async pause(){
      this.busy=true
      const p=this.selected
      try{
        await api('/products/'+p.id+(p.pauseReason==='NONE'?'/pause':'/relist'),'POST',{version:p.version})
        this.saved()
      }catch(e){this.actionError=e.message}finally{this.busy=false}
    }
  }
}
</script>
