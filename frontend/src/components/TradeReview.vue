<template>
<div class="trade-review">
  <form v-if="editable" @submit.prevent="submit">
    <div class="review-heading">
      <h3>评价{{order.myRole==='BUYER'?'卖家':'买家'}} · {{order.counterparty}}</h3>
      <time>截止 {{time(order.reviewDeadline)}}</time>
    </div>
    <p class="feedback-note">双方提交或成交满 7 天后公开。提交后不可修改。</p>
    <fieldset :disabled="busy||checking">
      <legend>交易评分</legend>
      <div class="rating">
        <label v-for="n in 5" :key="n">
          <input type="radio" name="stars" v-model="stars" :value="n" :aria-label="n+' 星'" required>
          <span aria-hidden="true" :class="{filled:n<=stars}">{{n<=stars?'★':'☆'}}</span>
        </label>
        <b>{{['请选择星级','很不满意','不满意','一般','满意','很满意'][stars]}}</b>
      </div>
      <div class="review-tags">
        <label v-for="tag in ['守时','沟通顺畅','态度友好']" :key="tag">
          <input type="checkbox" v-model="tags" :value="tag">
          <span>{{tag}}</span>
        </label>
      </div>
      <label class="review-input"><span class="counter">{{body.length}} / 2000</span>补充评价（选填）
        <textarea placeholder="说说这次面交的体验" maxlength="2000" v-model="body"></textarea>
      </label>
      <button class="primary" :disabled="!stars">{{busy?'正在核对…':'提交评价'}}</button>
    </fieldset>
    <p v-if="checking" role="status">暂未确认提交结果，重新加载只会查询订单。</p>
  </form>
  <div v-else class="review-receipt" role="status">
    <template v-if="order.reviewSubmittedAt">
      <b><i class="el-icon-circle-check"></i> 评价 #{{order.myReviewId}} 已提交</b>
      <time>{{time(order.reviewSubmittedAt)}}</time>
    </template>
    <b v-else>评价期限已结束</b>
    <p class="feedback-note" v-if="!order.receivedReviewId">
      {{expired?'暂无收到的公开评价。':'双方提交后公开，最迟于 '+time(order.reviewDeadline)+' 公开。'}}
    </p>
  </div>
  <article v-if="order.receivedReviewId" class="feedback-entry">
    <div class="review-heading"><b>收到的评价</b>
      <span class="review-stars" role="img" :aria-label="order.receivedStars+' 星'">{{'★'.repeat(order.receivedStars)}}</span>
    </div>
    <div class="review-keywords"><span v-for="(tag,i) in keys(order.receivedTags)" :key="i">{{tag}}</span></div>
    <p v-if="order.receivedBody">{{order.receivedBody}}</p>
  </article>
</div>
</template>
<script>
import {time,keys} from './community'
export default {
  props:['order','expired','busy','checking'],
  data:()=>({stars:0,tags:[],body:''}),
  computed:{
    editable(){return !this.expired&&this.order.allowedActions.includes('REVIEW')}
  },
  methods:{
    time,keys,
    canLeave(){
      if(!this.editable)return true
      return !this.busy&&(!this.stars&&!this.tags.length&&!this.body.trim()||
        window.confirm('评价尚未提交，确定放弃填写的内容吗？'))
    },
    submit(){
      if(this.stars&&!this.busy&&!this.checking)
        this.$emit('submit',{stars:this.stars,tags:this.tags,body:this.body.trim()})
    }
  }
}
</script>
