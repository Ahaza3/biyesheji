<template>
  <section class="orders">
    <template v-if="!order">
      <h2>我的订单</h2>
      <div class="pair">
        <label>交易身份<select v-model="role" :disabled="busy" @change="list(1)">
          <option value="">全部订单</option><option value="BUYER">我买入的</option><option value="SELLER">我卖出的</option>
        </select></label>
        <label>订单状态<select v-model="status" :disabled="busy" @change="list(1)">
          <option value="">全部状态</option><option v-for="(label,key) in state" :key="key" :value="key">{{label}}</option>
        </select></label>
      </div>
      <p v-if="!busy && !items.length">暂无匹配的订单</p>
      <button v-for="o in items" :key="o.orderId" class="order-row" @click="select(o.orderId)">
        <div class="order-summary">
          <photo :item="{coverKey:o.snapshot.images[0]}" :order-id="o.orderId"/>
          <div>
            <small>{{o.myRole==='BUYER'?'买入':'卖出'}} · <span :class="o.status">{{state[o.status]}}</span></small>
            <b>{{o.snapshot.title}}</b>
            <strong>¥{{o.agreedPrice}}</strong>
          </div>
        </div>
        <span class="meta"><i class="el-icon-time"></i> {{time(o.startAt)}} · {{o.snapshot.place}}</span>
      </button>
      <button v-if="page>1" class="link" @click="list(page-1)">上一页</button>
      <button v-if="page*10<total" class="link" @click="list(page+1)">下一页</button>
    </template>
    <template v-else>
      <button class="link" @click="list(page)">‹ 我的订单</button>
      <h2>{{state[order.status]}}</h2>
      <small>订单 #{{order.orderId}} · {{order.myRole==='BUYER'?'卖家':'买家'}} {{order.counterparty}}</small>
      <button class="link" @click="$emit('profile',order.counterpartyId)">查看对方主页</button>
      <h3>{{order.snapshot.title}}</h3>
      <p>¥{{order.agreedPrice}} · {{order.snapshot.conditionCode}} · {{order.snapshot.place}}<br>
        {{time(order.startAt)}} 至 {{time(order.endAt)}}</p>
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
      <button v-if="order.status==='CANCELLED'" class="link" @click="$emit('revisit',order.productId)">查看当前商品与可约时段</button>
      <p v-if="order.triggerType">争议来源 · {{({MANUAL:'用户申请',TIMEOUT:'回应超时',TAKEDOWN:'违规下架'})[order.triggerType]}}</p>
      <p v-if="order.myDisputeReason">我的申请 · {{order.myDisputeReason}}</p>
      <p v-if="order.status==='COMPLETED'">已模拟结算 ¥{{order.agreedPrice}}，未发生线上扣款。</p>
      <p v-if="order.status==='DISPUTED'">争议已登记，等待处理。商品保持锁定，暂停结算。</p>
      <p v-if="order.dueAt">{{waiting?'未确认将自动取消':'未回应将转入争议'}} · {{time(order.dueAt)}}</p>
      <p v-if="order.dueAt" class="slot">{{remaining}}</p>
      <p v-if="confirmed">你已确认交接 · {{time(confirmed)}}</p>
      <div v-if="active && !mode">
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
      <h3>订单留言</h3>
      <div class="messages"><p v-for="m in messages" :key="m.id"><img v-if="m.avatarUrl" class="face" :src="m.avatarUrl" alt=""><span v-else class="face">{{m.nickname.slice(0,1)}}</span> <b>{{m.nickname}}</b>　{{m.body}}</p></div>
      <form v-if="active" @submit.prevent="send">
        <input v-model.trim="body" placeholder="协调面交时间和地点" required maxlength="2000">
        <button class="link" :disabled="busy">发送留言</button>
      </form>
      <order-community :key="order.orderId+order.status" :order="order" :messages="messages" @updated="run(()=>refresh(order.orderId))"/>
    </template>
    <p v-if="busy && !order" role="status">正在读取订单…</p>
    <p role="alert" v-if="error">{{error}} <button class="link" @click="order?run(()=>refresh(order.orderId)):list(page)">刷新</button></p>
  </section>
</template>
<script>
import {api,upload,serverNow,beijingTime} from '../api/client'
import OrderCommunity from './OrderCommunity.vue'
import Photo from './Photo.vue'
export default {
  components:{Photo,OrderCommunity},
  props:['initialId'],
  data:()=>({now:serverNow(),role:'',status:'',order:null,items:[],total:0,page:1,messages:[],busy:false,error:'',mode:'',sellerAction:'',body:'',reason:'',
    state:{WAITING:'待交接',ONE_CONFIRMED:'单方已确认',COMPLETED:'已完成',CANCELLED:'已取消',DISPUTED:'争议处理中'}}),
  computed:{
    waiting(){return this.order.status==='WAITING'},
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
      const previous=this.seconds
      this.now=serverNow()
      if(previous>0 && this.seconds<=0 && !this.busy && !document.hidden)this.run(()=>this.refresh(this.order.orderId))
    },1000)
    this.initialId?this.select(this.initialId):this.list(1)},
  beforeDestroy(){clearInterval(this.timer);clearInterval(this.clock)},
  methods:{
    time(t){return t.slice(0,16).replace('T',' ')},
    async run(action){
      if(this.busy)return
      this.busy=true;this.error=''
      try{await action()}catch(e){
        this.error=e.message
        if(['FORBIDDEN','UNAVAILABLE','LOGIN_REQUIRED'].includes(e.code)){
          clearInterval(this.timer);this.order=null;this.items=[];this.messages=[];this.mode='';this.body='';this.reason=''
        }else if(e.code==='ORDER_CHANGED'&&this.order){
          this.mode=''
          await this.refresh(this.order.orderId).catch(()=>{})
        }
      }finally{this.busy=false}
    },
    list(page){
      if(this.busy)return
      clearInterval(this.timer)
      this.$el?.closest('dialog')?.scrollTo(0,0)
      this.order=null;this.mode='';this.body='';this.reason='';this.messages=[];this.sellerAction=''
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
        this.order=await api('/orders/'+id)
        this.$el?.closest('dialog')?.scrollTo(0,0)
        if(this._isDestroyed)return
        this.timer=setInterval(()=>{if(!document.hidden&&!this.busy&&!this.error)this.run(()=>this.refresh(id))},6000)
        await this.refresh(id)
      })
    },
    async refresh(id){
      const latest=await api('/orders/'+id)
      if(this.order.status!==latest.status){this.mode='';this.$emit('updated')}
      this.now=serverNow()
      this.order=latest
      let more
      do{
        const after=this.messages.at(-1)?.id||0
        const result=await api('/orders/'+id+'/messages?afterId='+after)
        this.messages.push(...result.items);more=result.hasMore
      }while(more)
    },
    send(){
      this.run(async()=>{
        const id=this.order.orderId
        const result=await api('/orders/'+id+'/messages','POST',{body:this.body})
        if(!result.expired)this.body=''
        else this.error='订单已到期，留言未发送'
        await this.refresh(id)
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
