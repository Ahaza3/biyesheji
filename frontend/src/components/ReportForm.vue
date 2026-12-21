<template>
<details class="case report-form">
  <summary>举报{{productId?'商品':reviewId?'收到的评价':'交易对方'}}</summary>
  <form v-if="!success" @submit.prevent="submit" @input="error=''">
    <label>举报类型<select v-model="type" :disabled="busy">
      <option v-for="t in types" :key="t" :value="t">{{labels[t]}}</option>
    </select></label>
    <label><span class="counter">{{description.length}} / 2000</span>举报说明
      <textarea required v-model.trim="description" :disabled="busy" maxlength="2000" placeholder="请说明具体情况，避免填写无关的个人信息"></textarea>
    </label>
    <p class="meta" v-if="needsProof">{{messages?.length?'请至少添加一张图片或勾选一条订单留言。':'请至少添加一张图片。'}}</p>
    <proof-picker ref="proof" :busy="busy"/>
    <details class="proof-messages" v-if="messages?.length">
      <summary>选择订单留言 · 已选 {{selected.length}} 条</summary>
      <small>只会提交勾选的留言。</small>
      <label v-for="m in messages" :key="m.id">
        <input v-model="selected" type="checkbox" :value="m.id" :disabled="busy">
        <span><b>{{m.mine?'我':m.nickname}} · {{time(m.createdAt)}}</b>{{m.body}}</span>
      </label>
    </details>
    <p v-if="error" role="alert">{{error}}</p>
    <button class="primary" :disabled="busy">{{busy?'正在提交…':'提交举报'}}</button>
  </form>
  <p v-else role="status">{{success}}
    <button class="link" v-if="$listeners.open" @click="$emit('open',reportId)">查看进度</button>
    <span v-else>可在「我的审核」查看进度。</span>
  </p>
</details>
</template>
<script>
import {api} from '../api/client'
import {actions} from './community'
import ProofPicker from './ProofPicker.vue'
export default {
  components:{ProofPicker},mixins:[actions],props:['productId','reviewId','userId','orderId','messages'],
  data(){
    const types=this.productId?['PRODUCT','FALSE']:[...(this.reviewId?['MALICIOUS']:[]),'ABUSE','THREAT','HARASS']
    return {types,type:types[0],description:'',selected:[],reportId:null}
  },
  computed:{needsProof(){return ['MALICIOUS','THREAT','HARASS'].includes(this.type)}},
  methods:{
    canLeave(){
      return !this.busy&&(this.success||(!this.description&&!this.selected.length&&!this.$refs.proof?.pictures.length)
        ||window.confirm('举报尚未提交，确定放弃填写的内容吗？'))
    },
    submit(){this.run(async()=>{
      if(!this.description)throw Error('请填写举报说明')
      if(this.needsProof&&!this.selected.length&&!this.$refs.proof.pictures.length)throw Error('请先添加举报凭证')
      const receipt=await api('/reports','POST',{productId:this.productId,reviewId:this.reviewId,reportedUserId:this.userId,
        orderId:this.orderId,type:this.type,description:this.description,messageIds:this.selected,
        imageKeys:await this.$refs.proof.uploadAll('REPORT')})
      this.reportId=receipt.reportId
      this.success='举报 #'+receipt.reportId+' 已提交。'
    })}
  }
}
</script>
