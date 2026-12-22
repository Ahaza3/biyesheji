<template>
<div class="booking">
  <div class="booking-heading">
    <h3>面交安排</h3>
    <button v-if="buyer" class="link" :disabled="locked" @click="refresh()">
      <i aria-hidden="true" class="el-icon-refresh"></i> 刷新时段
    </button>
  </div>
  <p v-if="product.availability!=='AVAILABLE'&&product.auditStatus==='NORMAL'" class="meta">{{availabilityLabel}}</p>
  <p v-else-if="!available.length" class="meta">暂无可约时间</p>
  <div role="group" aria-label="面交时段">
    <label class="slot" v-for="s in product.slots" :key="s.id" :class="{expired:expired(s)}">
      <input v-if="eligible" type="radio" name="slot" v-model="slot" :value="s.id"
        :disabled="locked||expired(s)" @change="choose">
      <span>
        <b>{{range(s)}}</b>
        <span class="meet-place"><i aria-hidden="true" class="el-icon-location-outline"></i> {{s.place}}</span>
      </span>
      <em v-if="expired(s)">已截止</em>
    </label>
  </div>
  <div v-if="!mine&&me.role!=='ADMIN'" class="booking-bar">
    <p v-if="progress||message" :role="progress||updated?'status':'alert'">{{progress||message}}</p>
    <div class="detail-actions">
      <button v-if="uncertain" class="primary" :disabled="working" @click="lookup">查询预约结果</button>
      <button v-else-if="stale" class="primary" :disabled="working||busy" @click="refresh()">重新加载</button>
      <button v-else-if="eligible&&available.length" class="primary" :disabled="locked" @click="submit">
        {{!me.loggedIn?'登录后预约':!me.verified?'认证后预约':intent&&!working?'重试预约':'立即预约'}}
      </button>
      <button class="link" :disabled="locked" @click="$emit('favorite')">{{product.favorited?'取消收藏':'收藏商品'}}</button>
    </div>
  </div>
</div>
</template>
<script>
import {api,uniqueId,beijingTime,serverNow} from '../api/client'

export default {
  props:['product','me','busy','mine','availabilityLabel','beforeBook'],
  data:()=>({slot:null,intent:null,now:serverNow(),progress:'',message:'',updated:false,uncertain:false,stale:false}),
  computed:{
    buyer(){return !this.mine&&this.product.sellerId!==this.me.id&&this.me.role!=='ADMIN'},
    eligible(){
      return this.buyer&&this.product.availability==='AVAILABLE'&&!this.me.tradeRestricted&&
        (!this.me.verified||this.product.allowedActions.includes('BOOK'))
    },
    working(){return !!this.progress},
    locked(){return this.busy||this.working||this.uncertain||this.stale},
    available(){return this.product.slots.filter(s=>!this.expired(s))}
  },
  mounted(){this.clock=setInterval(this.tick,1000)},
  beforeDestroy(){clearInterval(this.clock)},
  methods:{
    range({startAt,endAt}){
      const precision=[startAt,endAt].some(t=>Number(t.slice(17)))?19:16
      const sameDay=startAt.slice(0,10)===endAt.slice(0,10)
      return startAt.slice(0,precision).replace('T',' ')+' – '+endAt.slice(sameDay?11:0,precision).replace('T',' ')
    },
    expired(s){return beijingTime(s.startAt)<=this.now},
    tick(){
      this.now=serverNow()
      if(this.slot&&!this.working&&!this.uncertain&&!this.available.some(s=>s.id===this.slot)){
        this.slot=null;this.intent=null;this.updated=false
        this.message=this.available.length?'所选时段已截止，请重新选择。':'面交时段均已截止，可稍后刷新。'
      }
    },
    choose(event){
      this.message='';this.intent=null;this.updated=false
      event.target.closest('label').scrollIntoView({block:'nearest'})
    },
    canLeave(){
      if(this.working)return false
      return !this.uncertain||window.confirm('预约结果尚未确认。离开后请在「我的订单」核对，确定离开吗？')
    },
    async submit(){
      this.tick()
      if(this.locked||!this.eligible)return
      this.updated=false
      if(!this.me.verified){this.$emit('login');return}
      if(!this.slot){
        if(this.available.length)this.message='请先选择面交时段'
        this.$el.querySelector('input:enabled')?.focus()
        return
      }
      if(!this.beforeBook())return
      if(!this.intent)this.intent={productId:this.product.id,slotId:this.slot,version:this.product.version,requestNo:uniqueId()}
      this.progress='正在提交预约…'
      try{
        const order=await api('/orders','POST',this.intent,AbortSignal.timeout(12000))
        this.$emit('booked',order.orderId)
      }catch(e){
        if(this._isDestroyed)return
        if(!e.code)await this.lookup()
        else if(['PRODUCT_CHANGED','SLOT_CLOSED','TRADE_RESTRICTED','UNAVAILABLE'].includes(e.code))
          await this.refresh(e.code)
        else {this.message=e.message;this.intent=null}
      }finally{this.progress=''}
    },
    async lookup(){
      this.uncertain=true
      this.progress='正在核对预约结果…'
      try{
        const result=await api('/orders/booking?'+new URLSearchParams(this.intent),'GET',undefined,AbortSignal.timeout(10000))
        if(result.found){this.$emit('booked',result.orderId);return}
        this.uncertain=false
        this.message='暂未查到订单。重试会沿用本次预约编号。'
      }catch(e){
        this.message='预约结果尚未确认，请恢复连接后查询，或在「我的订单」核对。'
      }finally{this.progress=''}
    },
    async refresh(reason){
      this.progress='正在更新商品和时段…'
      this.updated=false
      try{
        const latest=await api('/products/'+this.product.id,'GET',undefined,AbortSignal.timeout(10000))
        const priceChanged=latest.price!==this.product.price
        const changed=latest.version!==this.product.version
        this.stale=false
        const canReselect=latest.allowedActions.includes('BOOK')&&latest.slots.length
        if(reason||changed||!canReselect||!latest.slots.some(s=>s.id===this.slot)){
          this.slot=null;this.intent=null
        }
        const hint=canReselect?'，请核对后重新选择。':'。'
        if(priceChanged)this.message='价格从 ¥'+this.product.price+' 调整为 ¥'+latest.price+hint
        else if(changed)this.message='商品信息已更新'+hint
        else if(reason==='SLOT_CLOSED')this.message='所选时段已截止，请核对最新安排。'
        else if(reason==='TRADE_RESTRICTED')this.message='当前暂不可预约，请核对交易资格。'
        else this.message='已刷新面交安排。'
        this.updated=!reason
        this.now=serverNow()
        this.$emit('refresh',latest)
      }catch(e){
        if(e.code==='UNAVAILABLE'){this.$emit('unavailable');return}
        this.stale=true;this.slot=null;this.intent=null
        this.message='无法核对最新商品信息，请重新加载后再预约。'
      }finally{this.progress=''}
    }
  }
}
</script>
