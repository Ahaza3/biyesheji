<template>
<details class="case">
  <summary>举报{{productId?'商品':reviewId?'收到的评价':'交易对方'}}</summary>
  <form v-if="!success" @submit.prevent="submit">
    <label>举报类型<select v-model="type"><option v-for="t in types" :key="t" :value="t">{{labels[t]}}</option></select></label>
    <label>说明<textarea required v-model.trim="description" maxlength="2000"></textarea></label>
    <small v-if="['MALICIOUS','THREAT','HARASS'].includes(type)">至少上传一张图片或选择一条对应订单留言。</small>
    <label>图片凭证<input ref="files" type="file" multiple accept="image/jpeg,image/png"></label>
    <details v-if="messages && messages.length"><summary>选择留言（仅提交勾选内容）</summary>
      <label v-for="m in messages" :key="m.id"><input v-model="selected" type="checkbox" :value="m.id">{{m.nickname}} · {{m.body}}</label>
    </details>
    <button class="primary" :disabled="busy">提交举报</button>
    <p v-if="error" role="alert">{{error}}</p>
  </form>
  <p v-else>{{success}}</p>
</details>
</template>
<script>
import {api} from '../api/client'
import {actions} from './community'
export default {
  mixins:[actions],props:['productId','reviewId','userId','orderId','messages'],
  data(){
    const types=this.productId?['PRODUCT','FALSE']:[...(this.reviewId?['MALICIOUS']:[]),'ABUSE','THREAT','HARASS']
    return {types,type:types[0],description:'',selected:[]}
  },
  methods:{
    submit(){this.run(async()=>{
      await api('/reports','POST',{productId:this.productId,reviewId:this.reviewId,reportedUserId:this.userId,
        orderId:this.orderId,type:this.type,description:this.description,messageIds:this.selected,imageKeys:await this.files('REPORT')})
      this.success='举报已提交，可在「我的审核」查看进度。'
    })}
  }
}
</script>
