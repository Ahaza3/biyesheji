<template>
  <section class="orders">
    <template v-if="!order && !requestedId">
      <h2>我的订单</h2>
      <div class="pair">
        <label>交易身份<select v-model="role" :disabled="busy" @change="list(1)">
          <option value="">全部订单</option><option value="BUYER">我买入的</option><option value="SELLER">我卖出的</option>
        </select></label>
        <label>订单状态<select v-model="status" :disabled="busy" @change="list(1)">
          <option value="">全部状态</option><option v-for="(label,key) in state" :key="key" :value="key">{{label}}</option>
        </select></label>
      </div>
      <p v-if="!busy && !error && !items.length">暂无匹配的订单</p>
      <button v-for="o in items" :key="o.orderId" class="order-row" @click="select(o.orderId)">
        <div class="order-summary">
          <photo :item="{coverKey:o.snapshot.images[0]}" :order-id="o.orderId"/>
          <div>
            <small>{{o.myRole==='BUYER'?'买入':'卖出'}} · <span :class="o.status">{{state[o.status]}}</span></small>
            <b>{{o.snapshot.title}}</b>
            <strong>¥{{o.agreedPrice}}</strong>
            <span v-if="o.allowedActions.includes('REVIEW')" class="review-reminder">待评价 · {{time(o.reviewDeadline)}} 前</span>
          </div>
        </div>
        <span class="meta"><i class="el-icon-time"></i> {{time(o.startAt)}} · {{o.snapshot.place}}</span>
      </button>
      <button v-if="page>1" class="link" @click="list(page-1)">上一页</button>
      <button v-if="page*10<total" class="link" @click="list(page+1)">下一页</button>
    </template>
    <template v-else-if="order">
      <button v-if="!fromMail" class="link order-back" :disabled="busy" @click="list(page)">‹ 我的订单</button>
      <div class="trade-heading">
        <h2>{{state[order.status]}}</h2>
        <span>订单 #{{order.orderId}}</span>
      </div>
      <div class="order-summary">
        <photo :item="{coverKey:order.snapshot.images[0]}" :order-id="order.orderId"/>
        <div><b>{{order.snapshot.title}}</b><small>{{order.snapshot.conditionCode}}</small><strong>¥{{order.agreedPrice}}</strong></div>
      </div>
      <div class="meet-info">
        <div><i class="el-icon-location-outline"></i>{{order.snapshot.place}}</div>
        <div><i class="el-icon-time"></i>{{time(order.startAt)}} 至 {{order.endAt.slice(0,10)===order.startAt.slice(0,10)?order.endAt.slice(11,16):time(order.endAt)}}</div>
        <button @click="canLeave()&&$emit('profile',order.counterpartyId)"><i class="el-icon-user"></i>{{order.myRole==='BUYER'?'卖家':'买家'}} · {{order.counterparty}} ›</button>
      </div>
      <details><summary>预约时的商品快照</summary>
        <div class="snapshots">
          <photo v-for="(key,i) in order.snapshot.images" :key="i" :order-id="order.orderId" :item="{coverKey:key}"/>
        </div>
        <p>{{order.snapshot.description}}</p>
        <p v-if="order.snapshot.edition">版次 · {{order.snapshot.edition}}</p>
        <p v-if="order.snapshot.model">型号 · {{order.snapshot.model}}</p>
        <p v-if="order.snapshot.faultText">故障说明 · {{order.snapshot.faultText}}</p>
      </details>
      <p v-if="order.cancelReason">取消原因 · {{order.cancelReason}}</p>
      <button v-if="order.status==='CANCELLED'" class="link" @click="canLeave()&&$emit('revisit',order.productId)">查看当前商品与可约时段</button>
      <p v-if="order.triggerType">争议来源 · {{({MANUAL:'用户申请',TIMEOUT:'回应超时',TAKEDOWN:'违规下架'})[order.triggerType]}}</p>
      <p v-if="order.myDisputeReason">我的申请 · {{order.myDisputeReason}}</p>
      <p v-if="order.status==='COMPLETED'">已模拟结算 ¥{{order.agreedPrice}}，未发生线上扣款。</p>
      <p v-if="order.status==='DISPUTED'">争议已登记，等待处理。商品保持锁定，暂停结算。</p>
      <div v-if="order.dueAt" class="deadline">
        <span>{{waiting?'未确认将自动取消':'未回应将转入争议'}} · {{time(order.dueAt)}}</span>
        <strong>{{remaining}}</strong>
      </div>
      <p v-if="confirmed">你已确认交接 · {{time(confirmed)}}</p>
      <div v-if="active && !mode" class="trade-actions">
        <button class="primary" v-if="order.allowedActions.includes('CONFIRM')" @click="mode='confirm'">确认交接</button>
        <button class="link" @click="mode=waiting?'cancel':'disputes'">{{waiting?'取消预约':'申请争议'}}</button>
      </div>
      <form v-if="mode && active" @submit.prevent="act">
        <p v-if="mode==='confirm'">请核实已完成线下面交。确认后不可撤回。</p>
        <template v-else>
          <label>{{mode==='cancel'?'取消原因':'争议原因'}}<textarea required v-model.trim="reason" maxlength="2000"></textarea></label>
          <label v-if="mode==='cancel' && order.myRole==='SELLER'">取消后移除本次时段
            <select v-model="sellerAction" required><option value="">请选择</option><option value="RESUME">恢复预约</option><option value="PAUSE">暂停预约</option></select>
          </label>
          <label v-if="mode==='disputes'">图片凭证（可选）<input type="file" multiple accept="image/jpeg,image/png" ref="proof"></label>
        </template>
        <button class="primary" :disabled="busy">{{mode==='confirm'?'确认已交接':'提交原因'}}</button>
        <button type="button" class="link" @click="mode=''" :disabled="busy">{{mode==='confirm'?'暂不确认':'暂不操作'}}</button>
      </form>
      <trade-review v-if="order.status==='COMPLETED'" ref="review" :key="order.orderId" :order="order"
        :expired="reviewExpired" :busy="busy" :checking="checkingReview" @submit="review"/>
      <p role="alert" v-if="error">{{error}} <button class="link" :disabled="busy" @click="retry">重新加载</button></p>
      <h3>订单留言</h3>
      <div class="messages" ref="thread" role="log" aria-label="订单留言" tabindex="0">
        <div v-for="m in messages" :key="m.id" class="chat-line" :class="{mine:m.mine}">
          <img v-if="m.avatarUrl" class="face" :src="m.avatarUrl" alt=""><span v-else class="face">{{m.nickname.slice(0,1)}}</span>
          <div><small>{{m.mine?'我':m.nickname}} · {{time(m.createdAt).slice(5)}}</small><p>{{m.body}}</p></div>
        </div>
        <p v-if="!messages.length&&!error&&!busy" class="meta">暂无留言{{active?'，可以在这里确认面交安排。':'。'}}</p>
      </div>
      <form v-if="active" class="composer" @submit.prevent="send">
        <input aria-label="订单留言" v-model="body" :disabled="sending" placeholder="协调面交时间和地点" required maxlength="2000">
        <button class="primary" :disabled="busy||!body.trim()">发送留言</button>
      </form>
      <order-community ref="community" :key="order.orderId+order.status" :order="order" :messages="messages"/>
    </template>
    <p v-if="busy && !order" role="status">正在读取订单…</p>
    <p role="alert" v-if="error&&!order">{{error}} <button class="link" :disabled="busy" @click="retry">重新加载</button></p>
    <button v-if="requestedId&&!order&&!busy&&!fromMail" class="link" @click="list(page)">‹ 我的订单</button>
  </section>
