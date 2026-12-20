<template>
<div class="preview board">
  <div class="page">
    <header>
      <div class="logo"><svg viewBox="0 0 40 40" aria-hidden="true"><path d="M6 12h28l3 24H3Z" fill="currentColor"/><path d="M12 14Q12-6 24 4Q28 7 28 14" stroke="currentColor" fill="none" stroke-width="3"/><path d="M12 21q8 14 16 0" fill="none" stroke="var(--paper)" stroke-width="3"/></svg>拾集</div>
      <span>校园二手布告栏</span>
      <div class="right">
        <button v-if="me.role==='ADMIN'" class="publish" @click="open('inspection')">商品巡查</button>
        <button v-else @click="publish" class="publish">＋ 发布闲置</button>
        <button class="user" @click="open('account')">
          <img v-if="me.avatarUrl" :src="me.avatarUrl" alt=""><i v-else aria-hidden="true" class="el-icon-user"></i>
          <span>{{me.loggedIn?me.nickname:'登录 / 注册'}}</span>
        </button>
      </div>
    </header>
    <section class="intro">
      <svg class="plane" viewBox="0 0 170 85" fill="none" stroke="currentColor" stroke-width="2.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
        <path d="M4 75Q62 79 61 49Q58 32 43 48Q32 72 96 48" stroke-dasharray="6 7"/>
        <path d="M80 26L160 6L125 65L112 40L100 54L101 36Z" fill="#fffdf6"/><path d="M101 36L160 6L112 40L100 54Z" fill="#9fc4ff"/>
      </svg>
      <h1>同学，来逛摊！</h1>
      <svg class="smile" viewBox="0 0 110 95" aria-hidden="true">
        <g stroke="currentColor" stroke-width="3" stroke-linecap="round"><circle cx="51" cy="50" r="36" fill="#ffdb50"/><path d="M39 38v8m23-8v8M31 55q21 34 40 0M88 20l9-9M94 30l12-3M78 13l2-10" fill="none"/></g>
      </svg>
    </section>
    <main>
      <nav v-if="me.loggedIn" class="tabs">
        <button v-if="me.role==='ADMIN'" @click="open('admin')">管理工作台</button>
        <template v-else>
        <button v-for="(name,key) in pages" :key="key" :aria-pressed="scope===key" @click="go(key)">{{name}}</button>
        <button @click="orderId=null;open('orders')">我的订单</button>
        <button @click="target=null;open('cases')">我的审核</button>
        <button @click="profile(me.id)">个人主页</button>
        </template>
        <button @click="open('inbox')"><i class="el-icon-bell"></i> 消息 <b class="dot" v-if="unread">{{unread}}</b></button>
      </nav>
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
      <template v-if="scope==='market'">
        <form class="search" @submit.prevent="search">
          <i class="el-icon-search"></i>
          <input aria-label="搜索商品" v-model.trim="filters.keyword" placeholder="搜教材、耳机、自行车…" type="search">
          <button type="button" @click="advanced=!advanced" :aria-expanded="String(advanced)">筛选 <i class="el-icon-arrow-down"></i></button>
          <button class="primary">搜索</button>
        </form>
        <form v-if="advanced" class="criteria" @submit.prevent="search">
          <select v-model="filters.categoryId" aria-label="分类"><option value="">全部分类</option><option v-for="c in categories" :key="c.id" :value="c.id">{{c.name}}</option></select>
          <select v-model="filters.conditionCode" aria-label="成色"><option value="">全部成色</option><option v-for="c in conditions" :key="c">{{c}}</option></select>
          <input type="number" min="0" step=".01" v-model="filters.minPrice" placeholder="最低价" aria-label="最低价">
          <input type="number" min="0" step=".01" v-model="filters.maxPrice" placeholder="最高价" aria-label="最高价">
          <button class="link" type="button" @click="reset">清空筛选</button>
          <button class="primary">应用</button>
        </form>
        <nav class="tabs" aria-label="商品排序">
          <button v-for="(label,k) in channels" :key="k" :aria-pressed="channel===k" @click="switchChannel(k)">{{label}}</button>
        </nav>
        <div class="filters" aria-label="按场景浏览">
          <button v-for="(label,i) in labels" :key="label" :aria-pressed="group===i" @click="group=i;search()">{{label}}</button>
        </div>
      </template>
      <div class="empty" v-if="error" role="alert">{{error}} <button class="link" @click="init">重新加载</button></div>
      <p class="empty" v-else-if="loading">正在逛摊…</p>
      <div class="empty" v-else-if="!items.length">{{channel==='PERSONAL'&&scope==='market'?'暂无可推荐商品。':'这里还没有商品。'}}<button class="link" @click="reset">回到全部摊位</button></div>
      <div v-else class="goods">
        <button class="listing" ref="cards" v-for="(item,index) in items" :data-position="index+1" :key="item.id" @click="show(item)">
          <photo :item="item"/>
          <div class="caption">
            <h3>{{item.title||'商品暂不可用'}}</h3>
            <div class="location"><i class="el-icon-location-outline"></i> {{item.area||'已隐藏'}}</div>
          </div>
          <small class="history-time" v-if="item.heat!=null">近 7 天热度 · {{item.heat}}</small>
          <small class="history-time" v-if="item.viewedAt">浏览于 {{time(item.viewedAt)}}</small>
          <strong v-if="item.price">¥{{money(item.price)}}</strong>
          <span class="sticker" v-if="item.availability!=='AVAILABLE'">{{status(item)}}</span>
        </button>
      </div>
      <nav v-if="total>12" class="tabs">
        <button :disabled="page===1" @click="load(page-1)">上一页</button>{{page}} / {{Math.ceil(total/12)}}
        <button :disabled="page*12>=total" @click="load(page+1)">下一页</button>
      </nav>
    </main>
  </div>
  <dialog ref="panel" :class="{productDetail:panel==='detail'}" aria-label="拾集" @click.self="close" @close="onClose">
    <admin-panel v-if="panel==='admin'" :me="me" @updated="load()"/>
    <inbox v-if="panel==='inbox'" @count="unread=$event" @jump="jump"/>
    <my-cases v-if="panel==='cases'" :target="target"/>
    <reviews v-if="panel==='reviews'" :profile="seller"/>
    <inspection v-if="panel==='inspection'" @updated="load()"/>
    <section v-if="panel==='hidden'">
      <h2>商品暂不可用</h2><p>重新上架后可在收藏中查看。</p>
      <button class="link" :disabled="busy" @click="favorite">取消收藏</button>
      <p role="alert" v-if="actionError">{{actionError}}</p>
    </section>
    <orders @profile="profile" @revisit="revisit" v-if="panel==='orders'" :initial-id="orderId" @updated="load()"/>
    <account-panel v-if="panel==='account'" :key="me.id||'guest'" :me="me" @changed="changed"/>
    <product-form v-if="panel==='edit'" :product="selected" :categories="categories" :conditions="conditions" @saved="saved"/>
    <div v-if="panel==='detail' && selected">
      <photo :item="{coverKey:selected.imageKeys[image]}"/>
      <section>
        <div v-if="selected.imageKeys.length>1" class="thumbs">
          <button v-for="(key,i) in selected.imageKeys" :key="i" @click="image=i"><photo :item="{coverKey:key}"/></button>
        </div>
        <h2>{{selected.title}}</h2>
        <button class="share" v-if="scope!=='products'" @click="share">复制商品链接</button>
        <small v-if="shared" role="status">{{shared}}</small>
        <button class="identity seller-link" @click="storefront(selected.seller)">
          <img v-if="selected.seller.avatarUrl" :src="selected.seller.avatarUrl" alt="" class="face">
          <span v-else class="face">{{selected.sellerName.slice(0,1)}}</span>
          <b>{{selected.sellerName}}</b><small v-if="selected.seller.verified">校园已认证</small><span>›</span>
        </button>
        <p class="meta">{{selected.viewCount}} 次浏览</p>
        <strong>¥{{money(selected.price)}}</strong>　{{selected.conditionCode}} · {{selected.area}}
        <p class="desc">{{selected.description}}</p>
        <p v-if="selected.edition">版次 · {{selected.edition}}</p>
        <p v-if="selected.model">型号 · {{selected.model}}</p>
        <p v-if="selected.faultText">故障说明 · {{selected.faultText}}</p>
        <h3>面交安排</h3>
        <p v-if="selected.availability!=='AVAILABLE'">{{status(selected)}}</p>
        <p v-if="selected.auditReason">审核意见 · {{selected.auditReason}}</p>
        <button class="link" v-if="me.tradeRestricted" @click="target={targetType:'PENALTY'};open('cases')">交易受限，查看处罚与申诉</button>
        <label class="slot" v-for="s in selected.slots" :key="s.id">
          <input v-if="canBook" type="radio" name="slot" v-model="slot" :value="s.id" @change="requestNo=''">
          {{s.place}}<br>{{time(s.startAt)}} 至 {{time(s.endAt)}}
        </label>
        <div v-if="scope==='products' && selected.tradeStatus==='FREE' && selected.auditStatus==='BLOCKED'">
          <p>请按审核意见修改商品并保存，再提交复核。</p>
          <button class="primary" @click="open('edit')">修改商品</button>
          <button class="link" @click="resubmit" :disabled="busy">提交复核</button>
        </div>
        <div v-else-if="scope==='products' && selected.tradeStatus==='FREE' && selected.auditStatus==='NORMAL'">
          <button class="primary" @click="open('edit')">编辑商品</button>
          <button v-if="selected.allowedActions.includes('PAUSE')||selected.allowedActions.includes('RELIST')" class="link" @click="pause" :disabled="busy">{{selected.pauseReason==='NONE'?'暂停预约':'重新上架'}}</button>
        </div>
        <div class="detail-actions" v-else-if="scope!=='products' && me.role!=='ADMIN'">
          <button v-if="canBook" class="primary" :disabled="busy" @click="book">{{!me.loggedIn?'登录后预约':!me.verified?'认证后预约':'立即预约'}}</button>
          <button class="link" :disabled="busy" @click="favorite">{{selected.favorited?'取消收藏':'收藏商品'}}</button>
        </div>
        <report-form v-if="me.role==='USER'&&selected.sellerId!==me.id" :product-id="selected.id"/>
        <p v-if="actionError" role="alert">{{actionError}}</p>
      </section>
    </div>
    <button class="close" aria-label="关闭" @click="close">×</button>
  </dialog>
  <div class="notice" v-if="notice" role="status">{{notice}}</div>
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

