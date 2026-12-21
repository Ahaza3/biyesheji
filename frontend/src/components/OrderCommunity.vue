<template>
<div>
  <p v-if="order.decisionReason">裁定理由 · {{order.decisionReason}}</p>
  <details v-if="order.disputeId" class="case" :open="order.status==='DISPUTED'">
    <summary>我的举证记录{{loaded?' · '+evidence.length+' 条':''}}</summary>
    <evidence-list :entries="evidence"/>
    <p v-if="!loaded && busy" role="status">正在加载记录…</p>
    <button class="link" v-else-if="!loaded" :disabled="busy" @click="run(load)">重新加载记录</button>
    <p v-else-if="!evidence.length" class="meta">你还没有提交凭证。</p>
    <p v-if="receipt" role="status">凭证 #{{receipt.evidenceId}} 已提交 · {{time(receipt.createdAt)}}</p>
    <form v-if="order.status==='DISPUTED'" @submit.prevent="append">
      <label>补充说明<textarea v-model.trim="body" :disabled="busy" placeholder="说明交接情况或补充凭证" maxlength="5000"></textarea></label>
      <label>图片凭证<input ref="files" :disabled="busy" type="file" multiple accept="image/png,image/jpeg"></label>
      <small>说明和图片至少填一项。仅你和经办管理员可查看，提交后不可修改或删除。</small>
      <button class="primary" :disabled="busy">追加证据</button>
    </form>
  </details>
  <template v-if="order.status==='COMPLETED'">
    <p v-if="order.reviewSubmittedAt">评价已提交 · {{time(order.reviewSubmittedAt)}}</p>
    <p v-else-if="!Number(order.canReview)">评价期限已结束</p>
    <small v-if="Number(order.canReview)||!order.receivedReviewId">评价截止 · {{time(order.reviewDeadline)}}</small>
    <article class="slot" v-if="order.receivedReviewId">
      <b>收到的评价 · {{'★'.repeat(order.receivedStars)}}</b>
      <p>{{keys(order.receivedTags).join(' · ')}}</p>
      <p>{{order.receivedBody}}</p>
    </article>
  </template>
  <form v-if="order.allowedActions.includes('REVIEW')" @submit.prevent="review">
    <h3>评价这次交易</h3>
    <small>成交后 7 天内可评价，双方提交或到期后公开。</small>
    <div class="stars"><button v-for="n in 5" :key="n" type="button" :aria-label="n+'星'" @click="stars=n">{{n<=stars?'★':'☆'}}</button></div>
    <label class="tag" v-for="t in ['守时','沟通顺畅','态度友好']" :key="t"><input type="checkbox" v-model="tags" :value="t">{{t}}</label>
    <textarea placeholder="补充评价（选填）" maxlength="2000" v-model.trim="body"></textarea>
    <button class="primary" :disabled="busy||!stars">提交评价</button>
  </form>
  <p role="alert" v-if="error">{{error}}</p><p v-if="success">{{success}}</p>
  <report-form v-if="order.receivedReviewId" :review-id="order.receivedReviewId" :order-id="order.orderId" :messages="messages"/>
  <report-form :user-id="order.counterpartyId" :order-id="order.orderId" :messages="messages"/>
  <report-form v-if="order.myRole==='BUYER'" :product-id="order.productId" :order-id="order.orderId" :messages="messages"/>
</div>
</template>
<script>
import EvidenceList from './EvidenceList.vue'
import ReportForm from './ReportForm.vue'
import {actions} from './community'
import {api} from '../api/client'
export default {
  components:{ReportForm,EvidenceList},mixins:[actions],props:['order','messages'],
  data:()=>({body:'',stars:0,tags:[],evidence:[],receipt:null,loaded:false}),
  created(){if(this.order.disputeId)this.run(()=>this.load())},
  methods:{
    async load(){
      this.loaded=false
      this.evidence=await this.pages('/disputes/'+this.order.disputeId+'/evidence')
      this.loaded=true
    },
    append(){this.run(async()=>{
      this.receipt=null
      if(!this.body&&!this.$refs.files.files.length)throw Error('请填写补充说明或选择图片')
      this.receipt=await api('/disputes/'+this.order.disputeId+'/evidence','POST',{body:this.body,imageKeys:await this.files('DISPUTE')})
      this.body='';this.$refs.files.value=''
      await this.load()
    })},
    review(){this.run(async()=>{
      await api('/orders/'+this.order.orderId+'/reviews','POST',{stars:this.stars,tags:this.tags,body:this.body})
      this.$emit('updated')
    })}
  }
}
</script>