</template>
<script>
import {api,upload,serverNow,beijingTime} from '../api/client'
import OrderCommunity from './OrderCommunity.vue'
import TradeReview from './TradeReview.vue'
import Photo from './Photo.vue'
export default {
  components:{Photo,OrderCommunity,TradeReview},
  props:['initialId','fromMail'],
  data:()=>({now:serverNow(),role:'',status:'',order:null,items:[],total:0,page:1,messages:[],busy:false,error:'',mode:'',sellerAction:'',body:'',reason:'',
    sending:false,requestedId:null,revision:0,checkingReview:false,
    state:{WAITING:'待交接',ONE_CONFIRMED:'单方已确认',COMPLETED:'已完成',CANCELLED:'已取消',DISPUTED:'争议处理中'}}),
  computed:{
    waiting(){return this.order.status==='WAITING'},
    reviewExpired(){return !!this.order?.reviewDeadline&&this.now>=beijingTime(this.order.reviewDeadline)},
    seconds(){return this.order?.dueAt?Math.ceil((beijingTime(this.order.dueAt)-this.now)/1000):0},
    remaining(){
      const s=this.seconds
      if(s<=0)return '已到截止时间，正在核对订单状态…'
      const pad=n=>String(n).padStart(2,'0')
      return '还剩 '+[Math.floor(s/3600),Math.floor(s/60)%60,s%60].map(pad).join(':')
    },
    active(){return this.order.allowedActions.includes('MESSAGE')&&this.seconds>0},
    confirmed(){return this.order.myRole==='BUYER'?this.order.buyerConfirmedAt:this.order.sellerConfirmedAt}
  },
  created(){
    this.clock=setInterval(()=>{
      const previous=this.seconds,expired=this.reviewExpired
      this.now=serverNow()
      if((previous>0 && this.seconds<=0)||(!expired&&this.reviewExpired))this.poll()
    },1000)
    this.initialId?this.select(this.initialId):this.list(1)},
  beforeDestroy(){this.revision++;clearInterval(this.timer);clearInterval(this.clock)},
  methods:{
    canLeave(){
      return (!this.$refs.review||this.$refs.review.canLeave())&&(!this.$refs.community||this.$refs.community.canLeave())
    },
    time(t){return t.slice(0,16).replace('T',' ')},
    async run(action,background=false){
      if(this.busy)return
      const rev=++this.revision
      this.busy=!background;this.error=''
      try{await action()}catch(e){
        if(rev!==this.revision)return
        this.error=e.message
        if(['FORBIDDEN','UNAVAILABLE','LOGIN_REQUIRED'].includes(e.code)){
          this.checkingReview=false
          clearInterval(this.timer);this.order=null;this.items=[];this.messages=[];this.mode='';this.body='';this.reason=''
        }else if(e.code==='ORDER_CHANGED'&&this.order){
          this.mode=''
          await this.refresh(this.order.orderId).catch(()=>{})
        }
      }finally{if(rev===this.revision)this.busy=false}
    },
    retry(){
      if(this.order)this.run(()=>this.refresh(this.order.orderId))
      else if(this.requestedId)this.select(this.requestedId)
      else this.list(this.page)
    },
    async poll(){
      if(document.hidden||this.busy||this.polling||this.error||!this.order)return
      this.polling=true
      try{await this.run(()=>this.refresh(this.order.orderId),true)}
      finally{this.polling=false}
    },
    list(page){
      if(this.busy||!this.canLeave())return
      this.checkingReview=false
      clearInterval(this.timer)
      this.requestedId=null
      this.$el?.closest('dialog')?.scrollTo(0,0)
      this.order=null;this.mode='';this.body='';this.reason='';this.messages=[];this.sellerAction='';this.items=[];this.page=page
      this.run(async()=>{
        const query=new URLSearchParams({page})
        if(this.role)query.set('myRole',this.role)
        if(this.status)query.set('status',this.status)
        const result=await api('/orders?'+query)
        this.items=result.items;this.page=page;this.total=result.total
      })
    },
    select(id){
      this.run(async()=>{
        this.requestedId=id
        const latest=await api('/orders/'+id)
        this.$el?.closest('dialog')?.scrollTo(0,0)
        if(this._isDestroyed)return
        this.order=latest;this.now=serverNow()
        this.timer=setInterval(this.poll,6000)
        await this.readMessages(id,this.revision,true)
      })
    },
    async refresh(id,follow=false){
      const rev=this.revision
      const latest=await api('/orders/'+id)
      if(rev!==this.revision)return
      if(this.order.status!==latest.status){this.mode='';this.reason='';this.sellerAction='';this.$emit('updated')}
      this.now=serverNow()
      if(this.checkingReview&&!latest.reviewSubmittedAt&&latest.allowedActions.includes('REVIEW'))
        this.error='暂未查到已提交的评价，已保留填写内容。'
      this.order=latest
      this.checkingReview=false
      await this.readMessages(id,rev,follow)
    },
    review(input){
      if(this.checkingReview||this.reviewExpired||!this.order.allowedActions.includes('REVIEW'))return
      this.run(async()=>{
        const id=this.order.orderId
        try{
          const receipt=await api('/orders/'+id+'/reviews','POST',input)
          // A successful write stays acknowledged even if the following read fails.
          this.order={...this.order,myReviewId:receipt.reviewId,reviewSubmittedAt:receipt.submittedAt,
            canReview:false,allowedActions:this.order.allowedActions.filter(a=>a!=='REVIEW')}
        }catch(e){
          if(e.code&&e.code!=='STATE_CHANGED')throw e
          this.checkingReview=true
        }
        await this.refresh(id)
      })
    },
    async readMessages(id,rev,follow){
      let more
      do{
        const after=this.messages.at(-1)?.id||0
        const result=await api('/orders/'+id+'/messages?afterId='+after).catch(e=>{
          e.message='留言加载失败，'+e.message
          throw e
        })
        if(rev!==this.revision)return
        const thread=this.$refs.thread
        const nearEnd=!thread||thread.scrollHeight-thread.scrollTop-thread.clientHeight<36
        this.messages.push(...result.items);more=result.hasMore
        if(result.items.length&&(follow||nearEnd))this.$nextTick(()=>{
          const el=this.$refs.thread
          if(el&&rev===this.revision)el.scrollTop=el.scrollHeight
        })
      }while(more)
    },
    send(){
      this.run(async()=>{
        const id=this.order.orderId
        this.sending=true
        try{
          const result=await api('/orders/'+id+'/messages','POST',{body:this.body.trim()})
          if(!result.expired)this.body=''
          else this.error='订单已到期，留言未发送'
        }finally{this.sending=false}
        await this.refresh(id,true)
      })
    },
    act(){
      this.run(async()=>{
        const files=[]
        if(this.$refs.proof)for(const f of this.$refs.proof.files)files.push(await upload(f,'DISPUTE'))
        this.order=await api('/orders/'+this.order.orderId+'/'+this.mode,'POST',{
          reason:this.reason,sellerAction:this.sellerAction,imageKeys:files
        })
        this.mode='';this.reason=''
        this.$emit('updated')
      })
    }
  }
}
</script>
