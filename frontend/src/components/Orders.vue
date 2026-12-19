<template>
  <section class="orders">
    <template v-if="!order">
      <h2>我的订单</h2>
      <p v-if="!busy && !items.length">还没有预约记录</p>
      <button v-for="o in items" :key="o.orderId" class="order-row" @click="select(o.orderId)">
        <small>{{o.myRole==='BUYER'?'买入':'卖出'}} · {{state[o.status]}}</small>
        <b>{{o.snapshot.title}}</b>　¥{{o.agreedPrice}}<br>{{time(o.startAt)}} · {{o.snapshot.place}}
      </button>
      <button v-if="page>1" class="link" @click="list(page-1)">上一页</button>
      <button v-if="page*10<total" class="link" @click="list(page+1)">下一页</button>
    </template>
    <template v-else>
      <button class="link" @click="list(page)">‹ 我的订单</button>
      <h2>{{state[order.status]}}</h2>
      <small>订单 #{{order.orderId}} · {{order.counterparty}}</small>
      <h3>{{order.snapshot.title}}</h3>
      <p>¥{{order.agreedPrice}} · {{order.snapshot.conditionCode}} · {{order.snapshot.place}}<br>
        {{time(order.startAt)}} 至 {{time(order.endAt)}}</p>
      <details><summary>预约时的商品描述</summary><p>{{order.snapshot.description}}</p></details>
      <p v-if="order.cancelReason">取消原因 · {{order.cancelReason}}</p>
      <p v-if="order.status==='COMPLETED'">已模拟结算 ¥{{order.agreedPrice}}，未发生线上扣款。</p>
      <p v-if="order.status==='DISPUTED'">争议已登记，等待处理。商品保持锁定，暂停结算。</p>
      <p v-if="order.dueAt">{{waiting?'未确认将自动取消':'未回应将转入争议'}} · {{time(order.dueAt)}}</p>
      <p v-if="confirmed">你已确认交接 · {{time(confirmed)}}</p>
      <div v-if="active && !mode">
        <button class="primary" v-if="!confirmed" @click="mode='confirm'">确认交接</button>
        <button class="link" @click="mode=waiting?'cancel':'disputes'">{{waiting?'取消预约':'申请争议'}}</button>
      </div>
      <form v-if="mode" @submit.prevent="act">
        <p v-if="mode==='confirm'">请核实已完成线下面交。确认后不可撤回。</p>
        <template v-else>
          <label>{{mode==='cancel'?'取消原因':'争议原因'}}<textarea required v-model.trim="reason" maxlength="2000"></textarea></label>
          <label v-if="mode==='cancel' && order.myRole==='SELLER'">取消后移除本次时段
            <select v-model="sellerAction" required><option value="">请选择</option><option value="RESUME">恢复预约</option><option value="PAUSE">暂停预约</option></select>
          </label>
          <label v-if="mode==='disputes'">图片凭证（可选）<input type="file" multiple accept="image/jpeg,image/png" ref="proof"></label>
        </template>
        <button class="primary" :disabled="busy">{{mode==='confirm'?'确认已交接':'提交原因'}}</button>
        <button type="button" class="link" @click="mode=''" :disabled="busy">暂不操作</button>
      </form>
      <h3>订单留言</h3>
      <div class="messages"><p v-for="m in messages" :key="m.id"><b>{{m.nickname}}</b>　{{m.body}}</p></div>
      <form v-if="active" @submit.prevent="send">
        <input v-model.trim="body" placeholder="协调面交时间和地点" required maxlength="2000">
        <button class="link" :disabled="busy">发送留言</button>
      </form>
    </template>
    <p role="alert" v-if="error">{{error}}</p>
  </section>
</template>
<script>
import {api,upload} from '../api/client'
export default {
  props:['initialId'],
  data:()=>({order:null,items:[],total:0,page:1,messages:[],busy:false,error:'',mode:'',sellerAction:'',body:'',reason:'',
    state:{WAITING:'待交接',ONE_CONFIRMED:'单方已确认',COMPLETED:'已完成',CANCELLED:'已取消',DISPUTED:'争议处理中'}}),
  computed:{
    waiting(){return this.order.status==='WAITING'},
    active(){return this.waiting||this.order.status==='ONE_CONFIRMED'},
    confirmed(){return this.order.myRole==='BUYER'?this.order.buyerConfirmedAt:this.order.sellerConfirmedAt}
  },
  created(){this.initialId?this.select(this.initialId):this.list(1)},
  beforeDestroy(){clearInterval(this.timer)},
  methods:{
    time(t){return t.slice(0,16).replace('T',' ')},
    async run(action){
      if(this.busy)return
      this.busy=true;this.error=''
      try{await action()}catch(e){this.error=e.message}finally{this.busy=false}
    },
    list(page){
      if(this.busy)return
      clearInterval(this.timer)
      this.order=null;this.mode='';this.body='';this.reason='';this.messages=[];this.sellerAction=''
      this.run(async()=>{const result=await api('/orders?page='+page);this.items=result.items;this.page=page;this.total=result.total})
    },
    select(id){
      this.run(async()=>{
        this.order=await api('/orders/'+id)
        this.timer=setInterval(()=>{if(!document.hidden&&!this.busy)this.run(()=>this.refresh(id))},6000)
        await this.refresh(id)
      })
    },
    async refresh(id){
      const latest=await api('/orders/'+id)
      if(this.order.status!==latest.status)this.mode=''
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
