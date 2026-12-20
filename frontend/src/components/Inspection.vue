<template>
  <section class="inspection">
    <h2>商品巡查</h2>
    <p class="meta">仅管理员可见 · 按商品编号倒序</p>
    <form v-if="selected" @submit.prevent="submit">
      <button type="button" class="link" @click="selected=null">‹ 返回清单</button>
      <h3>{{selected.title}}</h3>
      <small>{{selected.sellerName}} · {{selected.categoryName}} · 版本 {{selected.version}}</small>
      <p>¥{{selected.price}} · {{selected.conditionCode}} · {{selected.area}}</p>
      <div class="snapshots">
        <photo v-for="key in selected.images" :key="key" :item="{coverKey:key}" :inspection-id="selected.id"/>
      </div>
      <p class="desc">{{selected.description}}</p>
      <p v-if="selected.edition">版次 · {{selected.edition}}</p>
      <p v-if="selected.model">型号 · {{selected.model}}</p>
      <p v-if="selected.faultText">故障说明 · {{selected.faultText}}</p>
      <p class="slot">{{warning[selected.orderStatus] || '停止公开展示及新预约，历史订单不变。'}}</p>
      <label>下架原因<textarea v-model.trim="reason" required maxlength="2000"></textarea></label>
      <button class="primary" :disabled="busy || !reason">确认违规下架</button>
    </form>
    <template v-else>
      <p v-if="message" role="status">{{message}}</p>
      <button class="order-row" v-for="p in items" :key="p.id" @click="inspect(p.id)" :disabled="busy">
        <small>#{{p.id}} · {{p.sellerName}} · {{states[p.orderStatus||p.tradeStatus]}}</small>
        <b>{{p.title}}</b>
      </button>
      <p v-if="!busy&&!items.length">本页暂无商品</p>
      <button class="link" v-if="page>1" @click="load(page-1)">上一页</button>
      <button class="link" v-if="items.length===20" @click="load(page+1)">下一页</button>
    </template>
    <p v-if="error" role="alert">{{error}}</p>
  </section>
</template>
<script>
import {api} from '../api/client'
import Photo from './Photo.vue'
export default {
  components:{Photo},
  data:()=>({page:1,items:[],selected:null,reason:'',busy:false,error:'',message:'',
    states:{FREE:'未预约',SOLD:'已售',WAITING:'待交接',ONE_CONFIRMED:'单方已确认',DISPUTED:'争议中',CANCELLED:'已取消'},
    warning:{WAITING:'双方还未确认，下架将取消本次预约。',ONE_CONFIRMED:'已有一方确认，下架将转入争议并暂停结算。',DISPUTED:'已有争议，下架后继续锁定。'}}),
  created(){this.load(1)},
  methods:{
    async inspect(id){
      this.busy=true;this.reason='';this.message='';this.error=''
      try{this.selected=await api('/admin/products/'+id)}
      catch(e){this.error=e.message}finally{this.busy=false}
    },
    async load(page){
      this.busy=true;this.error=''
      try{this.items=await api('/admin/products?page='+page);this.page=page}
      catch(e){this.error=e.message}finally{this.busy=false}
    },
    async submit(){
      if(this.busy)return
      this.busy=true
      try{
        const {id,version}=this.selected
        const result=await api('/admin/products/'+id+'/takedown','POST',{version,reason:this.reason})
        this.message='商品已下架'+(this.states[result.orderStatus]?' · 订单'+this.states[result.orderStatus]:'')
        this.selected=null
        this.$emit('updated')
        await this.load(this.page)
      }catch(e){this.error=e.message;if(e.code==='PRODUCT_CHANGED'){this.selected=null;this.message=e.message;await this.load(this.page)}}
      finally{this.busy=false}
    }
  }
}
</script>