const defaults=()=>({keyword:'',categoryId:'',conditionCode:'',minPrice:'',maxPrice:''})
const uniqueId=()=>Array.from(crypto.getRandomValues(new Uint8Array(16)),n=>n.toString(16).padStart(2,'0')).join('')
export default {
  components:{AdminPanel,Inbox,MyCases,Reviews,ReportForm,Photo,AccountPanel,ProductForm,Orders,Inspection},
  computed:{
    canBook(){return this.selected && this.selected.sellerId!==this.me.id && this.selected.availability==='AVAILABLE' && this.me.role!=='ADMIN' && !this.me.tradeRestricted && (!this.me.verified || this.selected.allowedActions.includes('BOOK'))}
  },
  data:()=>({
    unread:0,target:null,channel:'PERSONAL',channels:{PERSONAL:'为你推荐',LATEST:'最新发布',HOT:'热门好物'},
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
    async poll(){
      const id=this.me.id
      if(!id||document.hidden)return
      try{
        const data=await api('/notifications/unread-count')
        if(this.me.id===id){
          const profile=await api('/me')
          if(this.me.id!==id)return
          if(profile.id!==id){this.sessionLost();return}
          if(this.me.id===id)this.me.tradeRestricted=profile.tradeRestricted
        }
        if(id===this.me.id)this.unread=data.total
      }catch(e){if(this.panel==='inbox')this.tell(e.message)}
    },
    async profile(id){
      try{this.storefront(await api('/users/'+id))}catch(e){this.close();this.tell(e.message)}
    },
    jump(n){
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
      if(item.availability==='UNAVAILABLE')return '暂不可预约'
      if(item.auditStatus==='PENDING')return '等待复核'
      if(item.auditStatus==='BLOCKED')return '违规下架'
      if(item.tradeStatus==='SOLD')return '已售'
      if(item.tradeStatus==='RESERVED')return '已预约'
      return item.availability==='NO_SLOTS'?'暂无可约时间':'暂停预约'
    },
    tell(msg){this.notice=msg;clearTimeout(this.timer);this.timer=setTimeout(()=>this.notice='',3000)},
    open(panel){this.panel=panel;this.actionError='';this.$refs.panel.showModal();this.$refs.panel.scrollTop=0},
    close(){this.$refs.panel.close()},
    onClose(){if(!this.$refs.panel.open){this.panel='';this.selected=null}},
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
      this.me={};this.items=[];this.seller=null;this.scope='market'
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
      this.me=me
      if(me.loggedIn && this.selected){
        if(!me.verified && me.role!=='ADMIN'){this.$nextTick(()=>this.open('account'));return}
        this.show(this.selected)
      }else{this.close();this.go('market')}
      this.tell(msg)
    },
    go(scope){this.scope=scope;this.load(1)},
    switchChannel(k){this.channel=k;this.filters=defaults();this.search()},
    reset(){this.channel='LATEST';this.filters=defaults();this.group=0;this.scope='market';this.search()},
    search(){if(Object.values(this.filters).some(v=>v!==''))this.channel='';else if(!this.channel)this.channel='LATEST';this.query={...this.filters,scene:this.group};this.load(1)},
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
        this.items=result.items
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
      if(!this.me.verified){this.open('account');return}
      if(this.me.tradeRestricted){this.actionError='当前账号限制交易';return}
      if(!this.slot){this.actionError='请先选择面交时段';return}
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
    async favorite(){
      if(!this.me.loggedIn){this.open('account');return}
      this.busy=true
      const p=this.selected
      try{
        p.favorited=(await api('/me/favorites/'+p.id,p.favorited?'DELETE':'PUT')).favorited
        if(this.panel==='hidden')this.close()
        if(this.scope==='favorites')this.load()
      }catch(e){this.actionError=e.message}
      finally{this.busy=false}
    },
    publish(){
      if(!this.me.loggedIn||!this.me.verified){this.open('account');return}
      if(this.me.tradeRestricted){this.target={targetType:'PENALTY'};this.open('cases');return}
      this.selected=null
      this.open('edit')
    },
    saved(){this.close();this.go('products');this.tell('商品已保存')},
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
